/*
 * 
 * Copyright 2015 Wei-Ming Wu
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 *
 */
package com.github.wnameless.json.flattener;

import static com.github.wnameless.json.flattener.FlattenMode.MONGODB;
import static com.github.wnameless.json.flattener.IndexedPeekIterator.newIndexedPeekIterator;
import static java.util.Collections.EMPTY_MAP;
import static org.apache.commons.lang3.Validate.isTrue;
import java.io.IOException;
import java.io.Reader;
import java.lang.System.Logger.Level;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HexFormat;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.StringEscapeUtils;
import com.github.wnameless.json.base.Jackson3JsonCore;
import com.github.wnameless.json.base.JsonCore;
import com.github.wnameless.json.base.JsonValueBase;
import com.github.wnameless.json.unflattener.JsonUnflattener;

/**
 * 
 * {@link JsonFlattener} flattens any JSON nested objects or arrays into a flattened JSON string or
 * a Map{@literal <Stirng, Object>}. The String key will represents the corresponding position of
 * value in the original nested objects or arrays and the Object value are either String, Boolean,
 * Long, Double or null. <br>
 * <br>
 * For example:<br>
 * A nested JSON<br>
 * { "a" : { "b" : 1, "c": null, "d": [false, true] }, "e": "f", "g":2.3 }<br>
 * <br>
 * can be turned into a flattened JSON <br>
 * { "a.b": 1, "a.c": null, "a.d[0]": false, "a.d[1]": true, "e": "f", "g":2.3 } <br>
 * <br>
 * or into a Map<br>
 * {<br>
 * &nbsp;&nbsp;a.b=1,<br>
 * &nbsp;&nbsp;a.c=null,<br>
 * &nbsp;&nbsp;a.d[0]=false,<br>
 * &nbsp;&nbsp;a.d[1]=true,<br>
 * &nbsp;&nbsp;e=f,<br>
 * &nbsp;&nbsp;g=2.3<br>
 * }
 *
 * @author Wei-Ming Wu
 *
 */
public final class JsonFlattener {

  /**
   * {@link ROOT} is the default key of the Map returned by {@link #flattenAsMap}. When
   * {@link JsonFlattener} processes a JSON string which is not a JSON object or array, the final
   * outcome may not suit in a Java Map. At that moment, {@link JsonFlattener} will put the result
   * in the Map with {@link ROOT} as its key.
   */
  public static final String ROOT = "root";

  /**
   * Returns a flattened JSON string.
   * 
   * @param jsonVal a JSON data which wraps by {@link JsonValueBase}
   * @return a flattened JSON string
   */
  public static String flatten(JsonValueBase<?> jsonVal) {
    return new JsonFlattener(jsonVal).flatten();
  }

  /**
   * Returns a flattened JSON string.
   * 
   * @param json the JSON string
   * @return a flattened JSON string
   */
  public static String flatten(String json) {
    return new JsonFlattener(json).flatten();
  }

  /**
   * Returns a flattened JSON as Map.
   * 
   * @param jsonVal a JSON data which wraps by {@link JsonValueBase}
   * @return a flattened JSON as Map
   */
  public static Map<String, Object> flattenAsMap(JsonValueBase<?> jsonVal) {
    return new JsonFlattener(jsonVal).flattenAsMap();
  }

  /**
   * Returns a flattened JSON as Map.
   * 
   * @param json the JSON string
   * @return a flattened JSON as Map
   */
  public static Map<String, Object> flattenAsMap(String json) {
    return new JsonFlattener(json).flattenAsMap();
  }

  private static final System.Logger LOGGER = System.getLogger(JsonFlattener.class.getName());
  private static final JsonCore<?> jsonCore = new Jackson3JsonCore();
  private final Deque<IndexedPeekIterator<?>> elementIters = new ArrayDeque<>();
  private final JsonValueBase<?> source;
  // Length of the JSON text the source was parsed from, or -1 when a parsed value was given
  private final long inputLength;

  private JsonifyLinkedHashMap<String, Object> flattenedMap;

  private FlattenMode flattenMode = FlattenMode.NORMAL;
  private CharSequenceTranslatorFactory policy = StringEscapePolicy.DEFAULT;
  private Character separator = '.';
  private Character leftBracket = '[';
  private Character rightBracket = ']';
  private PrintMode printMode = PrintMode.MINIMAL;
  private KeyTransformer keyTrans = null;
  private boolean ignoreReservedCharacters = false;
  private Long maxTotalKeyLength = null;
  private KeyLengthBudget keyLengthBudget;
  private UnrestorableKeys unrestorableKeys;

  // Every leaf repeats the whole key path, so the output can grow quadratically with the input, ex:
  // a 40 KB key over 88 KB of fields flattens to 480 million characters. Real JSON measured at most
  // 6 times its minified length in keys and synthetic worst cases about 30 times, so the total key
  // length is capped at 100 times the input text, and never below 10 million characters. The text
  // is measured as given: the parsed value can be far larger, ex: a 6-character 1e300 becomes a
  // 301-digit integer, and Gson or org.json read the 1-character gap in [,] as null(OSS-Fuzz issue
  // 596464741)
  private static final long DEFAULT_KEY_LENGTH_FLOOR = 10_000_000;
  private static final long DEFAULT_KEY_LENGTH_RATIO = 100;

  private static final class KeyLengthBudget {
    private final JsonValueBase<?> source;
    private final long inputLength;
    private long limit;
    private boolean sized;
    private long used;

    private KeyLengthBudget(JsonValueBase<?> source, long inputLength, Long maxTotalKeyLength) {
      this.source = source;
      this.inputLength = inputLength;
      sized = maxTotalKeyLength != null;
      limit = sized ? maxTotalKeyLength : DEFAULT_KEY_LENGTH_FLOOR;
    }

    private void spend(int keyLength) {
      used += keyLength;
      if (used <= limit) return;

      // A parsed value has no text to measure, and the walk it takes instead is deferred until the
      // floor is passed
      if (!sized) {
        sized = true;
        long input = inputLength >= 0 ? inputLength : minimumLength(source);
        limit = Math.max(limit, DEFAULT_KEY_LENGTH_RATIO * input);
      }
      isTrue(used <= limit, "Total length of flattened keys exceeds the maximum allowed(%d)",
          limit);
    }
  }

  // A key wrapped as ["..."] is written as is, so a double quote followed by the right bracket
  // inside it ends the wrapping early and JsonUnflattener restores another structure. Such keys are
  // counted over one flattening, objects inside kept arrays included, and reported in one warning
  private static final class UnrestorableKeys {
    private static final int MAX_LOGGED_KEY_LENGTH = 100;

    private long count;
    private String example;

    private void add(String key) {
      if (count++ == 0) example = key;
    }

    private void warn() {
      if (count == 0) return;
      // The key comes from the input, so it is escaped and truncated before it reaches the log
      String shown = example.length() > MAX_LOGGED_KEY_LENGTH
          ? example.substring(0, MAX_LOGGED_KEY_LENGTH) + "..."
          : example;
      LOGGER.log(Level.WARNING,
          () -> count + " flattened key(s) cannot be unflattened back: the key \""
              + StringEscapeUtils.escapeJava(shown) + "\" contains a double quote followed by the"
              + " right bracket, which ends its bracket-quoted form early");
    }
  }

  // The shortest JSON text which can parse to the value, so the value cannot claim a longer input
  // than it came from: quotes and numbers may be shorter than their parsed form, and Gson or org.json
  // read an empty array element as null. Escapes only make the text longer
  private static long minimumLength(JsonValueBase<?> json) {
    long length = 0;
    Deque<JsonValueBase<?>> pending = new ArrayDeque<>();
    pending.push(json);
    while (!pending.isEmpty()) {
      JsonValueBase<?> val = pending.pop();
      if (val.isObject()) {
        length += 1 + Math.max(val.asObject().size(), 1); // braces and commas
        for (var member : val.asObject()) {
          length += member.getKey().length() + 1; // colon, the key may go unquoted
          pending.push(member.getValue());
        }
      } else if (val.isArray()) {
        length += 1 + Math.max(val.asArray().size(), 1); // brackets and commas
        for (var element : val.asArray()) {
          pending.push(element);
        }
      } else if (val.isString()) {
        length += val.asString().length(); // the string may go unquoted
      } else if (val.isBoolean()) {
        length += val.asBoolean() ? 4 : 5;
      } else if (val.isNumber()) {
        length += 1; // a single digit, or an exponent form such as 1e300
      } // null may be an empty array element
    }
    return length;
  }

  private JsonFlattener newJsonFlattener(JsonValueBase<?> jsonVal) {
    JsonFlattener jf = new JsonFlattener(jsonVal);
    jf.withFlattenMode(flattenMode);
    jf.withStringEscapePolicy(policy);
    jf.withSeparator(separator);
    jf.withLeftAndRightBrackets(leftBracket, rightBracket);
    jf.withPrintMode(printMode);
    jf.withKeyTransformer(keyTrans);
    if (ignoreReservedCharacters) jf.ignoreReservedCharacters();
    return jf;
  }

  /**
   * Creates a JSON flattener by given {@link JsonValueBase}.
   * <p>
   * The flattener only reads the given value and never changes it, so the value may be a read-only
   * one, ex: a view from {@link com.github.wnameless.json.base.JsonValueUtils#unmodifiableValue}.
   * For the same reason, several threads may flatten one value at the same time, as long as nothing
   * changes it meanwhile and its JSON library allows reading from several threads at once.
   * 
   * @param json a {@link JsonValueBase}
   */
  public JsonFlattener(JsonValueBase<?> json) {
    this(Objects.requireNonNull(json), -1);
  }

  private JsonFlattener(JsonValueBase<?> source, long inputLength) {
    this.source = source;
    this.inputLength = inputLength;
  }

  /**
   * Creates a JSON flattener by given {@link JsonCore} and {@link JsonValueBase}.
   * 
   * @param jsonCore a {@link JsonCore}
   * @param json a JSON string
   */
  public JsonFlattener(JsonCore<?> jsonCore, JsonValueBase<?> json) {
    // Measured as a parsed value: its JSON written back may be longer than the text it came from
    this(jsonCore.parse(json.toJson()), -1);
  }

  /**
   * Creates a JSON flattener by given JSON string.
   * 
   * @param json a JSON string
   */
  public JsonFlattener(String json) {
    this(jsonCore, json);
  }

  /**
   * Creates a JSON flattener by given {@link JsonCore} and JSON string.
   * 
   * @param jsonCore a {@link JsonCore}
   * @param json a JSON string
   */
  public JsonFlattener(JsonCore<?> jsonCore, String json) {
    this(jsonCore.parse(json), json.length());
  }

  /**
   * Creates a JSON flattener by given JSON string reader.
   * 
   * @param jsonReader a JSON reader
   * @throws IOException if the jsonReader cannot be read
   */
  public JsonFlattener(Reader jsonReader) throws IOException {
    this(jsonCore, jsonReader);
  }

  /**
   * Creates a JSON flattener by given {@link JsonCore} and JSON string reader.
   * 
   * @param jsonCore a {@link JsonCore}
   * @param jsonReader a JSON string
   * @throws IOException if the jsonReader cannot be read
   */
  public JsonFlattener(JsonCore<?> jsonCore, Reader jsonReader) throws IOException {
    this(jsonCore, new CountingReader(jsonReader));
  }

  private JsonFlattener(JsonCore<?> jsonCore, CountingReader jsonReader) throws IOException {
    this(jsonCore.parse(jsonReader), jsonReader.count);
  }

  // Counts the characters a JsonCore reads, so the input is measured as given while it streams;
  // closing is left to the JsonCore, as before
  private static final class CountingReader extends Reader {
    private final Reader in;
    private long count;

    private CountingReader(Reader in) {
      this.in = Objects.requireNonNull(in);
    }

    @Override
    public int read(char[] cbuf, int off, int len) throws IOException {
      int n = in.read(cbuf, off, len);
      if (n > 0) count += n;
      return n;
    }

    @Override
    public void close() throws IOException {
      in.close();
    }
  }

  /**
   * A fluent setter to setup a mode of the {@link JsonFlattener}.
   * 
   * @param flattenMode a {@link FlattenMode}
   * @return this {@link JsonFlattener}
   */
  public JsonFlattener withFlattenMode(FlattenMode flattenMode) {
    if (flattenMode == null) throw new NullPointerException();
    this.flattenMode = flattenMode;
    flattenedMap = null;
    return this;
  }

  /**
   * A fluent setter to setup the JSON string escape policy.
   * 
   * @param policy any {@link CharSequenceTranslatorFactory} or a {@link StringEscapePolicy}
   * @return this {@link JsonFlattener}
   */
  public JsonFlattener withStringEscapePolicy(CharSequenceTranslatorFactory policy) {
    if (policy == null) throw new NullPointerException();
    this.policy = policy;
    flattenedMap = null;
    return this;
  }

  /**
   * A fluent setter to setup the separator within a key in the flattened JSON. The default
   * separator is a dot(.).
   * 
   * @param separator any character but a double quote, whitespace or a lone surrogate
   * @return this {@link JsonFlattener}
   */
  public JsonFlattener withSeparator(char separator) {
    String separatorStr = String.valueOf(separator);
    isTrue(!separatorStr.matches("[\"\\s]"), "Separator contains illegal character(%s)",
        separatorStr);
    isNotLoneSurrogate("Separator", separator);
    isTrue(!leftBracket.equals(separator) && !rightBracket.equals(separator),
        "Separator(%s) is already used in brackets", separatorStr);

    this.separator = separator;
    flattenedMap = null;
    return this;
  }

  private String illegalBracketsRegex() {
    return "[\"\\s" + Pattern.quote(this.separator.toString()) + "]";
  }

  // A lone surrogate is half of a character: written next to a key part which begins or ends with
  // the other half, it joins that half into one code point, which JsonUnflattener no longer reads
  // as the separator or a bracket, and wrapping the key part cannot help because the wrapping
  // brackets sit next to the neighboring parts in turn
  private static void isNotLoneSurrogate(String name, char c) {
    isTrue(!Character.isSurrogate(c), "%s cannot be a lone surrogate(\\u%s)", name,
        HexFormat.of().withUpperCase().toHexDigits(c));
  }

  /**
   * A fluent setter to setup the left and right brackets within a key in the flattened JSON. The
   * default left and right brackets are left square bracket([) and right square bracket(]).
   * 
   * @param leftBracket any character but a double quote, whitespace, the separator or a lone
   *        surrogate
   * @param rightBracket any character but a double quote, whitespace, the separator or a lone
   *        surrogate
   * @return this {@link JsonFlattener}
   */
  public JsonFlattener withLeftAndRightBrackets(char leftBracket, char rightBracket) {
    isTrue(leftBracket != rightBracket, "Both brackets cannot be the same");
    String leftBracketStr = String.valueOf(leftBracket);
    String rightBracketStr = String.valueOf(rightBracket);
    isTrue(!leftBracketStr.matches(illegalBracketsRegex()),
        "Left bracket contains illegal character(%s)", leftBracketStr);
    isTrue(!rightBracketStr.matches(illegalBracketsRegex()),
        "Right bracket contains illegal character(%s)", rightBracketStr);
    isNotLoneSurrogate("Left bracket", leftBracket);
    isNotLoneSurrogate("Right bracket", rightBracket);

    this.leftBracket = leftBracket;
    this.rightBracket = rightBracket;
    flattenedMap = null;
    return this;
  }

  /**
   * A fluent setter to setup a print mode of the {@link JsonFlattener}. The default print mode is
   * minimal.
   * 
   * @param printMode a {@link PrintMode}
   * @return this {@link JsonFlattener}
   */
  public JsonFlattener withPrintMode(PrintMode printMode) {
    if (printMode == null) throw new NullPointerException();
    this.printMode = printMode;
    return this;
  }

  /**
   * A fluent setter to setup a {@link KeyTransformer} of the {@link JsonFlattener}.
   * 
   * @param keyTrans a {@link KeyTransformer}
   * @return this {@link JsonFlattener}
   */
  public JsonFlattener withKeyTransformer(KeyTransformer keyTrans) {
    this.keyTrans = keyTrans;
    flattenedMap = null;
    return this;
  }

  /**
   * After this option is enable, all reserved characters used in keys will stop to be checked and
   * escaped. <br>
   * <br>
   * Example:<br>
   * <br>
   * Input JSON: {"matrix":{"agent.smith":"1999"}}<br>
   * Flatten with option disable: {"matrix[\"agent.smith\"]":"1999"}<br>
   * Flatten with option enable: {"matrix.agent.smith":"1999"}<br>
   * <br>
   * {@link JsonUnflattener} may cause unpredictable results with the JSON produced by a
   * {@link JsonFlattener} with this option enable.
   * 
   * @return this {@link JsonFlattener}
   */
  public JsonFlattener ignoreReservedCharacters() {
    ignoreReservedCharacters = true;
    return this;
  }

  /**
   * A fluent setter to limit the total length of all flattened keys, which replaces the default
   * limit. Flattening repeats the whole key path for every value, so the output can grow
   * quadratically with the input; when the limit is exceeded, an {@link IllegalArgumentException}
   * is thrown.<br>
   * <br>
   * By default, the total length is limited to 100 times the length of the input JSON text, and
   * never below 10,000,000 characters, which is far above what ordinary JSON needs. A
   * {@link JsonFlattener} created from a parsed {@link JsonValueBase} has no text, so the shortest
   * JSON text that could give the value is used instead. Use {@link Long#MAX_VALUE} to remove the
   * limit.
   * 
   * @param maxTotalKeyLength the maximum total length of all flattened keys
   * @return this {@link JsonFlattener}
   */
  public JsonFlattener withMaxTotalKeyLength(long maxTotalKeyLength) {
    isTrue(maxTotalKeyLength >= 0, "Maximum total key length cannot be negative");
    this.maxTotalKeyLength = maxTotalKeyLength;
    flattenedMap = null;
    return this;
  }

  /**
   * Returns a flattened JSON string.
   * 
   * @return a flattened JSON string
   */
  public String flatten() {
    flattenAsMap();

    if (source.isObject() || isObjectifiableArray())
      return flattenedMap.toString(printMode);
    else
      return javaObj2Json(flattenedMap.get(ROOT));
  }

  private boolean isObjectifiableArray() {
    return source.isArray() && !flattenedMap.containsKey(ROOT);
  }

  private String javaObj2Json(Object obj) {
    if (obj == null) {
      return "null";
    } else if (obj instanceof CharSequence) {
      StringBuilder sb = new StringBuilder();
      sb.append('"');
      sb.append(policy.getCharSequenceTranslator().translate((CharSequence) obj));
      sb.append('"');
      return sb.toString();
    } else if (obj instanceof JsonifyArrayList) {
      JsonifyArrayList<?> list = (JsonifyArrayList<?>) obj;
      return list.toString(printMode);
    } else {
      return JsonifyWriter.jsonifyScalar(obj);
    }
  }

  /**
   * Returns a flattened JSON as Map.
   * 
   * @return a flattened JSON as Map
   */
  public Map<String, Object> flattenAsMap() {
    if (flattenedMap != null) return flattenedMap;

    UnrestorableKeys unrestorable = new UnrestorableKeys();
    flattenWithBudget(new KeyLengthBudget(source, inputLength, maxTotalKeyLength), unrestorable);
    unrestorable.warn();
    return flattenedMap;
  }

  // Objects inside a kept array are flattened by a new JsonFlattener which shares the budget and
  // the count of unrestorable keys
  private Map<String, Object> flattenWithBudget(KeyLengthBudget sharedBudget,
      UnrestorableKeys sharedUnrestorableKeys) {
    keyLengthBudget = sharedBudget;
    unrestorableKeys = sharedUnrestorableKeys;
    flattenedMap = newJsonifyLinkedHashMap();
    try {
      reduceAll();
    } catch (RuntimeException e) {
      // Keep a failed attempt from being cached as a partial result
      flattenedMap = null;
      elementIters.clear();
      throw e;
    }

    return flattenedMap;
  }

  private void reduceAll() {
    reduce(source);

    while (!elementIters.isEmpty()) {
      IndexedPeekIterator<?> deepestIter = elementIters.getLast();
      if (!deepestIter.hasNext()) {
        elementIters.removeLast();
      } else if (deepestIter.peek() instanceof Entry) {
        @SuppressWarnings("unchecked")
        Entry<String, ? extends JsonValueBase<?>> mem =
            (Entry<String, ? extends JsonValueBase<?>>) deepestIter.next();
        reduce(mem.getValue());
      } else { // JsonValue
        JsonValueBase<?> val = (JsonValueBase<?>) deepestIter.next();
        reduce(val);
      }
    }
  }

  private void reduce(JsonValueBase<?> val) {
    if (val.isObject() && val.asObject().iterator().hasNext()) {
      elementIters.add(newIndexedPeekIterator(val.asObject()));
    } else if (val.isArray() && val.asArray().iterator().hasNext()) {
      switch (flattenMode) {
        case KEEP_PRIMITIVE_ARRAYS:
          boolean allPrimitive = true;
          for (JsonValueBase<?> value : val.asArray()) {
            if (value.isArray() || value.isObject()) {
              allPrimitive = false;
              break;
            }
          }

          if (allPrimitive) {
            JsonifyArrayList<Object> array = newJsonifyArrayList();
            for (JsonValueBase<?> value : val.asArray()) {
              array.add(jsonVal2Obj(value));
            }
            flattenedMap.put(computeKey(), array);
          } else {
            elementIters.add(newIndexedPeekIterator(val.asArray()));
          }
          break;
        case KEEP_ARRAYS:
          JsonifyArrayList<Object> array = newJsonifyArrayList();
          for (JsonValueBase<?> value : val.asArray()) {
            array.add(jsonVal2Obj(value));
          }
          flattenedMap.put(computeKey(), array);
          break;
        default:
          elementIters.add(newIndexedPeekIterator(val.asArray()));
      }
    } else {
      String key = computeKey();
      Object value = jsonVal2Obj(val);
      // Check NOT empty JSON object
      if (!ROOT.equals(key) || !EMPTY_MAP.equals(value)) {
        flattenedMap.put(key, value);
      }
    }
  }

  private Object jsonVal2Obj(JsonValueBase<?> val) {
    if (val.isBoolean()) return val.asBoolean();
    if (val.isString()) return val.asString();
    if (val.isNumber()) return val.asNumber();

    switch (flattenMode) {
      case KEEP_ARRAYS:
        if (val.isArray()) {
          JsonifyArrayList<Object> array = newJsonifyArrayList();
          for (JsonValueBase<?> value : val.asArray()) {
            array.add(jsonVal2Obj(value));
          }
          return array;
        } else if (val.isObject()) {
          if (val.asObject().iterator().hasNext()) {
            return newJsonFlattener(val).flattenWithBudget(keyLengthBudget, unrestorableKeys);
          } else {
            return newJsonifyLinkedHashMap();
          }
        }
      default:
        if (val.isArray()) {
          return newJsonifyArrayList();
        } else if (val.isObject()) {
          return newJsonifyLinkedHashMap();
        }
    }

    return null;
  }

  private boolean hasReservedCharacters(String key) {
    if (ignoreReservedCharacters) return false;
    if (flattenMode.equals(MONGODB) && StringUtils.containsAny(key, separator))
      throw new IllegalArgumentException(
          "Key cannot contain separator(" + separator + ") in FlattenMode." + MONGODB);

    return StringUtils.containsAny(key, separator, leftBracket, rightBracket);
  }

  private String computeKey() {
    String key = buildKey();
    keyLengthBudget.spend(key.length());
    return key;
  }

  private String buildKey() {
    if (elementIters.isEmpty()) return ROOT;

    StringBuilder sb = new StringBuilder();
    boolean first = true;
    String unrestorable = null;

    for (IndexedPeekIterator<?> iter : elementIters) {
      if (iter.getCurrent() instanceof Entry) {
        @SuppressWarnings("unchecked")
        String key = ((Entry<String, ? extends JsonValueBase<?>>) iter.getCurrent()).getKey();
        if (keyTrans != null) key = keyTrans.transform(key);
        // Empty string or string with reserved characters must be wrapped in double quotes
        if ((key.isEmpty() && !flattenMode.equals(MONGODB)) || hasReservedCharacters(key)) {
          if (unrestorable == null && endsWrappingEarly(key)) unrestorable = key;
          sb.append(leftBracket);
          sb.append('"');
          sb.append(key);
          sb.append('"');
          sb.append(rightBracket);
        } else {
          // sb.length() cannot be used to detect the first element: in MONGODB mode an empty key
          // is not wrapped, so a leading empty key would leave sb empty and lose the separator
          if (!first) sb.append(separator);
          sb.append(key);
        }
      } else { // JsonValue
        sb.append(flattenMode.equals(MONGODB) ? separator : leftBracket);
        sb.append(iter.getIndex());
        sb.append(flattenMode.equals(MONGODB) ? "" : rightBracket);
      }
      first = false;
    }

    if (unrestorable != null) unrestorableKeys.add(unrestorable);
    return sb.toString();
  }

  // JsonUnflattener ends a wrapped key at the first double quote followed by optional ASCII
  // whitespace and the right bracket, compared as a code point
  private boolean endsWrappingEarly(String key) {
    for (int quote = key.indexOf('"'); quote >= 0; quote = key.indexOf('"', quote + 1)) {
      int i = quote + 1;
      while (i < key.length() && " \t\n\u000B\f\r".indexOf(key.charAt(i)) >= 0) i++;
      if (i < key.length() && key.codePointAt(i) == rightBracket) return true;
    }
    return false;
  }

  private <T> JsonifyArrayList<T> newJsonifyArrayList() {
    JsonifyArrayList<T> array = new JsonifyArrayList<>();
    array.setTranslator(policy.getCharSequenceTranslator());
    return array;
  }

  private <K, V> JsonifyLinkedHashMap<K, V> newJsonifyLinkedHashMap() {
    JsonifyLinkedHashMap<K, V> map = new JsonifyLinkedHashMap<>();
    map.setTranslator(policy.getCharSequenceTranslator());
    return map;
  }

  @Override
  public int hashCode() {
    int result = 27;
    result = 31 * result + source.hashCode();
    return result;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof JsonFlattener)) return false;
    return source.equals(((JsonFlattener) o).source);
  }

  @Override
  public String toString() {
    return "JsonFlattener{source=" + source + "}";
  }

}
