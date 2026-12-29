@file:OptIn(org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi::class)

package com.ghost.serialization.compiler

import com.tschuchort.compiletesting.JvmCompilationResult
import com.tschuchort.compiletesting.KotlinCompilation
import com.tschuchort.compiletesting.SourceFile
import com.tschuchort.compiletesting.kspSourcesDir
import com.tschuchort.compiletesting.kspWithCompilation
import com.tschuchort.compiletesting.symbolProcessorProviders
import com.tschuchort.compiletesting.useKsp2
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** What `@GhostJsonSchema` generates, that nothing changes without it, and each case it rejects. */
class GhostJsonSchemaKspTest {

    @Test
    fun classWithoutTheAnnotationGeneratesNothingMore() {
        val plain = generatedCard(annotation = "")
        val withSchema = generatedCard(annotation = "@GhostJsonSchema ")

        assertFalse(
            actual = plain.contains(other = "schema", ignoreCase = true),
            message = plain
        )
        assertEquals(
            expected = plain.lines(),
            actual = withSchema
                .replace(
                    oldValue = ",\n    GhostJsonSchemaProvider",
                    newValue = ""
                )
                .replace(
                    oldValue = ", GhostJsonSchemaProvider",
                    newValue = ""
                )
                .lines()
                .withoutSchemaMember()
        )
    }

    @Test
    fun rejectsBodyProperty() = assertRejected(
        source = "@GhostSerialization @GhostJsonSchema data class Card(val id: Int) { val label: String = \"\" }",
        error = "'Card.label' has no JSON Schema: it is declared in the class body"
    )

    @Test
    fun rejectsByteArray() = assertRejected(
        source = card(property = "val photo: ByteArray"),
        error = "'Card.photo' has no JSON Schema: a ByteArray"
    )

    @Test
    fun rejectsChar() = assertRejected(
        source = card(property = "val grade: Char"),
        error = "'Card.grade' has no JSON Schema: a Char"
    )

    @Test
    fun rejectsClassOfAnotherModule() = assertRejected(
        source = card(property = "val other: List<com.ghost.serialization.compiler.OtherModuleModel>"),
        error = "'Card.other' has no JSON Schema: 'OtherModuleModel' is declared in another module"
    )

    @Test
    fun rejectsCustomCoder() = assertRejected(
        source = """
            object Coder { fun read(reader: GhostJsonReader): Int = 1 }
            ${card(property = "@GhostDecoder(Coder::class, \"read\") val date: Int")}
        """,
        error = "'Card.date' has no JSON Schema: @GhostDecoder/@GhostEncoder"
    )

    @Test
    fun rejectsFlattenAndWrapNamingBoth() {
        val source = card(property = "@GhostFlatten(\"a.b\") val flat: Int, @GhostWrap(\"c\") val wrapped: Int")

        assertRejected(
            source = source,
            error = "'Card.flat' has no JSON Schema: @GhostFlatten"
        )
        assertRejected(
            source = source,
            error = "'Card.wrapped' has no JSON Schema: @GhostFlatten"
        )
    }

    @Test
    fun rejectsInferredSealedClass() = assertRejected(
        source = """
            @GhostSerialization(inferred = true) @GhostJsonSchema
            sealed class Card { @GhostSerialization data class A(val a: Int) : Card() }
        """,
        error = "'Card' has no JSON Schema: 'Card' uses inferred = true"
    )

    @Test
    fun rejectsMapKeyInsideACollection() = assertRejected(
        source = card(property = "val maps: List<Map<Int, String>>"),
        error = "'Card.maps' has no JSON Schema: a Map key must be a String"
    )

    @Test
    fun rejectsProblemInANestedClassNamingItsProperty() = assertRejected(
        source = """
            @GhostSerialization data class Inner(val raw: RawJson?)
            ${card(property = "val inner: Inner")}
        """,
        error = "'Inner.raw' has no JSON Schema: a RawJson"
    )

    @Test
    fun rejectsPropertyNamedAsTheDiscriminator() = assertRejected(
        source = """
            @GhostSerialization @GhostJsonSchema
            sealed class Card { @GhostSerialization data class A(val type: String) : Card() }
        """,
        error = "'A.type' has no JSON Schema: it has the same name as the discriminator"
    )

    @Test
    fun rejectsProtoClass() {
        assertRejected(
            source = "@GhostProtoSerialization @GhostJsonSchema data class Card(val id: Long)",
            error = "@GhostJsonSchema requires @GhostSerialization on the same class"
        )
        assertRejected(
            source = "@GhostSerialization @GhostProtoSerialization @GhostJsonSchema data class Card(val id: Long)",
            error = "'Card' has no JSON Schema: 'Card' uses @GhostProtoSerialization"
        )
    }

    @Test
    fun rejectsSchemaWithoutSerialization() = assertRejected(
        source = "@GhostJsonSchema data class Card(val id: Int)",
        error = "@GhostJsonSchema requires @GhostSerialization on the same class"
    )

    @Test
    fun rejectsSealedSubclassWithoutDiscriminator() = assertRejected(
        source = """
            @GhostSerialization @GhostJsonSchema
            sealed class Card {
                @GhostSerialization sealed class Inner : Card()
                @GhostSerialization data class A(val a: Int) : Inner()
            }
        """,
        error = "'Card' has no JSON Schema: 'Inner' is a sealed, value or enum subclass"
    )

    @Test
    fun rejectsSubclassOfParentsWithDifferentDiscriminators() = assertRejected(
        source = """
            @GhostSerialization sealed interface ByType
            @GhostSerialization(discriminator = "kind") @GhostJsonSchema sealed interface ByKind
            @GhostSerialization data class Both(val x: Int) : ByType, ByKind
        """,
        error = "'ByKind' has no JSON Schema: 'Both' has another sealed parent"
    )

    @Test
    fun rejectsTypealias() = assertRejected(
        source = "typealias Name = String\n" + card(property = "val name: Name"),
        error = "'Card.name' has no JSON Schema: 'Name' is a typealias"
    )

    @Test
    fun rejectsTypeWithoutGeneratedSerializer() = assertRejected(
        source = card(property = "val id: java.util.UUID"),
        error = "'Card.id' has no JSON Schema: Ghost generates no serializer for the type 'UUID'"
    )

    @Test
    fun rejectsWrappedKeys() = assertRejected(
        source = """
            @GhostSerialization data class Inner(val a: Int?)
            ${card(property = "@GhostWrappedKeys(keys = [\"a\"]) val inner: Inner")}
        """,
        error = "'Card.inner' has no JSON Schema: @GhostFlatten/@GhostWrap/@GhostWrappedKeys"
    )

    @Test
    fun sameClassNameInTwoPackagesGetsTwoDefinitions() {
        val (compilation, result) = compile(
            source(text = card(property = "val mine: Item, val theirs: other.Item") +
                "\n@GhostSerialization data class Item(val a: Int)"),
            SourceFile.kotlin(
                name = "Other.kt",
                contents = """
                    package other
                    import com.ghost.serialization.annotations.GhostSerialization
                    @GhostSerialization data class Item(val b: Int)
                """
            )
        )

        assertEquals(
            expected = KotlinCompilation.ExitCode.OK,
            actual = result.exitCode,
            message = result.messages
        )
        val generated = generatedFile(
            compilation = compilation,
            name = "CardSerializer.kt"
        )
        listOf("Item", "other_Item").forEach { name ->
            assertContains(
                charSequence = generated,
                other = "defs/$name\\\""
            )
        }
    }

    private fun assertRejected(
        source: String,
        error: String
    ) {
        val (_, result) = compile(source(text = source))

        assertEquals(
            expected = KotlinCompilation.ExitCode.COMPILATION_ERROR,
            actual = result.exitCode,
            message = result.messages
        )
        assertContains(
            charSequence = result.messages,
            other = "GhostJsonSchema: $error"
        )
    }

    private fun card(
        property: String
    ): String = "@GhostSerialization @GhostJsonSchema data class Card($property)"

    private fun compile(
        vararg sources: SourceFile
    ): Pair<KotlinCompilation, JvmCompilationResult> {
        val compilation = KotlinCompilation().apply {
            this.sources = sources.toList()
            inheritClassPath = true
            useKsp2()
            symbolProcessorProviders = mutableListOf(GhostSerializationProvider())
            kspWithCompilation = true
            languageVersion = "1.9"
            apiVersion = "1.9"
            jvmTarget = "17"
        }
        return compilation to compilation.compile()
    }

    private fun generatedCard(
        annotation: String
    ): String {
        val (compilation, result) = compile(
            source(text = "$annotation@GhostSerialization data class Card(val id: Int, val name: String? = null)")
        )
        assertEquals(
            expected = KotlinCompilation.ExitCode.OK,
            actual = result.exitCode,
            message = result.messages
        )
        return generatedFile(
            compilation = compilation,
            name = "CardSerializer.kt"
        )
    }

    private fun generatedFile(
        compilation: KotlinCompilation,
        name: String
    ): String = compilation.kspSourcesDir.walk().first { it.name == name }.let(File::readText)

    private fun source(
        text: String
    ): SourceFile = SourceFile.kotlin(
        name = "Card.kt",
        contents = "$HEADER\n${text.trimIndent()}"
    )

    private fun List<String>.withoutSchemaMember(): List<String> {
        val start = indexOfFirst { "val jsonSchema" in it }
        val end = start + 1 + drop(n = start + 1).indexOfFirst { it.isBlank() }
        return (take(n = start) + drop(n = end + 1)).filterNot { "import" in it && "GhostJsonSchemaProvider" in it }
    }

    companion object {
        private val HEADER = """
            package fixtures
            import com.ghost.serialization.annotations.GhostDecoder
            import com.ghost.serialization.annotations.GhostFlatten
            import com.ghost.serialization.annotations.GhostJsonSchema
            import com.ghost.serialization.annotations.GhostProtoSerialization
            import com.ghost.serialization.annotations.GhostSerialization
            import com.ghost.serialization.annotations.GhostWrap
            import com.ghost.serialization.annotations.GhostWrappedKeys
            import com.ghost.serialization.parser.streaming.GhostJsonReader
            import com.ghost.serialization.types.RawJson
        """.trimIndent()
    }
}
