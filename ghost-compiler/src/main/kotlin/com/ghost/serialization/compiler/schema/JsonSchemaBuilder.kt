package com.ghost.serialization.compiler.schema

import com.ghost.serialization.compiler.analysis.GhostAnalyzer
import com.ghost.serialization.compiler.analysis.getDescription
import com.ghost.serialization.compiler.analysis.isByteArray
import com.ghost.serialization.compiler.analysis.isEnum
import com.ghost.serialization.compiler.analysis.isGhost
import com.ghost.serialization.compiler.analysis.isList
import com.ghost.serialization.compiler.analysis.isMap
import com.ghost.serialization.compiler.analysis.isPrimitiveChar
import com.ghost.serialization.compiler.analysis.isRawJson
import com.ghost.serialization.compiler.analysis.isRequiredOnWire
import com.ghost.serialization.compiler.analysis.isSet
import com.ghost.serialization.compiler.analysis.isString
import com.ghost.serialization.compiler.analysis.isValueClassType
import com.ghost.serialization.compiler.analysis.resolveFirstTypeArg
import com.ghost.serialization.compiler.analysis.resolveSecondTypeArg
import com.ghost.serialization.compiler.analysis.resolveValueClassInnerType
import com.ghost.serialization.compiler.model.GhostPropertyModel
import com.ghost.serialization.compiler.model.GhostSerializerContext
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.KSTypeAlias
import com.google.devtools.ksp.symbol.Modifier
import com.squareup.kotlinpoet.ksp.toClassName
import com.ghost.serialization.compiler.internal.GhostAnalyzerConstants as AC
import com.ghost.serialization.compiler.internal.GhostCommonConstants as CC
import com.ghost.serialization.compiler.internal.GhostSchemaConstants as SC

/**
 * Builds the JSON Schema of [root] from the same analysis its serializer is generated from.
 *
 * The schema accepts what Ghost writes, and Ghost reads what the schema accepts, except integers outside the
 * range of the Kotlin type or written with a decimal point (`1.0`). It is stricter than the reader on a missing
 * discriminator and on unknown keys, which Ghost skips (`additionalProperties` is `false`, as the model
 * providers require).
 *
 * Nested classes go to `$defs`, also the root when it is recursive, because llama.cpp does not resolve `"#"`.
 * A described `$ref` is wrapped in `anyOf`, since not every consumer accepts keywords next to `$ref`.
 *
 * @property sourceFiles Every file the schema was read from: a change in any of them makes it stale.
 */
internal class JsonSchemaBuilder(
    private val root: KSClassDeclaration,
    private val analyzer: GhostAnalyzer,
    private val logger: KSPLogger
) {

    val sourceFiles = mutableSetOf<KSFile>()

    private val definitionNames = mutableMapOf<String, String>()
    private val definitions = linkedMapOf<String, Map<String, Any>>()

    fun build(): String {
        val schema = reportingUnsupported(name = root.simpleName.asString()) { describeClass(declaration = root) }
        val document = if (definitions.isEmpty()) schema else schema + (SC.KEY_DEFINITIONS to definitions)
        return JsonSchemaText.render(value = document)
    }

    private fun contextOf(
        declaration: KSClassDeclaration,
        properties: List<GhostPropertyModel> = emptyList()
    ): GhostSerializerContext = GhostSerializerContext.from(
        properties = properties,
        classDeclaration = declaration,
        textChannel = false,
        envelopeModel = null
    )

    private fun describeClass(
        declaration: KSClassDeclaration
    ): Map<String, Any> {
        val name = declaration.simpleName.asString()
        sourceFiles += declaration.containingFile
            ?: throw UnsupportedSchemaException(reason = SC.REASON_OTHER_MODULE.format(name))

        val context = contextOf(
            declaration = declaration,
            properties = analyzer.analyze(classDeclaration = declaration)
        )
        val schema = when {
            context.isProto -> throw UnsupportedSchemaException(reason = SC.REASON_PROTO.format(name))
            context.isInferred -> throw UnsupportedSchemaException(reason = SC.REASON_INFERRED.format(name))
            context.isSealed -> describeSealed(context = context)
            context.isEnum -> stringEnum(values = context.enumValues.orEmpty().values.distinct())
            context.isValue -> describeProperty(
                owner = name,
                property = context.properties.first()
            )

            else -> describeObject(
                name = name,
                context = context
            )
        }
        return schema.withDescription(description = getDescription(declaration = declaration))
    }

    private fun describeMap(
        type: KSType
    ): Map<String, Any> {
        if (resolveFirstTypeArg(type = type)?.isString() != true) {
            throw UnsupportedSchemaException(reason = SC.REASON_MAP_KEY)
        }
        return mapOf(
            SC.KEY_TYPE to SC.TYPE_OBJECT,
            SC.KEY_ADDITIONAL_PROPERTIES to describeTypeArgument(
                owner = type,
                argument = resolveSecondTypeArg(type = type)
            )
        )
    }

    private fun describeObject(
        name: String,
        context: GhostSerializerContext
    ): Map<String, Any> {
        val properties = linkedMapOf<String, Any>()
        val required = mutableListOf<String>()
        context.discriminator?.let { discriminator ->
            properties[context.sealedDiscriminatorKey] = stringEnum(values = listOf(discriminator))
            required += context.sealedDiscriminatorKey
        }
        context.properties.forEach { property ->
            if (property.jsonName in properties) {
                reportUnsupported(
                    name = name + CC.STR_DOT + property.kotlinName,
                    reason = SC.REASON_DISCRIMINATOR_PROPERTY
                )
            }
            properties[property.jsonName] = describeProperty(
                owner = name,
                property = property
            )
            if (property.isRequiredOnWire()) required += property.jsonName
        }
        val schema = mapOf(
            SC.KEY_TYPE to SC.TYPE_OBJECT,
            SC.KEY_PROPERTIES to properties,
            SC.KEY_REQUIRED to required,
            SC.KEY_ADDITIONAL_PROPERTIES to false
        )
        return if (required.isEmpty()) schema - SC.KEY_REQUIRED else schema
    }

    private fun describeProperty(
        owner: String,
        property: GhostPropertyModel
    ): Map<String, Any> = reportingUnsupported(name = owner + CC.STR_DOT + property.kotlinName) {
        unsupportedReason(property = property)?.let { throw UnsupportedSchemaException(reason = it) }
        describeType(type = property.type).withDescription(description = property.description)
    }

    private fun describeSealed(
        context: GhostSerializerContext
    ): Map<String, Any> = mapOf(
        SC.KEY_ANY_OF to context.sealedSubclasses.map { subclass ->
            if (!writesDiscriminator(subclass = subclass)) {
                throw UnsupportedSchemaException(
                    reason = SC.REASON_SEALED_SUBCLASS.format(subclass.simpleName.asString())
                )
            }
            if (contextOf(declaration = subclass).sealedDiscriminatorKey != context.sealedDiscriminatorKey) {
                throw UnsupportedSchemaException(
                    reason = SC.REASON_DISCRIMINATORS.format(subclass.simpleName.asString())
                )
            }
            reference(declaration = subclass)
        }
    )

    private fun describeType(
        type: KSType
    ): Map<String, Any> {
        val typeName = type.declaration.qualifiedName?.asString()
        val scalar = SCALAR_TYPES[typeName]
        val arrayItem = PRIMITIVE_ARRAY_ITEM_TYPES[typeName]
        val schema = when {
            type.declaration is KSTypeAlias -> throw UnsupportedSchemaException(
                reason = SC.REASON_TYPEALIAS.format(type.declaration.simpleName.asString())
            )

            scalar != null -> mapOf(SC.KEY_TYPE to scalar)
            arrayItem != null -> array(items = mapOf(SC.KEY_TYPE to arrayItem))
            type.isRawJson() -> throw UnsupportedSchemaException(reason = SC.REASON_RAW_JSON)
            type.isByteArray() -> throw UnsupportedSchemaException(reason = SC.REASON_BYTE_ARRAY)
            type.isPrimitiveChar() -> throw UnsupportedSchemaException(reason = SC.REASON_CHAR)
            type.isValueClassType() -> describeValueClass(type = type)
            type.isEnum() -> describeClass(declaration = type.declaration as KSClassDeclaration)
            type.isGhost() -> reference(declaration = type.declaration as KSClassDeclaration)
            type.isMap() -> describeMap(type = type)
            type.isList() || type.isSet() -> array(
                items = describeTypeArgument(
                    owner = type,
                    argument = resolveFirstTypeArg(type = type)
                )
            )

            else -> throw unknownType(type = type)
        }
        return if (type.isMarkedNullable) schema.orNull() else schema
    }

    private fun describeTypeArgument(
        owner: KSType,
        argument: KSType?
    ): Map<String, Any> = describeType(type = argument ?: throw unknownType(type = owner))

    private fun describeValueClass(
        type: KSType
    ): Map<String, Any> = describeTypeArgument(
        owner = type,
        argument = type.resolveValueClassInnerType()
    ).withDescription(description = getDescription(declaration = type.declaration))

    /** The `$ref` to [declaration]. Its name is registered before it is described, so recursion ends here. */
    private fun reference(
        declaration: KSClassDeclaration
    ): Map<String, Any> {
        val className = declaration.toClassName()
        val knownName = definitionNames[className.canonicalName]
        if (knownName != null) return mapOf(SC.KEY_REFERENCE to SC.REFERENCE_PREFIX + knownName)

        val shortName = className.simpleNames.joinToString(separator = CC.STR_UNDERSCORE)
        val name = if (shortName in definitions) {
            className.canonicalName.replace(CC.STR_DOT, CC.STR_UNDERSCORE)
        } else {
            shortName
        }
        definitionNames[className.canonicalName] = name
        definitions[name] = emptyMap()
        definitions[name] = describeClass(declaration = declaration)
        return mapOf(SC.KEY_REFERENCE to SC.REFERENCE_PREFIX + name)
    }

    private fun reportUnsupported(
        name: String,
        reason: String
    ) = logger.error(
        message = SC.ERR_UNSUPPORTED.format(name, reason),
        symbol = root
    )

    /** Runs [describe]; when it has no truthful schema, reports the error as [name]'s and goes on to find the rest. */
    private fun reportingUnsupported(
        name: String,
        describe: () -> Map<String, Any>
    ): Map<String, Any> = try {
        describe()
    } catch (e: UnsupportedSchemaException) {
        reportUnsupported(
            name = name,
            reason = e.message.orEmpty()
        )
        emptyMap()
    }

    private fun unknownType(
        type: KSType
    ) = UnsupportedSchemaException(reason = SC.REASON_UNKNOWN_TYPE.format(type))

    private fun unsupportedReason(
        property: GhostPropertyModel
    ): String? {
        val hasCustomCoder = listOfNotNull(property, property.valueClassProperty)
            .any { it.customDecoder != null || it.customEncoder != null }
        val isStructural = property.flattenPath != null || property.wrapPath != null || property.wrappedKeys != null
        return when {
            hasCustomCoder -> SC.REASON_CUSTOM_CODER
            isStructural -> SC.REASON_STRUCTURAL
            !property.isInConstructor -> SC.REASON_BODY_PROPERTY
            else -> null
        }
    }

    /** Mirrors the generated serializer, which writes the discriminator only for classes and objects. */
    private fun writesDiscriminator(
        subclass: KSClassDeclaration
    ): Boolean = subclass.classKind != ClassKind.ENUM_CLASS &&
        subclass.modifiers.none { it in NO_DISCRIMINATOR_MODIFIERS }

    companion object {
        private val NO_DISCRIMINATOR_MODIFIERS = setOf(Modifier.INLINE, Modifier.SEALED, Modifier.VALUE)

        private val PRIMITIVE_ARRAY_ITEM_TYPES = mapOf(
            AC.STR_TYPE_BOOLEAN_ARRAY to SC.TYPE_BOOLEAN,
            AC.STR_TYPE_DOUBLE_ARRAY to SC.TYPE_NUMBER,
            AC.STR_TYPE_FLOAT_ARRAY to SC.TYPE_NUMBER,
            AC.STR_TYPE_INT_ARRAY to SC.TYPE_INTEGER,
            AC.STR_TYPE_LONG_ARRAY to SC.TYPE_INTEGER
        )

        private val SCALAR_TYPES = mapOf(
            AC.K_BOOLEAN to SC.TYPE_BOOLEAN,
            AC.K_BYTE to SC.TYPE_INTEGER,
            AC.K_DOUBLE to SC.TYPE_NUMBER,
            AC.K_FLOAT to SC.TYPE_NUMBER,
            AC.K_INT to SC.TYPE_INTEGER,
            AC.K_LONG to SC.TYPE_INTEGER,
            AC.K_SHORT to SC.TYPE_INTEGER,
            AC.K_STRING to SC.TYPE_STRING,
            AC.K_UBYTE to SC.TYPE_INTEGER,
            AC.K_UINT to SC.TYPE_INTEGER,
            AC.K_ULONG to SC.TYPE_INTEGER,
            AC.K_USHORT to SC.TYPE_INTEGER
        )

        private fun array(
            items: Map<String, Any>
        ): Map<String, Any> = mapOf(
            SC.KEY_TYPE to SC.TYPE_ARRAY,
            SC.KEY_ITEMS to items
        )

        private fun stringEnum(
            values: List<String>
        ): Map<String, Any> = mapOf(
            SC.KEY_TYPE to SC.TYPE_STRING,
            SC.KEY_ENUM to values
        )

        /** `"type": ["string", "null"]` for a plain type; an `anyOf` for the rest (`enum` would exclude `null`). */
        private fun Map<String, Any>.orNull(): Map<String, Any> {
            val type = this[SC.KEY_TYPE]
            if (type is String && SC.KEY_ENUM !in this) {
                return this + (SC.KEY_TYPE to listOf(type, SC.TYPE_NULL))
            }
            return mapOf(SC.KEY_ANY_OF to listOf(this, mapOf(SC.KEY_TYPE to SC.TYPE_NULL)))
        }

        private fun Map<String, Any>.withDescription(
            description: String?
        ): Map<String, Any> {
            if (description == null) return this
            val describable = if (SC.KEY_REFERENCE in this) mapOf(SC.KEY_ANY_OF to listOf(this)) else this
            return mapOf(SC.KEY_DESCRIPTION to description) + (describable - SC.KEY_DESCRIPTION)
        }
    }
}
