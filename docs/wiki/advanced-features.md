# Advanced Features

[![Core](https://img.shields.io/badge/Core-gray.png?style=flat&logo=cpu-z&logoColor=white)](advanced-features.md)

This page documents Ghost's advanced capabilities that have no equivalent in Gson, Moshi, KotlinX Serialization, or Jackson.

---

## Format compatibility

Ghost generates separate code paths for **JSON** (default via `@GhostSerialization`), **proto3 JSON** (`@GhostProtoSerialization`), and **YAML** (opt-in via `@GhostYamlSerialization` on the same class). Not every annotation applies to every format.

### Cross-format (JSON + proto3 JSON + YAML when codegen runs)

| Annotation / capability | Notes |
|:---|:---|
| `@GhostName` | Wire key override on all generated paths |
| `@GhostIgnore` | Property skipped on read/write everywhere |
| Plain scalars, enums, `List`/`Set`/`Map` of compatible types | YAML requires `@GhostYamlSerialization` + compatible shape |
| `@GhostStrict` / `@GhostCoerce` | Runtime reader flags — JSON readers today; YAML reader supports coerce/strict fields where wired in adapters |

### JSON-only (KSP error if combined with `@GhostYamlSerialization`)

| Feature | Why |
|:---|:---|
| `@GhostResilient` | Uses `decodeResilient` on JSON readers only |
| `@GhostJsonEnvelope` + payload annotations | Envelope/discriminator model is JSON-specific |
| Sealed hierarchies + `@GhostFallback` | Discriminator polymorphism |
| `@GhostSerialization(inferred = true)` | Field-presence polymorphism |
| `@GhostFlatten` / `@GhostWrap` / `@GhostWrappedKeys` | JSON path navigation / proto oneof wiring |
| `@GhostDecoder` / `@GhostEncoder` | Hand-written JSON reader/writer signatures |
| Contextual serializers | Registry hooks tied to JSON codegen |
| `RawJson` | Captures raw JSON bytes |
| Non-proto `ByteArray` | Opaque JSON bytes (proto uses Base64 via `@GhostProtoSerialization`) |
| Nested `@GhostSerialization` types in YAML graphs | YAML codegen supports flat DTOs only; enum properties (direct, `List`, `Map` values) are supported when the enum is also annotated with `@GhostYamlSerialization` |

`@GhostJsonSchema` ([§11](#11-json-schema-for-ai-models-ghostjsonschema)) describes the JSON form only. It can share a class with `@GhostYamlSerialization`, but not with `@GhostProtoSerialization`.

### Proto3 JSON (`@GhostProtoSerialization`)

Use **`@GhostProtoSerialization`** on the message class — not plain `@GhostSerialization` — so KSP emits proto3 JSON mapping (`GhostProtoJsonFlatReader`, quoted `int64`, Base64 `bytes`, default omission, `isProto = true`).

| Annotation / capability | Proto3 JSON | With `@GhostYamlSerialization` |
|:---|:---:|:---:|
| `@GhostName` | ✅ | ✅ |
| `@GhostIgnore` | ✅ | ✅ |
| Plain scalars, enums, `List`/`Set`/`Map` | ✅ | ✅ when shape is YAML-flat |
| `@GhostWrappedKeys` + nested `@GhostSerialization` (`inferred` oneof payloads) | ✅ see [Protobuf §4](usage-protobuf.md#4-oneof-mapping) | ❌ structural — KSP error |
| `@GhostStrict` / `@GhostCoerce` | ✅ runtime reader flags | ✅ where adapters wire them |
| `@GhostYamlSerialization` | — | ✅ opt-in YAML on same class |
| `@GhostResilient` | ✅ JSON/proto readers (`decodeResilient`) | ❌ KSP error |
| `@GhostJsonEnvelope` + payload annotations | ❌ JSON-only wire shape | ❌ |
| `@GhostFlatten` / `@GhostWrap` | ❌ REST JSON paths, not proto3 JSON | ❌ |
| Sealed + `@GhostFallback` / top-level `inferred` on the message | ❌ use `@GhostWrappedKeys` oneof instead | ❌ |
| `@GhostDecoder` / `@GhostEncoder` | ❌ generated proto mapping instead | ❌ |
| `RawJson` | ❌ | ❌ |
| Non-proto `ByteArray` (opaque JSON bytes) | ❌ use proto `ByteArray` → Base64 | ❌ on non-proto bytes |
| Nested `@GhostSerialization` graphs (beyond oneof) | ❌ not a proto message pattern | ❌ YAML flat DTOs only |

→ **[YAML guide](usage-yaml.md)** · **[Protobuf guide](usage-protobuf.md)**

---

## 1. Resilience & Anti-Explosion

### Polymorphic Fallbacks (`@GhostFallback`)
Define a safe default subclass for unknown discriminator values instead of throwing:

```kotlin
@GhostSerialization
sealed class DeviceEvent {
    @GhostSerialization
    data class Status(val ok: Boolean) : DeviceEvent()

    @GhostFallback
    @GhostSerialization
    data class Unknown(val raw: String = "unknown") : DeviceEvent()
}
// JSON: { "type": "FutureEvent", ... } → DeviceEvent.Unknown()
```

### Field Resilience (`@GhostResilient`)
Catch type mismatches or unknown enums and assign a safe default instead of failing — **JSON readers only**. Not emitted for YAML; combining `@GhostResilient` with `@GhostYamlSerialization` is a compile-time error.

```kotlin
@GhostSerialization
data class UserConfig(
    @GhostResilient
    val theme: Theme?,       // null if server sends unknown theme
    @GhostResilient
    val retryCount: Int = 3  // stays 3 if server sends malformed data
)
```

Strict JSON fails the whole request when one field has the wrong shape. With `@GhostResilient` Ghost keeps going:

```json
{ "id": "u1", "name": "Ada", "age": { "years": 36 } }
```

```kotlin
@Serializable
@GhostSerialization
data class User(
    val id: String,
    val name: String,
    @GhostResilient val age: Int = 0,  // object instead of number → 0, parse continues
)
```

### Boolean Coercion
Interpret `0` / `1` as `false` / `true` (useful for legacy APIs):

```kotlin
val user = Ghost.deserialize<User>(json) {
    it.coerceBooleans = true
}
```

### Strict Mode
RFC 8259 syntax validation + unknown key rejection:

```kotlin
val user = Ghost.deserialize<User>(json) {
    it.strictMode = true
}
```

### Decode errors with JSONPath + fix hints
`GhostJsonException.path` / `GhostYamlException.path` is a JSONPath-style location (e.g. `$.user.addresses[1].zip`). Readers keep a lightweight breadcrumb stack (push/pop only); the path string is built **only when throwing**, so successful parses do not pay string concatenation.

- **JSON** (flat, string, streaming) and **Proto3 JSON** (inherits flat): full cursor path + hints.
- **YAML** (cursor / typed deserialize on the AST): same tracker and `Hint:` line. Byte-parse errors (lexer/anchors before the AST exists) keep `path = "$"` on purpose — inventing a deeper path would be wrong — and carry `line` and `column` (from 1, the column in characters; the JSON exception counts both from 0, in bytes) and `position` (byte offset) instead, which are `-1` in cursor errors. Alias use-sites report the **referencing** path (e.g. `$.user.age`), not the `&anchor` definition site. Merge keys (`<<`) appear as local fields after expansion.

When the error kind has a clear remediation, `.hint` (also appended as `Hint: …` on `message`, so stack traces show it) suggests the fix. Unknown/generic failures omit the hint to avoid noise.

Missing required fields are validated **before** `endObject`, and codegen calls `throwMissingRequiredField` so the path includes the missing key (e.g. `$.name`).

```kotlin
try {
    Ghost.deserialize<User>(bytes)
    // or Ghost.decodeFromYaml<User>(yaml)
} catch (e: GhostJsonException) {
    println(e.path)     // $.user.age
    println(e.hint)     // Enable coerceStringsToNumbers: …
    println(e.message)  // … [at line …, col …, path $.user.age]\nHint: …
} catch (e: GhostYamlException) {
    println(e.path)     // $.user.age
    println(e.message)  // … [path $.user.age]\nHint: …
    // YAML that cannot be parsed:
    println(e.line)     // 3
    println(e.message)  // Expected ':' after key 'title' (line 3, column 6)
}
```

---

## 2. Custom Field Decoders & Encoders

Use `@GhostDecoder` / `@GhostEncoder` for property-specific parsing logic — the generated code calls your function **directly** (no virtual dispatch, no boxing):

```kotlin
import com.ghost.serialization.parser.streaming.GhostJsonReader
import com.ghost.serialization.parser.streaming.nextString
import com.ghost.serialization.parser.strings.GhostJsonStringReader
import com.ghost.serialization.parser.strings.nextString
import com.ghost.serialization.writer.bytes.GhostJsonWriter

@GhostSerialization
data class LegacyUser(
    val id: Int,
    @GhostDecoder(LegacyUtils::class, "parseDate")
    @GhostEncoder(LegacyUtils::class, "writeDate")
    val birthDate: Long // Receives "15-05-2026", stores as epoch Long
)

object LegacyUtils {
    // Signature: (GhostJsonReader) -> T  — or (GhostJsonStringReader) -> T for string-channel models
    fun parseDate(reader: GhostJsonReader): Long {
        val raw = reader.nextString() // e.g. "15-05-2026"
        return someDateParser(raw)
    }

    fun parseDate(reader: GhostJsonStringReader): Long {
        val raw = reader.nextString()
        return someDateParser(raw)
    }

    // Signature: (GhostJsonWriter, T) -> Unit
    fun writeDate(writer: GhostJsonWriter, value: Long) {
        writer.value(someDateFormatter(value))
    }
}
```

> [!IMPORTANT]
> **Zero-overhead design**: Unlike adapter interfaces (Gson / Moshi), Ghost uses static method discovery — no vtable lookup, no boxing of primitive types, fully JIT-inlinable. Prefer `fun(GhostJsonStringReader): T` on decoders that run on string inputs so they skip UTF-8 conversion.

---

## 3. Contextual Serializers

Register global serializers for types you don't own (e.g., `UUID`, `BigDecimal`, `OffsetDateTime`) without cluttering your models:

```kotlin
// 1. Define once
// AbstractGhostSerializer supplies the remaining channels (string writer/reader, flat reader,
// Okio sink/source) by bridging to these two.
object UUIDSerializer : AbstractGhostSerializer<UUID>() {
    override val typeName: String = "UUID"
    override fun serialize(writer: GhostJsonWriter, value: UUID) {
        writer.value(value.toString())
    }
    override fun deserialize(reader: GhostJsonReader): UUID = UUID.fromString(reader.nextString())
}

// 2. Register globally (e.g., in Application.onCreate or DI module)
val appRegistry = object : AbstractGhostRegistry() {
    override fun <T : Any> getSerializer(clazz: KClass<T>): GhostSerializer<T>? =
        if (clazz == UUID::class) UUIDSerializer as GhostSerializer<T> else null
    override fun getAllSerializers() = mapOf(UUID::class to UUIDSerializer)
}
Ghost.addRegistry(appRegistry)

// 3. Use transparently
@GhostSerialization
data class Account(
    val id: UUID,    // ✅ Handled automatically via registry
    val owner: String
)
```

---

## 4. Structural Transformations

### Flatten (`@GhostFlatten`)
Map deeply nested JSON keys directly to class properties — **2–5× faster** than `JsonElement` manipulation:

```kotlin
@GhostSerialization
data class Device(
    val id: String,
    @GhostFlatten("attributes.status.level")
    val batteryLevel: Int
)
// JSON: { "id": "d1", "attributes": { "status": { "level": 85 } } }
// → Device(id="d1", batteryLevel=85)
```

### Wrap (`@GhostWrap`)
The inverse of flattening — nest properties into sub-objects during serialization:

```kotlin
@GhostSerialization
data class User(
    val id: Int,
    @GhostWrap("metadata.info")
    val name: String
)
// Serializes to: { "id": 1, "metadata": { "info": { "name": "John" } } }
```

### Wrapped keys (`@GhostWrappedKeys`)
The inverse of `@GhostWrap` at the **object** level — collapse sibling wire keys into one Kotlin property (SmartThings `@WrappedKeys` parity). Zero-copy capture via `RawJson` slices; synthetic wrapper assembly uses a pooled scratch buffer (no `JsonObject` tree).

```kotlin
@GhostSerialization
data class Device(
    val deviceId: String,
    @GhostWrappedKeys(keys = ["type", "dth", "app", "ble"])
    @GhostName("integration")
    val integration: Integration,
)
// Wire:  { "deviceId": "x", "type": "DTH", "dth": { ... } }
// Model: Device(deviceId = "x", integration = Integration.Dth(...))
```

| Parameter | Behavior |
|-----------|----------|
| `keys` | Wire field names at the current JSON depth that belong to the wrapper property |
| `omitIfEmpty` | When every key is absent or JSON `null`, set the wrapper property to `null` (property must be nullable) |
| `omitIfAbsent` | When any listed key is absent or JSON `null`, set the wrapper property to `null` |

Repeat `@GhostWrappedKeys` on **different properties** to split keys (e.g. `extras12` / `extras34`). Nested hierarchies compose: an outer wrapper can include keys that an inner `@GhostWrappedKeys` model expands again.

---

## 5. Native String Reader (`textChannel`)

The native string channel is generated by default for every `@GhostSerialization` model. It lets `Ghost.deserialize(String)` and `Ghost.encodeToString()` avoid a byte bridge.

```kotlin
// Default: native String reader and writer are generated.
@GhostSerialization
data class TwitterResponse(val statuses: List<Tweet>)
```

```kotlin
// Per-model opt-out; propagates to nested generated types.
@GhostSerialization(textChannel = false)
data class NetworkOnlyResponse(val items: List<Item>)
```

```kotlin
// Module-wide opt-out for byte-first applications.
ksp { arg("ghost.textChannel", "false") }
```

| | `textChannel = true` (default) | `textChannel = false` |
|:---|:---:|:---:|
| `deserialize(String)` path | Native `GhostJsonStringReader` | String → UTF-8 once → byte reader |
| `encodeToString()` path | Native string writer | Bytes bridge |
| Generated code per DTO | Includes string dispatch (about +4 KB) | Smaller |
| Best fit | Mixed inputs or large in-memory strings | Network-byte-only models where binary size matters |

### When to opt out

Keep the default when models regularly cross a `String` API boundary, such as database text columns, caches, files already decoded by another library, or large in-memory JSON documents.

Set `textChannel = false` when all hot paths already provide `ByteArray` or Okio sources and the additional generated code matters more than occasional `String` conversion.

**HTTP adapters (Retrofit, Ktor, Spring MVC/WebFlux)** are byte-first — prefer module-wide:

```kotlin
ksp { arg("ghost.textChannel", "false") }
```

in Android/network modules that only deserialize response bodies / encode request bodies. Keep the default `true` for shared KMP models that also parse large in-memory `String`s.

> [!NOTE]
> `Ghost.deserialize(json: String)` continues to work after opting out. It UTF-8-encodes the string once and delegates to the byte reader.

---

## 6. Byte-First Philosophy

For network operations, always feed raw UTF-8 bytes directly:

```kotlin
// ✅ Optimal — zero-copy bytes fed directly to GhostJsonFlatReader
val user: User = Ghost.deserialize(response.body().bytes())

// ⚠️ Suboptimal — unnecessary UTF-8→UTF-16→UTF-8 round-trip
val user: User = Ghost.deserialize(response.body().string())
```

| Input format | Ghost reader | What is avoided |
|:---|:---|:---|
| `ByteArray` (raw network bytes) | `GhostJsonFlatReader` | Nothing — zero-overhead direct path |
| `BufferedSource` (Okio stream) | `GhostJsonReader` | Full buffer load; O(1) memory for any payload |
| `String` (default `textChannel = true`) | `GhostJsonStringReader` | UTF-8 bridge; native char scan |
| `String` + `textChannel = false` | Bridge → `GhostJsonFlatReader` | Smaller generated code; one UTF-8 encode then byte parse |

¹ Prefer `ByteArray` for network responses either way. Opt out of the string channel only when binary size matters more than occasional `String` parsing (see [§5 — When to opt out](#when-to-opt-out)).

### Align DTO property order with JSON (pro tip)

Ghost’s decode hot path **predicts the next field in declaration order**. When the wire object lists keys in the same order as the `data class` properties, the reader matches the key in one pass and skips closing-quote scan + hash + verify. Out-of-order keys still decode correctly via the perfect-hash fallback — you only leave speed on the table.

> [!TIP]
> **Pro tip:** for maximum decode speed, declare Kotlin properties in the **same order** the producer emits JSON keys. Most backends and Ghost’s own encoder already write fields in a stable order; matching that order is free correctness and a large win on wide objects.

```kotlin
// Wire: {"id":1,"name":"Ada","email":"a@b.c"}
@GhostSerialization
data class User(
    val id: Long,      // 1st key → predicted
    val name: String,  // 2nd key → predicted
    val email: String, // 3rd key → predicted
)

// Same names, worse order for this payload — still correct, more hash fallbacks:
@GhostSerialization
data class UserSlow(
    val email: String,
    val name: String,
    val id: Long,
)
```

`@GhostName` / `@SerialName` only rename the wire key; **property order in the class** is what prediction follows. Extra unknown keys between known ones are fine (skipped); they do not require reordering the DTO.

How the shortcut works → [Architecture §3.1](architecture.md#31-in-order-field-prediction).

### Input encoding (RFC 8259 §8.1)

Ghost's parsers operate on **UTF-8** internally, but every byte and streaming entrypoint
(`Ghost.deserialize(ByteArray)`, `Ghost.deserialize(BufferedSource)`, and the Retrofit / Ktor /
Spring converters) auto-detects and normalizes the three encodings JSON permits:

| Detected input | Handling | Cost |
|:---|:---|:---|
| UTF-8, no BOM (the common case) | Passed through **as-is** | Two byte comparisons, **zero copy / zero alloc** |
| UTF-8 with BOM (`EF BB BF`) | BOM offset skipped | Offset shift only, **no copy** |
| UTF-16 LE/BE (BOM or bare) | Transcoded to UTF-8 once | One buffer allocation + transcode |
| UTF-32 LE/BE (BOM or bare) | Transcoded to UTF-8 once | One buffer allocation + transcode |

Detection uses the leading BOM and the RFC 4627 NUL-byte pattern (e.g. `xx 00` ⇒ UTF-16LE,
`00 xx` ⇒ UTF-16BE). Malformed input — an odd-length UTF-16 stream, a lone surrogate, or a
UTF-32 code point above `U+10FFFF` — raises a `GhostJsonException`.

> [!NOTE]
> The fast path is designed so **99% of payloads (UTF-8 without a BOM) pay nothing** — no
> slowdown and no allocation. Only the rare non-UTF-8 payload pays for a one-time transcode.
> For maximum throughput, always send UTF-8 (the JSON default per RFC 8259).

---

## 7. Opaque JSON fields (`RawJson`)

> **Full type matrix:** supported vs unsupported field types → **[Type System](type-system.md)**.

Use [`RawJson`](../../ghost-api/src/commonMain/kotlin/com/ghost/serialization/types/RawJson.kt) when a model field must hold **arbitrary JSON** (object, array, string, number, boolean, or null) without parsing into a typed structure — the common Gson `JsonElement` migration case.

```kotlin
import com.ghost.serialization.types.RawJson

@GhostSerialization
data class DeviceOnboardingRecord(
    val id: String,
    val metadata: RawJson? = null,
)

@GhostSerialization
data class AttributeState(
    @GhostName("value") val value: RawJson? = null,
    @GhostName("data") val data: Map<String, RawJson>? = null,
)
```

| Type | Wire behavior | Public API |
|:---|:---|:---|
| `RawJson` | Inline JSON passthrough via `captureRawJson()` slice (flat bytes) or owned bytes (string reader) | `kind()`, scalar accessors (`asBooleanOrNull`, `asStringOrNull`, `asDisplayString`, …), `decodeAs<T>()` (ghost-serialization), `decodeToString()`, `contentEquals()` |
| `ByteArray` | Inline passthrough via `captureRawJsonBytes()` (always copies) | Ambiguous name; reference `equals` in `data class` |
| `String` / nested wrapper | Parsed or quoted — **not** opaque passthrough | Avoid for arbitrary JSON |

`RawJson` bytes include JSON delimiters (quotes for strings, brackets for objects/arrays). Two `RawJson` values compare with `==` (content-based `equals`/`hashCode`). When asserting against `ByteArray` or expected JSON text in tests, use `contentEquals()` or `decodeToString()`.

### Scalar access (Gson `JsonElement` migration)

Classify and coerce captured JSON **without building a parse tree**. `kind()` and `isJsonNull` read only the first token (zero allocation). Integer parsing avoids UTF-8 string materialization when the wire form is a plain JSON integer.

```kotlin
when (state.value?.kind()) {
    RawJsonKind.BOOLEAN -> toggle(state.value!!.asBooleanOrNull() == true)
    RawJsonKind.STRING -> label(state.value!!.asStringOrNull().orEmpty())
    RawJsonKind.NUMBER -> label(state.value!!.asDisplayString())
    RawJsonKind.NULL -> clear()
    else -> { /* object/array — parse on demand */ }
}

// Second-stage typed parse without copying the slice (bytes channel):
val product = record.metadata?.decodeAs<Product>()
```

| API | Allocations | Notes |
|:---|:---|:---|
| `kind()` / `isJsonNull` | **0** | First-byte / literal match on slice |
| `asBooleanOrNull()` | **0** | `true` / `false` / `null` literals only |
| `asIntOrNull()` / `asLongOrNull()` | **0** | Integer wire form only (no `.` / `e`) |
| `asDoubleOrNull()` | **0** or 1 | Integer fast path; fraction/exponent decodes UTF-8 once |
| `asStringOrNull()` | **0–1** | ASCII without `\` decodes slice directly |
| `asDisplayString()` | **0–1** | UI/scalar display; objects return full JSON text |
| `decodeAs<T>()` | **0** copy on slice | Uses `GhostJsonFlatReader.resetSlice` (ghost-serialization) |

### Validate, walk and rebuild (experimental)

A service that checks a body, reorders parts of it and sends it back does not need a tree. These functions work on the bytes; they need `@OptIn(ExperimentalGhostRawJsonApi::class)` and may change in any release.

```kotlin
@OptIn(ExperimentalGhostRawJsonApi::class)
class NewestFirst : AbstractRawJsonTransformer() {
    override fun transformElements(elements: List<RawJson>): List<RawJson> = elements.reversed()
}

@OptIn(ExperimentalGhostRawJsonApi::class)
fun newestFirst(body: ByteArray): ByteArray? {
    val document = RawJson.parseUtf8OrNull(body) ?: return null // malformed: answer 400
    return document.transform(NewestFirst()).bytes
}
```

| API | What it does |
|:---|:---|
| `RawJson.parseUtf8(bytes)` | Accepts exactly one JSON value, with optional whitespace around it, and returns a slice of `bytes`. Throws `GhostJsonException` otherwise |
| `RawJson.parseUtf8OrNull(bytes)` | The same check, returning `null` without creating an exception |
| `forEachElement { }` / `forEachMember { key, value -> }` | Visits children in order as slices. `IllegalArgumentException` if the value is not an array / object |
| `transform(transformer)` | Returns the rebuilt document as a new `RawJson` |
| `transformTo(sink, transformer)` | Writes the same bytes to an Okio `BufferedSink`, without flushing or closing it |
| `GhostJsonWriter.name(key: RawJsonKey)` | Writes a key with the bytes it had in its source document |

A `RawJsonTransformer` can reorder, drop or replace the elements of an array and the members of an object. Containers it opens are written without whitespace. Scalars, keys, and containers for which `shouldDescend` returns `false` are copied as they are, so `1.0`, `1e400` and `"\u0061"` keep their form. Return `false` where nothing needs to change: every level that is opened is scanned again, so the cost grows with depth.

The slices share the input array, so do not change or reuse it while they are in use. Unlike `captureRawJson()`, these functions reject unescaped control characters inside strings; neither checks that the text is valid UTF-8.

See also: **[Type System — Opaque JSON & alternatives](type-system.md#1-supported-out-of-the-box)** and **[Not supported](type-system.md#3-not-supported)**.

---

## 8. External discriminator envelopes (`@GhostJsonEnvelope`)

Webhook, SSE, and EventBridge-style APIs share one wire shape: a **type field** plus **opaque payload JSON**. Ghost generates zero-copy routing on the serializer companion so you never maintain a manual `when` over dozens of fields.

### Fat envelope (SmartThings SSE)

One nullable [`RawJson`](../../ghost-api/src/commonMain/kotlin/com/ghost/serialization/types/RawJson.kt) field per event type:

```kotlin
@GhostJsonEnvelope(discriminator = "eventType", timeField = "eventTime")
@GhostSerialization
data class RawSseEventEnvelope(
    @GhostName("eventType") val eventType: String = "",
    @GhostName("eventTime") val timeMillis: Long = 0L,
    @GhostEnvelopePayload("DEVICE_EVENT", target = DeviceEvent::class)
    @GhostName("deviceEvent") val deviceEvent: RawJson? = null,
    @GhostEnvelopeFallback
    val unknownEvent: RawJson? = null,
)
```

Generated on `RawSseEventEnvelopeSerializer`:

| Method | Returns | Notes |
|:---|:---|:---|
| `routePayload(envelope)` | `RawJson?` | O(1) field select; no re-parse |
| `parsePayload(bytes)` | `RawJson?` | Flat deserialize + route; slice zero-copy |
| `routeTyped(envelope)` | `Any?` | `RawJsonDecode.decode` per `@GhostEnvelopePayload(target=…)` |
| `parseTyped(bytes)` | `Any?` | One-shot bytes → typed payload |

### Generic envelope (`type` + `data`)

Stripe / GitHub / CloudEvents-like single payload field:

```kotlin
@GhostJsonEnvelope(discriminator = "type", dataField = "data")
@GhostSerialization
data class WebhookEnvelope(
    val type: String = "",
    @GhostEnvelopePayload("invoice.paid", target = InvoicePaid::class)
    val data: RawJson? = null,
)
```

When no `@GhostEnvelopePayload` targets are declared, `routePayload` always returns `data` regardless of `type`.

### Annotations

| Annotation | Target | Purpose |
|:---|:---|:---|
| `@GhostJsonEnvelope` | class | Enables routing codegen (`discriminator`, optional `timeField`, optional `dataField`) |
| `@GhostEnvelopePayload("wire.type")` | property | Maps discriminator → nullable `RawJson` field |
| `@GhostEnvelopePayload(..., target = Model::class)` | property | Enables typed `routeTyped` / `parseTyped` |
| `@GhostEnvelopeFallback` | property | `else` branch for unknown discriminators |

Payload properties must be **`RawJson?`**. Requires `@GhostSerialization` on the envelope class.

---

## 9. Platform Limits & Memory

| Limit | Purpose | Defaults |
|:---|:---|:---|
| `maxCollectionSize` | Max elements per `List` / `Map` (DoS protection) | Android **50k**, Native **500k**, JVM **1M** |
| `maxDepth` | Max JSON nesting depth (stack safety) | **255** |
| `maxWarmWriteBufferCapacity` | Retained writer buffer after `reset()` | Android/Native **4 MB**, JVM **8 MB** |

> [!TIP]
> `GhostHeuristics` is `@InternalGhostApi`. Do not depend on it directly. Enforce HTTP body size limits in your HTTP layer (OkHttp, Ktor engine, Spring codec, reverse proxy).

---

## 10. Pre-warming

Reduce cold-start latency by pre-loading the serializer registry before the first request:

```kotlin
// Android: Application.onCreate()
// JVM: application startup hook
Ghost.prewarm()
```

On iOS/Wasm, serializers otherwise resolve lazily through the compiler-plugin link, so `prewarm()` only warms modules registered first:
```kotlin
// iosMain
Ghost.addRegistry(GhostModuleRegistry_shared_utils())
Ghost.prewarm()
```

---

## 11. JSON Schema for AI models (`@GhostJsonSchema`)

AI models can be made to answer in a given shape (structured output, tool parameters) when the request carries a JSON Schema. Written by hand, that schema is a second copy of your DTO, and the two drift apart. `@GhostJsonSchema` generates it from the class that reads the reply:

```kotlin
import com.ghost.serialization.annotations.GhostDescription
import com.ghost.serialization.annotations.GhostJsonSchema
import com.ghost.serialization.annotations.GhostName
import com.ghost.serialization.annotations.GhostSerialization

@GhostJsonSchema
@GhostSerialization
@GhostDescription("A support ticket read from an email")
data class Ticket(
    @GhostDescription("One sentence, in the language of the email")
    val summary: String,
    val priority: Priority,
    @GhostName("order_id")
    val orderId: String?,
    val actions: List<TicketAction>,
)

@GhostSerialization
enum class Priority {
    @GhostName("low")
    LOW,

    @GhostName("urgent")
    URGENT
}

@GhostSerialization
sealed class TicketAction {
    @GhostSerialization
    data class Refund(val amount: Double) : TicketAction()

    @GhostSerialization
    data class Reply(val text: String) : TicketAction()
}
```

Put the schema where your provider expects it, and read the reply with the same class:

```kotlin
val format = """{"type":"json_schema","schema":${Ghost.schema<Ticket>()}}"""

// The model's answer to a request that carries `format`:
val reply = """{"summary":"Broken cup","priority":"urgent","actions":[{"type":"Refund","amount":12.5}]}"""

val ticket = Ghost.deserialize<Ticket>(json = reply)
```

`Ghost.schema<Ticket>()` returns this text without the line breaks. It is a constant written at compile time, so the call works on every target and uses no reflection:

```json
{
  "description": "A support ticket read from an email",
  "type": "object",
  "properties": {
    "summary": {"description": "One sentence, in the language of the email", "type": "string"},
    "priority": {"type": "string", "enum": ["low", "urgent"]},
    "order_id": {"type": ["string", "null"]},
    "actions": {"type": "array", "items": {"$ref": "#/$defs/TicketAction"}}
  },
  "required": ["summary", "priority", "actions"],
  "additionalProperties": false,
  "$defs": {
    "TicketAction": {
      "anyOf": [{"$ref": "#/$defs/TicketAction_Refund"}, {"$ref": "#/$defs/TicketAction_Reply"}]
    },
    "TicketAction_Refund": {
      "type": "object",
      "properties": {"type": {"type": "string", "enum": ["Refund"]}, "amount": {"type": "number"}},
      "required": ["type", "amount"],
      "additionalProperties": false
    },
    "TicketAction_Reply": {
      "type": "object",
      "properties": {"type": {"type": "string", "enum": ["Reply"]}, "text": {"type": "string"}},
      "required": ["type", "text"],
      "additionalProperties": false
    }
  }
}
```

Only the class you ask for needs `@GhostJsonSchema`; the classes inside it need nothing new. A class without it gets no extra generated code, and `Ghost.schema` on it throws an `IllegalArgumentException` that says what to add.

### Annotations

| Annotation | Target | Purpose |
|:---|:---|:---|
| `@GhostJsonSchema` | class with `@GhostSerialization` | Generates the schema |
| `@GhostDescription("...")` | class, property | Text the model reads next to that class or field; a property's text replaces its class's. Not used on enum constants or on the property inside a `value class` |

### How each type is described

| Kotlin | JSON Schema |
|:---|:---|
| `String`, `Boolean` | `string`, `boolean` |
| Every integer type, signed or unsigned | `integer`, without its range |
| `Double`, `Float` | `number` |
| Enum | `string` with an `enum` of the wire names |
| `List<T>`, `Set<T>`, `IntArray`, `LongArray`, `FloatArray`, `DoubleArray`, `BooleanArray` | `array` with `items` |
| `Map<String, T>` | `object` whose `additionalProperties` describe `T` |
| `value class` | The type it wraps |
| Nested or recursive class | `$ref` to `$defs`; its properties in the order of the class |
| Sealed class | `anyOf` its subclasses, each with its discriminator required |
| Nullable | `null` is also accepted |
| Not nullable, without a default | Listed in `required` |

### Compile errors

What Ghost cannot describe truthfully stops the build with the name of the property and the reason. This applies to the annotated class and everything it reaches:

- `@GhostDecoder` / `@GhostEncoder`, `@GhostFlatten`, `@GhostWrap` and `@GhostWrappedKeys`
- `RawJson`, `ByteArray`, `Char`, and `Map` keys other than `String`
- a type Ghost generates no serializer for, such as `UUID`, a `typealias`, and a class from another Gradle module
- a property in the class body, or one named like the discriminator
- `inferred = true`, a sealed, value or enum class as a sealed subclass, a subclass of two sealed parents with different discriminators, and `@GhostProtoSerialization`

### Limits

- **Providers accept different subsets.** Some require every property in `required` (declare them without a default and not nullable), reject a sealed class at the root (put it in a property), or reject `Map` or recursive classes. Check the rules of yours.
- **Unknown keys**: the schema forbids them, as providers ask; Ghost still skips them when reading.
- **The discriminator** is always required by the schema; Ghost also reads a subclass asked for directly, or one with `@GhostFallback`, without it.
- **Integers** out of range (`300` in a `Byte`) or written with a decimal point (`1.0`) satisfy the schema, and Ghost rejects them.
- The schema describes JSON. On a class that also has `@GhostYamlSerialization`, it does not cover the YAML form.

---

← [Back to README](../../README.md) | [Architecture →](architecture.md) | [Installation →](installation.md)
