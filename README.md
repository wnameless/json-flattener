![Maven Central Version](https://img.shields.io/maven-central/v/com.github.wnameless.json/json-flattener)
[![codecov](https://codecov.io/gh/wnameless/json-flattener/branch/master/graph/badge.svg)](https://codecov.io/gh/wnameless/json-flattener)
[![OSS-Fuzz](https://oss-fuzz-build-logs.storage.googleapis.com/badges/json-flattener.svg)](https://github.com/google/oss-fuzz/tree/master/projects/json-flattener)

json-flattener
=============
A Java library which flattens nested JSON objects and arrays into a single level of key-value pairs, and unflattens them back.

```
{"user":{"name":"Ada","langs":["en","fr"]}}   <->   {"user.name":"Ada","user.langs[0]":"en","user.langs[1]":"fr"}
```

It works with Jackson 3 (the default), Jackson 2, Gson, org.json and Jakarta JSON-P through [json-base](https://github.com/wnameless/json-base).

## Quick Start
```java
String json = """
    {
      "user": { "name": "Ada", "langs": ["en", "fr"] },
      "active": true,
      "score": 2.5
    }
    """;

String flattened = JsonFlattener.flatten(json);
// {"user.name":"Ada","user.langs[0]":"en","user.langs[1]":"fr","active":true,"score":2.5}

Map<String, Object> flattenedMap = JsonFlattener.flattenAsMap(json);
// The same pairs as a Map; its toString() is the JSON above

String nested = JsonUnflattener.unflatten(flattened);
// {"user":{"name":"Ada","langs":["en","fr"]},"active":true,"score":2.5}

Map<String, Object> nestedMap = JsonUnflattener.unflattenAsMap(flattened);
// {user={name=Ada, langs=[en, fr]}, active=true, score=2.5}
```

## Installation
```xml
<dependency>
  <groupId>com.github.wnameless.json</groupId>
  <artifactId>json-flattener</artifactId>
  <version>${newestVersion}</version>
  <!-- Newest version shows in the maven-central badge above -->
</dependency>
```
**Java 17 or above is required since v0.18.0.** For Java 8, use v0.17.x. json-flattener is a Java module (`com.github.wnameless.json.flattener`).

json-flattener brings Jackson 3 with it, which is all the default setup needs. To use another JSON library, add that library to your own dependencies as well:

| JSON library | JsonCore | Dependency to add |
| --- | --- | --- |
| Jackson 3 (default) | `Jackson3JsonCore` | none |
| Jackson 2 | `JacksonJsonCore` | `com.fasterxml.jackson.core:jackson-databind` |
| Gson | `GsonJsonCore` | `com.google.code.gson:gson` |
| org.json | `OrgJsonCore` | `org.json:json` |
| Jakarta JSON-P | `JakartaJsonCore` | an implementation, ex: `org.eclipse.parsson:jakarta.json` |

See [Choosing a JSON library](#choosing-a-json-library) for how to switch.

## Usage

### Inputs and outputs

| | Input | Output |
| --- | --- | --- |
| `JsonFlattener` | a JSON `String`, a `Reader`, or a parsed tree (`JsonValueBase`) | `flatten()`: a JSON `String`<br>`flattenAsMap()`: a `Map<String, Object>` |
| `JsonUnflattener` | a flattened JSON `String`, a `Reader`, or a flattened `Map<String, ?>` | `unflatten()`: a JSON `String`<br>`unflattenAsMap()`: a `Map<String, Object>` |

The static methods (`JsonFlattener.flatten(json)` and so on) use the default settings. For any other setting, create an instance and chain the `with*` methods, then call one of the output methods:
```java
String flattened = new JsonFlattener(json)
    .withFlattenMode(FlattenMode.MONGODB)
    .withPrintMode(PrintMode.PRETTY)
    .flatten();

try (Reader reader = Files.newBufferedReader(Path.of("data.json"))) {
  Map<String, Object> map = new JsonFlattener(reader).flattenAsMap();
}

String nested = JsonUnflattener.unflatten(JsonFlattener.flattenAsMap(json)); // from a Map
```
JsonUnflattener must use the same settings as the JsonFlattener which produced its input: the same FlattenMode, separator, brackets and KeyTransformer.

When the result cannot be a flat Map, ex: the input is a single value, or an array kept whole by `FlattenMode.KEEP_ARRAYS`, `flattenAsMap()` puts it under the key `"root"` (`JsonFlattener.ROOT`):
```java
JsonFlattener.flattenAsMap("\"text\"");                                              // {"root":"text"}
new JsonFlattener("[[123]]").withFlattenMode(FlattenMode.KEEP_ARRAYS).flattenAsMap(); // {"root":[[123]]}
```

### FlattenMode

| Mode | `{"a":{"b":[1,[2,3],{"c":4}]}}` flattens to |
| --- | --- |
| `NORMAL` (default) | `{"a.b[0]":1,"a.b[1][0]":2,"a.b[1][1]":3,"a.b[2].c":4}` |
| `KEEP_ARRAYS` | `{"a.b":[1,[2,3],{"c":4}]}` (objects inside arrays are still flattened) |
| `KEEP_PRIMITIVE_ARRAYS` | `{"a.b[0]":1,"a.b[1]":[2,3],"a.b[2].c":4}` (keeps arrays holding only strings, numbers, booleans and nulls) |
| `MONGODB` | `{"a.b.0":1,"a.b.1.0":2,"a.b.1.1":3,"a.b.2.c":4}` (dot notation) |

```java
String flattened = new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten();
String nested = new JsonUnflattener(flattened).withFlattenMode(FlattenMode.KEEP_ARRAYS).unflatten();
```
In `MONGODB` mode a key which contains the separator throws `IllegalArgumentException`, unless [ignoreReservedCharacters](#keys-with-dots-or-brackets) is set, and an object key which looks like an array index comes back as an array (see [Round trip and security](#round-trip-and-security)).

### Keys with dots or brackets
In the default mode, a key which contains the separator or a bracket is wrapped in brackets and quotes, so it can be unflattened back:
```java
JsonFlattener.flatten("{\"a.b\":{\"[c]\":1}}");
// {"[\"a.b\"][\"[c]\"]":1}

JsonUnflattener.unflatten("{\"[\\\"a.b\\\"][\\\"[c]\\\"]\":1}");
// {"a.b":{"[c]":1}}
```
`ignoreReservedCharacters()` turns off the wrapping, and the check of `MONGODB` mode. Keys written that way may not unflatten to the same structure:
```java
String json = "{\"matrix\":{\"agent.smith\":\"1999\"}}";

JsonFlattener.flatten(json);
// {"matrix[\"agent.smith\"]":"1999"}

new JsonFlattener(json).ignoreReservedCharacters().flatten();
// {"matrix.agent.smith":"1999"}

new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB).flatten();
// throws IllegalArgumentException: Key cannot contain separator(.) in FlattenMode.MONGODB

new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB).ignoreReservedCharacters().flatten();
// {"matrix.agent.smith":"1999"}
```

### Separator and brackets
The separator (default `.`) and the brackets around array indices (default `[` and `]`) can be any characters other than a double quote, whitespace and a lone surrogate:
```java
String flattened = new JsonFlattener("{\"abc\":{\"def\":[123]}}")
    .withSeparator('*')
    .withLeftAndRightBrackets('(', ')')
    .flatten();
// {"abc*def(0)":123}

new JsonUnflattener(flattened).withSeparator('*').withLeftAndRightBrackets('(', ')').unflatten();
// {"abc":{"def":[123]}}
```
`MONGODB` mode writes no brackets, but its separator can still be changed, ex: `withSeparator('/')` gives `{"abc/def/0":123}`.

### KeyTransformer
A KeyTransformer changes each key before it is written. Give the unflattener the reverse transformation:
```java
String json = "{\"abc\":{\"de.f\":123}}";

// MONGODB mode refuses the dot inside "de.f", so it is replaced first
String flattened = new JsonFlattener(json)
    .withFlattenMode(FlattenMode.MONGODB)
    .withKeyTransformer(key -> key.replace('.', '_'))
    .flatten();
// {"abc.de_f":123}

new JsonUnflattener(flattened)
    .withFlattenMode(FlattenMode.MONGODB)
    .withKeyTransformer(key -> key.replace('_', '.'))
    .unflatten();
// {"abc":{"de.f":123}}
```

### PrintMode
`PrintMode.MINIMAL` (default) writes no whitespace, `PrintMode.PRETTY` indents:
```java
new JsonFlattener("{\"abc\":{\"def\":[1,2]}}").withPrintMode(PrintMode.PRETTY).flatten();
// {
//   "abc.def[0]" : 1,
//   "abc.def[1]" : 2
// }

new JsonUnflattener("{\"abc.def[0]\":1,\"abc.def[1]\":2}").withPrintMode(PrintMode.PRETTY).unflatten();
// {
//   "abc" : {
//     "def" : [ 1, 2 ]
//   }
// }
```

### StringEscapePolicy
The policy decides which characters `JsonFlattener` escapes in strings. Quotes, backslashes and control characters are always escaped. For the value `太極/` followed by a tab and a quote:

| Policy | Output | Escapes `/` | Escapes non-ASCII |
| --- | --- | --- | --- |
| `DEFAULT` (default) | `"太極/\t\""` | no | no |
| `ALL_BUT_SLASH_AND_UNICODE` | `"太極/\t\""` (the same as `DEFAULT`) | no | no |
| `ALL_BUT_UNICODE` | `"太極\/\t\""` | yes | no |
| `ALL_BUT_SLASH` | `"太極/\t\""` | no | yes |
| `ALL` | `"太極\/\t\""` | yes | yes |

```java
new JsonFlattener(json).withStringEscapePolicy(StringEscapePolicy.ALL).flatten();
```
For anything else, implement `CharSequenceTranslatorFactory` with the translators of Apache Commons Text. This one also escapes `<`, `>` and `&`, so the output can be embedded in HTML:
```java
CharSequenceTranslatorFactory htmlSafe = () -> StringEscapePolicy.DEFAULT.getCharSequenceTranslator()
    .with(new LookupTranslator(Map.of("<", "\\u003C", ">", "\\u003E", "&", "\\u0026")));

new JsonFlattener("{\"html\":{\"tag\":\"<b>A & B</b>\"}}").withStringEscapePolicy(htmlSafe).flatten();
// {"html.tag":"<b>A & B</b>"}
```
A custom policy must still produce valid JSON: keep the escapes of quotes, backslashes and control characters, as building on `DEFAULT` does above.

### Choosing a JSON library
Pass a `JsonCore` to the constructor to parse and write with another library, or with your own configuration of one. Add the library to your dependencies first (see [Installation](#installation)).
```java
// Jackson 3 keeping decimals exact
JsonCore<?> jsonCore = new Jackson3JsonCore(
    JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build());
new JsonFlattener(jsonCore, "{\"price\":1.50}").flatten();   // {"price":1.50}
JsonFlattener.flatten("{\"price\":1.50}");                    // {"price":1.5}, the default Jackson reads a double

// Gson, with your own Gson instance
JsonCore<?> gsonCore = new GsonJsonCore(new GsonBuilder().create());
String flattened = new JsonFlattener(gsonCore, json).flatten();
String nested = new JsonUnflattener(gsonCore, flattened).unflatten();
```
The other cores are `JacksonJsonCore` (Jackson 2), `OrgJsonCore` and `JakartaJsonCore`. Use the same JsonCore for flattening and unflattening.

A tree you have already parsed can be flattened directly, by wrapping it in the value class of its library from json-base. JsonFlattener only reads the tree, it never changes it:
```java
JsonNode node = new JsonMapper().readTree(json);   // Jackson 3
Map<String, Object> map = JsonFlattener.flattenAsMap(new Jackson3JsonValue(node));

// Likewise: new JacksonJsonValue(jsonNode), new GsonJsonValue(jsonElement),
// new OrgJsonValue(jsonObject), new JakartaJsonValue(jsonValue),
// or your own implementation of JsonValueBase
```

**Numbers follow the library.** Each library reads numbers in its own way, and json-flattener keeps what it reads:

| Input | Jackson 3 and 2 (default settings) | Gson, org.json, Jakarta |
| --- | --- | --- |
| `{"a":1.50}` | `{"a":1.5}` | `{"a":1.50}` |
| `{"a":1e2}` | `{"a":100.0}` | `{"a":100}` |
| `{"a":1e400}` | `{"a":"Infinity"}` | `{"a":10000...0}` (all 401 digits) |

JSON has no literal for an infinite number or NaN, so json-flattener writes them as the strings `"Infinity"`, `"-Infinity"` and `"NaN"`, as Jackson does. Unflattening does not turn these strings back into numbers.

### Factories and threads
A `JsonFlattener` or `JsonUnflattener` holds one input and is used once: create one per input, and do not share an instance between threads. To reuse settings, ex: as a Spring bean, use a factory, which builds a new instance for every input:
```java
@Bean
public JsonFlattenerFactory jsonFlattenerFactory() {
  return new JsonFlattenerFactory(jf -> jf.withFlattenMode(FlattenMode.MONGODB), new GsonJsonCore());
}

@Bean
public JsonUnflattenerFactory jsonUnflattenerFactory() {
  return new JsonUnflattenerFactory(ju -> ju.withFlattenMode(FlattenMode.MONGODB), new GsonJsonCore());
}

// Anywhere else
String flattened = jsonFlattenerFactory.build(json).flatten();   // {"a.0":1,"a.1.b":2} for {"a":[1,{"b":2}]}
String nested = jsonUnflattenerFactory.build(flattened).unflatten();
```
- `build` accepts the same inputs as the constructors.
- A factory can be shared between threads as long as its configurer and its JsonCore can be used from several threads at once.
- Several threads may flatten one parsed tree at the same time, as long as nothing changes the tree meanwhile, since flattening only reads it.

## Limits and caveats

### Size limits
Flattened keys repeat the full path of every value, and an index in a key makes unflattening pad an array with nulls up to it. So a small input can ask for a huge output, ex: a 128 KB JSON with one long key over many fields would flatten to nearly 500 million characters, and the short key `"[200000000]"` asks for an array of 200 million elements. Default limits stop such input; ordinary JSON stays far below them. Exceeding a limit throws `IllegalArgumentException`.

| Limit | Default | Override |
| --- | --- | --- |
| Total length of all flattened keys | 100 times the length of the input JSON text, at least 10,000,000 characters; for a parsed `JsonValueBase`, the shortest JSON text that could give it | `JsonFlattener#withMaxTotalKeyLength(long)` |
| Array elements created from indexed keys, padded nulls included | total length of all keys in the input plus 10,000 | `JsonUnflattener#withMaxArrayElements(long)` |
| Parts of a single key, which become nesting levels | 500 | `JsonUnflattener#withMaxNestingDepth(int)` |

```java
// Raises the limits for input you trust
String flattened = new JsonFlattener(json).withMaxTotalKeyLength(Long.MAX_VALUE).flatten();
String nested = new JsonUnflattener(flattened).withMaxArrayElements(Long.MAX_VALUE).unflatten();

// Applies them to every instance of a factory
JsonFlattenerFactory factory = new JsonFlattenerFactory(jf -> jf.withMaxTotalKeyLength(50_000_000));
```
`unflatten()` writes its output with the JsonCore, so the JSON library's own limits apply as well, ex: Jackson 3 writes at most 500 levels unless the ObjectMapper given to `Jackson3JsonCore` raises its `StreamWriteConstraints`, while `unflattenAsMap()` writes no JSON. JSON writers and the conversion to a Map are recursive, so how deep they reach also depends on the thread stack size; raising `withMaxNestingDepth` far enough ends in a `StackOverflowError`.

### Round trip and security
`JsonUnflattener` undoes what `JsonFlattener` does, but the round trip is a best effort, not a guarantee. A flattened key is text in which separators, brackets and quotes carry structure, so some inputs come back in another shape:

| Case | Example |
| --- | --- |
| `MONGODB` mode: an object key which looks like an array index | `{"a":{"1":2}}` -> `{"a.1":2}` -> `{"a":[null,2]}` |
| `MONGODB` mode: an array at the root | `[{"a":1}]` -> `{".0.a":1}` -> `{"":[{"a":1}]}` |
| `MONGODB` mode: a key with brackets directly below an empty key | `{"":{"a[1]":1}}` -> `{"[\"a[1]\"]":1}` -> `{"a[1]":1}` |
| A key containing a double quote followed by `]` | `{"a\"].b":1}` -> `{"[\"a\"].b\"]":1}` -> `{"a":{"b\"":1}}` |
| Different settings for flattening and unflattening | `{"a":{"b":1}}` -> `{"a.b":1}` -> `{"a.b":1}` when unflattened with separator `,` |
| `ignoreReservedCharacters()` | `{"a.b":1}` in MONGODB mode -> `{"a.b":1}` -> `{"a":{"b":1}}` |

- **Index-like keys:** dot notation cannot tell the field `"1"` from the index `1`. A key too large to pad as an index throws `IllegalArgumentException`.
- **Quote and bracket:** a key wrapped in brackets and quotes is written as is, and its wrapping ends at the first double quote followed by the right bracket, whitespace between them allowed. This holds in every FlattenMode, and `JsonFlattener` logs a warning through `System.Logger` when it writes such a key.
- **`ignoreReservedCharacters()`:** it skips the key check, which permits keys that cannot be parsed back. It is a `JsonFlattener` option only.
- **Hand-made input:** keys which put different things on the same path cannot come from JsonFlattener. JsonUnflattener throws `IllegalArgumentException` naming the key when it meets them, ex: `{"a.b":"x","a.b.c":1}`, where `"a.b"` holds a value and `"a.b.c"` needs an object there. In the reverse order, `{"a.b.c":1,"a.b":"x"}`, the later key overwrites the earlier one and gives `{"a":{"b":"x"}}`. Outside `MONGODB` mode, a flattened key made of unwrapped separators and brackets only, ex: `{".":1}`, throws `IllegalArgumentException` as well; JsonFlattener writes the key `"."` as `["."]`, which is restored.

Because of the above, **the flattened form must not be used as a security boundary.** Validating, filtering or deduplicating flattened keys and then unflattening the result is unsafe: a value may end up at a path other than the one which was checked. Run such checks on the JSON structure itself, or on the data after unflattening.

json-flattener is continuously fuzzed by [Google OSS-Fuzz](https://github.com/google/oss-fuzz/tree/master/projects/json-flattener), which builds the `master` branch; the fuzz targets live in [`src/test/java/com/example`](https://github.com/wnameless/json-flattener/tree/master/src/test/java/com/example).

## Version notes
The full history is in [release-notes](https://github.com/wnameless/json-flattener/blob/master/release-notes).

| Version | Change |
| --- | --- |
| v0.19.2 | `JakartaJsonCore` unflattens correctly (json-base 3.2.0); before, it returned `{}` or threw for every input |
| v0.19.0 | [Size limits](#size-limits) |
| v0.18.0 | Java 17 required; Jackson 3 becomes the default, Jackson 2 stays available as `JacksonJsonCore` |
| v0.16.0 | json-base supports Jackson, Gson, org.json and Jakarta JSON-P |
| v0.14.0 | `JsonFlattenerFactory` and `JsonUnflattenerFactory` |
| v0.13.0 | `ignoreReservedCharacters()` |
| v0.12.0 | `JsonCore`: a JSON library of your choice, or your own configuration of one |
| v0.11.0 | `JsonUnflattener.unflatten(Map)` and `unflattenAsMap()` |
| v0.10.0 | The Map from `flattenAsMap()` serializes to exactly the JSON from `flatten()` |
| v0.9.0 | Java module |
| v0.8.0 | `FlattenMode.KEEP_PRIMITIVE_ARRAYS`; `flattenAsMap(JsonValueBase)` since v0.8.1 |
| v0.7.0 | Group ID changes from `com.github.wnameless` to `com.github.wnameless.json`; `JsonValueBase` input |
| v0.6.0 | `StringEscapePolicy` `DEFAULT`, `ALL` and the `ALL_BUT_*` policies replace `NORMAL` and `ALL_UNICODES`; `DEFAULT` becomes the default |
| v0.5.0 | `CharSequenceTranslatorFactory` for custom escaping |
| v0.4.0 | `FlattenMode.MONGODB`; `KeyTransformer` |
| v0.3.0 | Custom brackets; `Reader` input |
| v0.2.0 | `FlattenMode`, `StringEscapePolicy`, custom separator, `PrintMode` |
