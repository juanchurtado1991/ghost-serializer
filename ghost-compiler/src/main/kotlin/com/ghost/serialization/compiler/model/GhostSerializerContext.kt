package com.ghost.serialization.compiler.model

import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSTypeAlias
import com.google.devtools.ksp.symbol.Modifier
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.ksp.toClassName
import com.ghost.serialization.compiler.internal.GhostCommonConstants as CC
import com.ghost.serialization.compiler.internal.GhostAnalyzerConstants as AC
import com.ghost.serialization.compiler.internal.GhostProcessorConstants as PC
import com.ghost.serialization.compiler.internal.GhostCodegenConstants as CG
import com.ghost.serialization.compiler.internal.GhostEmitterConstants as C

/**
 * Immutable metadata for generating a single `GhostSerializer` companion object.
 */
internal class GhostSerializerContext private constructor(
    val properties: List<GhostPropertyModel>,
    val classDeclaration: KSClassDeclaration,
    val textChannel: Boolean,
    val envelopeModel: GhostEnvelopeModel?,
    val fullPaths: List<List<String>>,
    val isSealed: Boolean,
    val isValue: Boolean,
    val isEnum: Boolean,
    val isObject: Boolean,
    val isResilient: Boolean,
    val isProto: Boolean,
    val isInferred: Boolean,
    val sealedSubclasses: List<KSClassDeclaration>,
    val packageName: String,
    val originalClassName: ClassName,
    val baseClassName: String,
    val finalTypeName: String,
    val discriminator: String?,
    val sealedDiscriminatorKey: String,
    val enumValues: Map<String, String>?,
    val hasFallbackEnum: Boolean,
    val serializerBaseClass: ClassName,
    val streamingWriterClass: ClassName,
    val stringWriterClass: ClassName,
    val streamingReaderClass: ClassName,
    val flatReaderClass: ClassName,
    val stringReaderClass: ClassName,
    val hasYaml: Boolean,
    val yamlSerializerInterface: ClassName,
    val yamlWriterClass: ClassName,
    val yamlFlatReaderClass: ClassName,
) {
    val serializerName: String = baseClassName + CC.STR_SERIALIZER_SUFFIX

    fun getAllJsonNames(): List<String> {
        val allProps = if (isSealed && isInferred) {
            properties.firstOrNull()?.inferredSubclasses?.flatMap { it.properties } ?: emptyList()
        } else {
            properties
        }
        return collectJsonNames(properties = allProps)
    }

    fun needsCachedByteStringHeaders(): Boolean {
        val isNonDataShape = isEnum || isValue || isSealed || isObject
        if (isNonDataShape) return false
        return getAllJsonNames().isNotEmpty()
    }

    fun needsObjectParsingImports(): Boolean {
        if (isEnum || isValue) return false
        if (isObject) return true
        if (isSealed) return isInferred
        return properties.isNotEmpty()
    }

    companion object {
        fun from(
            properties: List<GhostPropertyModel>,
            classDeclaration: KSClassDeclaration,
            textChannel: Boolean,
            envelopeModel: GhostEnvelopeModel?,
            hasYaml: Boolean = false,
        ): GhostSerializerContext {
            val fullPaths = properties.map {
                it.flattenPath
                    ?: (it.wrapPath?.let { path -> path + it.jsonName }
                        ?: listOf(it.jsonName))
            }

            val isSealed = classDeclaration.modifiers.contains(Modifier.SEALED)
            val isValue = classDeclaration.modifiers.contains(Modifier.VALUE) ||
                    classDeclaration.modifiers.contains(Modifier.INLINE)
            val isEnum = classDeclaration.classKind == ClassKind.ENUM_CLASS
            val isObject = classDeclaration.classKind == ClassKind.OBJECT
            val isResilient =
                classDeclaration.annotations.any { it.shortName.asString() == AC.GHOST_RESILIENT }
            val isProto =
                classDeclaration.annotations.any { it.shortName.asString() == CC.ANNOTATION_GHOST_PROTO_SERIALIZATION }

            val sealedSubclasses = if (isSealed) {
                classDeclaration.getSealedSubclasses().toList()
            } else {
                emptyList()
            }

            val originalClassName = classDeclaration.toClassName()
            val baseClassName = originalClassName.simpleNames.joinToString(CC.STR_UNDERSCORE)

            val parentSealedClass = resolveParentSealedClass(
                classDeclaration = classDeclaration,
                isSealed = isSealed,
                isValue = isValue,
                isEnum = isEnum
            )

            val discriminator = if (parentSealedClass != null) {
                val customName = classDeclaration.annotations
                    .find { it.shortName.asString() == CC.ANNOTATION_GHOST_SERIALIZATION }
                    ?.arguments?.find { it.name?.asString() == AC.NAME }?.value as? String
                if (!customName.isNullOrEmpty()) customName else classDeclaration.simpleName.asString()
            } else {
                null
            }

            val sealedDiscriminatorKey = run {
                val annotationSource = parentSealedClass ?: classDeclaration
                annotationSource.annotations
                    .find { it.shortName.asString() == CC.ANNOTATION_GHOST_SERIALIZATION }
                    ?.arguments
                    ?.find { it.name?.asString() == CG.ARG_DISCRIMINATOR }
                    ?.value as? String
                    ?: AC.STR_DEFAULT_DISCRIMINATOR
            }

            val customTypeName = classDeclaration.annotations
                .find { it.shortName.asString() == CC.ANNOTATION_GHOST_SERIALIZATION }
                ?.arguments
                ?.find { it.name?.asString() == AC.NAME }
                ?.value as? String ?: CC.STR_EMPTY

            val isInferred = (if (discriminator != null) {
                classDeclaration.parentDeclaration as? KSClassDeclaration
            } else {
                classDeclaration
            })?.annotations
                ?.find { it.shortName.asString() == CC.ANNOTATION_GHOST_SERIALIZATION }
                ?.arguments
                ?.find { it.name?.asString() == PC.ARG_INFERRED }
                ?.value as? Boolean
                ?: false

            val finalTypeName = customTypeName.ifEmpty { classDeclaration.simpleName.asString() }
            val enumValues = properties.firstOrNull { it.isEnum }?.enumValues
            val hasFallbackEnum = classDeclaration.annotations.any {
                it.shortName.asString() == C.STR_FALLBACK_ANNOTATION
            }

            val yamlFlatReaderClass = ClassName(CC.PKG_YAML_PARSER, CG.STR_GHOST_YAML_FLAT_READER)

            return GhostSerializerContext(
                properties = properties,
                classDeclaration = classDeclaration,
                textChannel = textChannel,
                envelopeModel = envelopeModel,
                fullPaths = fullPaths,
                isSealed = isSealed,
                isValue = isValue,
                isEnum = isEnum,
                isObject = isObject,
                isResilient = isResilient,
                isProto = isProto,
                isInferred = isInferred,
                sealedSubclasses = sealedSubclasses,
                packageName = classDeclaration.packageName.asString(),
                originalClassName = originalClassName,
                baseClassName = baseClassName,
                finalTypeName = finalTypeName,
                discriminator = discriminator,
                sealedDiscriminatorKey = sealedDiscriminatorKey,
                enumValues = enumValues,
                hasFallbackEnum = hasFallbackEnum,
                serializerBaseClass = ClassName(CC.PKG_CONTRACT, CG.STR_ABSTRACT_GHOST_SERIALIZER),
                streamingWriterClass = ClassName(CC.PKG_WRITER_BYTES, C.STR_GHOST_JSON_WRITER),
                stringWriterClass = ClassName(CC.PKG_WRITER_STRINGS, C.STR_GHOST_JSON_STRING_WRITER),
                streamingReaderClass = ClassName(CC.PKG_PARSER_STREAMING, CG.STR_GHOST_JSON_READER),
                flatReaderClass = ClassName(CC.PKG_PARSER_BYTES, C.STR_GHOST_JSON_FLAT_READER),
                stringReaderClass = ClassName(CC.PKG_PARSER_STRINGS, C.STR_GHOST_JSON_STRING_READER),
                hasYaml = hasYaml,
                yamlSerializerInterface = ClassName(
                    CC.PKG_YAML_CONTRACT,
                    CG.STR_GHOST_YAML_SERIALIZER
                ),
                yamlWriterClass = ClassName(CC.PKG_YAML_WRITER, CG.STR_GHOST_YAML_WRITER),
                yamlFlatReaderClass = yamlFlatReaderClass,
            )
        }

        private fun resolveParentSealedClass(
            classDeclaration: KSClassDeclaration,
            isSealed: Boolean,
            isValue: Boolean,
            isEnum: Boolean,
        ): KSClassDeclaration? {
            val isSealedEnumOrValue = isSealed || isValue || isEnum
            if (isSealedEnumOrValue) return null
            val parentDecl = classDeclaration.parentDeclaration as? KSClassDeclaration
            if (parentDecl != null && parentDecl.modifiers.contains(Modifier.SEALED)) {
                return parentDecl
            }
            for (superType in classDeclaration.superTypes) {
                var declaration = superType.resolve().declaration
                while (declaration is KSTypeAlias) declaration = declaration.type.resolve().declaration
                val resolved = declaration as? KSClassDeclaration
                if (resolved != null && resolved.modifiers.contains(Modifier.SEALED)) {
                    return resolved
                }
            }
            return null
        }
    }
}

/** Every wire name [properties] read or write (keys, flatten/wrap path segments), sorted and distinct. */
internal fun collectJsonNames(
    properties: List<GhostPropertyModel>
): List<String> {
    val names = mutableSetOf<String>()
    properties.forEach { prop ->
        val wrappedKeys = prop.wrappedKeys
        if (wrappedKeys != null) {
            names.addAll(wrappedKeys.sourceKeys)
        } else if (prop.flattenPath != null) {
            names.addAll(prop.flattenPath)
        } else if (prop.wrapPath != null) {
            names.addAll(prop.wrapPath)
        }
        if (prop.wrappedKeys == null) {
            names.add(prop.jsonName)
        }
    }
    return names.toList().sorted()
}
