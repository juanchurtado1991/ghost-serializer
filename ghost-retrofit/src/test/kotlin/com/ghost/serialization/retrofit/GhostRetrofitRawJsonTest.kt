package com.ghost.serialization.retrofit

import com.ghost.serialization.types.RawJson
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Test
import retrofit2.Converter
import retrofit2.Retrofit
import kotlin.test.assertEquals

/** A [RawJson] outlives its response, while the buffer the body was read into is reused by the next one. */
class GhostRetrofitRawJsonTest {

    private val retrofit = Retrofit.Builder().baseUrl("http://localhost/").build()

    @Test
    fun jsonResponseKeepsItsRawJsonAfterTheNextResponse() {
        assertFirstSurvivesSecond(factory = GhostConverterFactory.create())
    }

    @Test
    fun protoResponseKeepsItsRawJsonAfterTheNextResponse() {
        assertFirstSurvivesSecond(factory = GhostProtoConverterFactory.create())
    }

    private fun assertFirstSurvivesSecond(factory: Converter.Factory) {
        @Suppress("UNCHECKED_CAST")
        val converter = factory.responseBodyConverter(
            RawJson::class.java,
            emptyArray(),
            retrofit
        ) as Converter<ResponseBody, RawJson>
        val first = converter.convert("""{"id":1}""".toResponseBody())
        converter.convert("""{"id":2}""".toResponseBody())
        assertEquals(expected = """{"id":1}""", actual = first?.bytes?.decodeToString())
    }
}
