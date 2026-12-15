package com.ghost.serialization.spring

import com.ghost.serialization.Ghost
import com.ghost.serialization.GhostStreamBuffers
import com.ghost.serialization.REQUEST_SCRATCH_INITIAL_SIZE
import com.ghost.serialization.applyOptions
import com.ghost.serialization.contract.GhostRegistry
import com.ghost.serialization.contract.GhostSerializer
import com.ghost.serialization.ghostInternalUseFlatReader
import com.ghost.serialization.parser.bytes.GhostJsonFlatReader
import com.ghost.serialization.proto.ghostProtoInternalUseFlatReader
import org.springframework.http.HttpInputMessage
import org.springframework.http.HttpOutputMessage
import org.springframework.http.MediaType
import org.springframework.http.converter.AbstractGenericHttpMessageConverter
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.http.converter.HttpMessageNotWritableException
import java.lang.reflect.Type
import kotlin.reflect.KClass

/**
 * Spring `HttpMessageConverter` implementation that uses Ghost Serialization.
 *
 * Resolves `List` / `Set` / `Map` generics via [GhostSpringTypeSerializers] (parity with
 * Retrofit / Ktor). Read/write use the declared [Type], not only the erased [Class].
 *
 * Resolves serializers through [registry] (defaults to the global [Ghost] singleton) rather than
 * calling [Ghost] directly, so tests can substitute a fake [GhostRegistry].
 *
 * **Read path:** Reads the request body into a pooled buffer and feeds it directly to the pooled
 * flat reader. The buffer is reused by later requests, so `RawJson` captures are copied out of it.
 *
 * **Write path:** Serializes through the pooled in-memory `GhostJsonWriter`
 * and writes the resulting [ByteArray] in a single bulk call.
 */
class GhostHttpMessageConverter(
    private val registry: GhostRegistry = Ghost
) : AbstractGenericHttpMessageConverter<Any>(
    MediaType.APPLICATION_JSON,
    GhostSpringMediaTypes.APPLICATION_JSON_SUFFIX
) {

    private val typeSerializers = GhostSpringTypeSerializers(registry = registry)

    override fun canRead(type: Type, contextClass: Class<*>?, mediaType: MediaType?): Boolean =
        canRead(mediaType) && typeSerializers.getJsonSerializer(type) != null

    override fun canWrite(type: Type?, clazz: Class<*>, mediaType: MediaType?): Boolean =
        canWrite(mediaType) &&
            typeSerializers.getJsonSerializer(type ?: clazz) != null

    override fun read(
        type: Type,
        contextClass: Class<*>?,
        inputMessage: HttpInputMessage
    ): Any {
        val serializer = typeSerializers.getJsonSerializer(type)
            ?: throw HttpMessageNotReadableException(
                "${Ghost.NOT_FOUND} $type",
                inputMessage
            )
        return deserialize(
            serializer = serializer,
            inputMessage = inputMessage
        )
    }

    override fun readInternal(clazz: Class<out Any>, inputMessage: HttpInputMessage): Any {
        val serializer = typeSerializers.getJsonSerializer(clazz)
            ?: throw HttpMessageNotReadableException(
                "${Ghost.NOT_FOUND} ${clazz.simpleName}",
                inputMessage
            )
        return deserialize(
            serializer = serializer,
            inputMessage = inputMessage
        )
    }

    override fun supports(clazz: Class<*>): Boolean =
        typeSerializers.getJsonSerializer(clazz) != null

    override fun writeInternal(t: Any, type: Type?, outputMessage: HttpOutputMessage) {
        val serializer = resolveWriteSerializer(t = t, type = type)
        GhostStarterHelper.writeToStream(t, serializer, outputMessage.body)
        outputMessage.body.flush()
    }

    private fun decodeRequest(
        serializer: GhostSerializer<Any>,
        reader: GhostJsonFlatReader
    ): Any {
        reader.materializeRawJsonCaptures = true
        reader.applyOptions(
            isStrict = GhostSpringConfig.strict.get(),
            isCoerce = GhostSpringConfig.coerce.get()
        )
        return serializer.deserialize(reader)
    }

    private fun deserialize(
        serializer: GhostSerializer<Any>,
        inputMessage: HttpInputMessage
    ): Any = GhostStreamBuffers.readToScratch(
        stream = inputMessage.body,
        charset = inputMessage.headers.contentType?.charset,
        initialSize = REQUEST_SCRATCH_INITIAL_SIZE
    ) { buffer, length ->
        // @GhostProtoSerialization classes need GhostProtoJsonFlatReader's proto3 leniency.
        // The annotation is BINARY-retained; `serializer.isProto` is the runtime signal.
        if (serializer.isProto) {
            ghostProtoInternalUseFlatReader(bytes = buffer, length = length) { reader ->
                decodeRequest(serializer = serializer, reader = reader)
            }
        } else {
            ghostInternalUseFlatReader(bytes = buffer, limit = length) { reader ->
                decodeRequest(serializer = serializer, reader = reader)
            }
        }
    }

    private fun resolveWriteSerializer(t: Any, type: Type?): GhostSerializer<Any> {
        type?.let { declared ->
            typeSerializers.getJsonSerializer(declared)?.let { return it }
        }
        @Suppress("UNCHECKED_CAST")
        return typeSerializers.getJsonSerializer(t.javaClass)
            ?: registry.getSerializer(t::class as KClass<Any>)
            ?: throw HttpMessageNotWritableException(
                "${Ghost.NOT_FOUND} ${t.javaClass.simpleName}. ${Ghost.MISSING_ANN}"
            )
    }
}
