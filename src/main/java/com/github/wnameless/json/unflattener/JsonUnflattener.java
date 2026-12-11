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
package com.github.wnameless.json.unflattener;

import static com.github.wnameless.json.flattener.FlattenMode.MONGODB;
import static org.apache.commons.lang3.Validate.isTrue;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.github.wnameless.json.base.Jackson3JsonCore;
import com.github.wnameless.json.base.JsonArrayCore;
import com.github.wnameless.json.base.JsonCore;
import com.github.wnameless.json.base.JsonObjectCore;
import com.github.wnameless.json.base.JsonPrinter;
import com.github.wnameless.json.base.JsonValueCore;
import com.github.wnameless.json.flattener.FlattenMode;
import com.github.wnameless.json.flattener.JsonifyLinkedHashMap;
import com.github.wnameless.json.flattener.KeyTransformer;
import com.github.wnameless.json.flattener.PrintMode;

/**
 * 
 * {@link JsonUnflattener} provides a static {@link #unflatten(String)} method to unflatten any
 * flattened JSON string back to nested one.
 * 
 * @author Wei-Ming Wu
 * 
 */
public final class JsonUnflattener {

  /**
   * {@link ROOT} is the default key of the Map returned by {@link #unflattenAsMap}. When
   * {@link JsonUnflattener} processes a JSON string which is not a JSON object or array, the final
   * outcome may not suit in a Java Map. At that moment, {@link JsonUnflattener} will put the result
   * in the Map with {@link ROOT} as its key.
   */
  public static final String ROOT = "root";

  // Every key part is one nesting level, and a recursive JSON writer such as Gson's overflows the
  // stack on a deep enough structure, so keys are capped at Jackson 3's default write limit
  private static final int DEFAULT_MAX_NESTING_DEPTH = 500;

  // An array index in a key is padded with nulls up to its position, so a few bytes such as
  // {"[200000000]":1} used to allocate hundreds of millions of elements. The elements added during
  // one unflattening are capped by the total length of its keys plus this allowance: every element
  // of a flattened array has a key of its own, while sparse handwritten keys still get some room
  private static final int ARRAY_PADDING_ALLOWANCE = 10_000;

  private static final class ArrayPaddingBudget {
    private long remaining;

    private ArrayPaddingBudget(long remaining) {
      this.remaining = remaining;
    }
  }

  private static final Pattern naturalNumberPattern = Pattern.compile("\\d+");
  private static final Pattern illegalSeparatorPattern = Pattern.compile("[\"\\s]");

  private final Map<String, Pattern> patternCache = new HashMap<>();

  /**
   * Returns a JSON string of nested objects by the given flattened JSON string.
   * 
   * @param json a flattened JSON string
   * @return a JSON string of nested objects
   */
  public static String unflatten(String json) {
    return new JsonUnflattener(json).unflatten();
  }

  /**
   * Returns a JSON string of nested objects by the given flattened Map.
   * 
   * @param flattenedMap a flattened Map
   * @return a JSON string of nested objects
   */
  public static String unflatten(Map<String, ?> flattenedMap) {
    return new JsonUnflattener(flattenedMap).unflatten();
  }

  /**
   * Returns a Java Map of nested objects by the given flattened JSON string.
   * 
   * @param json a flattened JSON string
   * @return a Java Map of nested objects
   */
  public static Map<String, Object> unflattenAsMap(String json) {
    return new JsonUnflattener(json).unflattenAsMap();
  }

  /**
   * Returns a Java Map of nested objects by the given flattened Map.
   * 
   * @param flattenedMap a flattened Map
   * @return a Java Map of nested objects
   */
  public static Map<String, Object> unflattenAsMap(Map<String, ?> flattenedMap) {
    return new JsonUnflattener(flattenedMap).unflattenAsMap();
  }

  private final JsonCore<?> jsonCore;
  private final JsonValueCore<?> root;

  private FlattenMode flattenMode = FlattenMode.NORMAL;
  private Character separator = '.';
  private Character leftBracket = '[';
  private Character rightBracket = ']';
  private PrintMode printMode = PrintMode.MINIMAL;
  private KeyTransformer keyTrans = null;
  private int maxNestingDepth = DEFAULT_MAX_NESTING_DEPTH;
  private Long maxArrayElements = null;

  private JsonUnflattener newJsonUnflattener(JsonValueCore<?> jsonValue) {
    JsonUnflattener ju = new JsonUnflattener(jsonCore, jsonValue);
    ju.withFlattenMode(flattenMode);
    ju.withSeparator(separator);
    ju.withLeftAndRightBrackets(leftBracket, rightBracket);
    ju.withPrintMode(printMode);
    ju.withKeyTransformer(keyTrans);
    ju.maxNestingDepth = maxNestingDepth;
    ju.maxArrayElements = maxArrayElements;
    return ju;
  }

  private JsonUnflattener(JsonCore<?> jsonCore, JsonValueCore<?> root) {
    this.jsonCore = jsonCore;
    this.root = root;
  }

  private JsonValueCore<?> parseJson(String json) {
    return jsonCore.parse(json);
  }

  /**
   * Creates a JSON unflattener by given JSON string.
   * 
   * @param json a JSON string
   */
  public JsonUnflattener(String json) {
    jsonCore = new Jackson3JsonCore();
    root = parseJson(json);
  }

  /**
   * Creates a JSON unflattener by given {@link JsonCore} and JSON string.
   * 
   * @param jsonCore a {@link JsonCore}
   * @param json a JSON string
   */
  public JsonUnflattener(JsonCore<?> jsonCore, String json) {
    if (jsonCore == null) throw new NullPointerException();
    this.jsonCore = jsonCore;
    root = parseJson(json);
  }

  /**
   * Creates a JSON unflattener by given JSON string reader.
   * 
   * @param jsonReader a JSON reader
   * @throws IOException if the jsonReader cannot be read
   */
  public JsonUnflattener(Reader jsonReader) throws IOException {
    jsonCore = new Jackson3JsonCore();
    root = jsonCore.parse(jsonReader);
  }

  /**
   * Creates a JSON unflattener by given {@link JsonCore} and JSON string reader.
   * 
   * @param jsonCore a {@link JsonCore}
   * @param jsonReader a JSON reader
   * @throws IOException if the jsonReader cannot be read
   */
  public JsonUnflattener(JsonCore<?> jsonCore, Reader jsonReader) throws IOException {
    if (jsonCore == null) throw new NullPointerException();
    this.jsonCore = jsonCore;
    root = jsonCore.parse(jsonReader);
  }

  /**
   * Creates a JSON unflattener by given flattened {@link Map}.
   * 
   * @param flattenedMap a flattened {@link Map}
   */
  public JsonUnflattener(Map<String, ?> flattenedMap) {
    jsonCore = new Jackson3JsonCore();
    root = jsonCore.parse(new JsonifyLinkedHashMap<>(flattenedMap).toString());
  }

  /**
   * Creates a JSON unflattener by given {@link JsonCore} and flattened {@link Map}.
   * 
   * @param jsonCore a {@link JsonCore}
   * @param flattenedMap a flattened {@link Map}
   */
  public JsonUnflattener(JsonCore<?> jsonCore, Map<String, ?> flattenedMap) {
    if (jsonCore == null) throw new NullPointerException();
    this.jsonCore = jsonCore;
    root = jsonCore.parse(new JsonifyLinkedHashMap<>(flattenedMap).toString());
  }

  private Pattern arrayIndexPattern() {
    String regex = Pattern.quote(leftBracket.toString()) + "\\s*\\d+\\s*"
        + Pattern.quote(rightBracket.toString());
    if (!patternCache.containsKey(regex)) {
      patternCache.put(regex, Pattern.compile(regex));
    }
    return patternCache.get(regex);
  }

  private Pattern objectComplexKeyPattern() {
    // [\s\S] is used instead of "." because "." does not match line terminators (LF, CR,
    // NEL, LS, PS). Pattern.DOTALL cannot be used here since keyPartPattern() concatenates the
    // pattern strings and recompiles them, which would drop any compile flag.
    String regex = Pattern.quote(leftBracket.toString()) + "\\s*\"[\\s\\S]*?\"\\s*"
        + Pattern.quote(rightBracket.toString());
    if (!patternCache.containsKey(regex)) {
      patternCache.put(regex, Pattern.compile(regex));
    }
    return patternCache.get(regex);
  }

  private Pattern objectKeyPattern() {
    String regex = "[^" + Pattern.quote(separator.toString())
        + Pattern.quote(leftBracket.toString()) + Pattern.quote(rightBracket.toString()) + "]+";
    if (!patternCache.containsKey(regex)) {
      patternCache.put(regex, Pattern.compile(regex));
    }
    return patternCache.get(regex);
  }

  private Pattern keyPartPattern() {
    if (flattenMode.equals(MONGODB)) {
      String separatorRegex = Pattern.quote(separator.toString());
      // The opening of a bracket-quoted complex key, e.g. ["
      String complexKeyStart = Pattern.quote(leftBracket.toString()) + "\\s*\"";

      // A key part is either a bracket-quoted complex key (which JsonFlattener appends without a
      // separator, e.g. abc["d[e]"]), or a run of non-separator characters that does not contain
      // the opening of a complex key. Whitespace and brackets are legal inside plain keys, so
      // neither \\b nor \\s may be used to delimit them. The plain key quantifier is possessive
      // because a quantified group is compiled into a Pattern$GroupCurly, whose greedy matching
      // recurses once per change of match width and therefore overflows the stack on keys that
      // alternate between BMP characters and surrogate pairs. A plain key run is never backtracked
      // into, so the possessive quantifier matches the very same key parts.
      String regex = objectComplexKeyPattern().pattern() // Bracket-quoted complex key
          + "|(?:(?!" + complexKeyStart + ")[^" + separatorRegex + "])++" // Plain key
          + "|^(?=" + separatorRegex + ")" // Empty string before separator at start
          + "|(?<=" + separatorRegex + ")$" // Empty string after separator at end
          + "|(?<=" + separatorRegex + ")(?=" + separatorRegex + ")"; // Empty strings between
                                                                      // separators

      if (!patternCache.containsKey(regex)) {
        patternCache.put(regex, Pattern.compile(regex));
      }
      return patternCache.get(regex);
    } else {
      String regex = arrayIndexPattern().pattern() + "|" + objectComplexKeyPattern().pattern() + "|"
          + objectKeyPattern().pattern();
      if (!patternCache.containsKey(regex)) {
        patternCache.put(regex, Pattern.compile(regex));
      }
      return patternCache.get(regex);
    }
  }

  /**
   * A fluent setter to setup a mode of the {@link JsonUnflattener}.
   * 
   * @param flattenMode a {@link FlattenMode}
   * @return this {@link JsonUnflattener}
   */
  public JsonUnflattener withFlattenMode(FlattenMode flattenMode) {
    if (flattenMode == null) throw new NullPointerException();
    this.flattenMode = flattenMode;
    return this;
  }

  /**
   * A fluent setter to setup the separator within a key in the flattened JSON. The default
   * separator is a dot(.).
   * 
   * @param separator any character
   * @return this {@link JsonUnflattener}
   */
  public JsonUnflattener withSeparator(char separator) {
    String separatorStr = String.valueOf(separator);
    isTrue(!illegalSeparatorPattern.matcher(separatorStr).matches(),
        "Separator contains illegal character(%s)", separatorStr);
    isTrue(!leftBracket.equals(separator) && !rightBracket.equals(separator),
        "Separator(%s) is already used in brackets", separatorStr);

    patternCache.clear();
    this.separator = separator;
    return this;
  }

  private Pattern illegalBracketsPattern() {
    return Pattern.compile("[\"\\s" + Pattern.quote(separator.toString()) + "]");
  }

  /**
   * A fluent setter to setup the left and right brackets within a key in the flattened JSON. The
   * default left and right brackets are left square bracket([) and right square bracket(]).
   * 
   * @param leftBracket any character
   * @param rightBracket any character
   * @return this {@link JsonUnflattener}
   */
  public JsonUnflattener withLeftAndRightBrackets(char leftBracket, char rightBracket) {
    isTrue(leftBracket != rightBracket, "Both brackets cannot be the same");
    String leftBracketStr = String.valueOf(leftBracket);
    String rightBracketStr = String.valueOf(rightBracket);
    Pattern illegalBracketsPattern = illegalBracketsPattern();
    isTrue(!illegalBracketsPattern.matcher(leftBracketStr).matches(),
        "Left bracket contains illegal character(%s)", leftBracketStr);
    isTrue(!illegalBracketsPattern.matcher(rightBracketStr).matches(),
        "Right bracket contains illegal character(%s)", rightBracketStr);

    patternCache.clear();
    this.leftBracket = leftBracket;
    this.rightBracket = rightBracket;
    return this;
  }

  /**
   * A fluent setter to setup a print mode of the {@link JsonUnflattener}. The default print mode is
   * minimal.
   * 
   * @param printMode a {@link PrintMode}
   * @return this {@link JsonUnflattener}
   */
  public JsonUnflattener withPrintMode(PrintMode printMode) {
    if (printMode == null) throw new NullPointerException();
    this.printMode = printMode;
    return this;
  }

  /**
   * A fluent setter to setup a {@link KeyTransformer} of the {@link JsonUnflattener}.
   * 
   * @param keyTrans a {@link KeyTransformer}
   * @return this {@link JsonUnflattener}
   */
  public JsonUnflattener withKeyTransformer(KeyTransformer keyTrans) {
    this.keyTrans = keyTrans;
    return this;
  }

  /**
   * A fluent setter to limit how many levels a single key may nest, which replaces the default
   * limit of 500. A key nested deeper throws an {@link IllegalArgumentException}.<br>
   * <br>
   * Every key part becomes one nesting level of the output. {@link #unflatten()} writes the output
   * with the {@link JsonCore}, so the JSON library's own limits apply as well, ex: Jackson 3 writes
   * at most 500 levels unless the ObjectMapper of a {@link Jackson3JsonCore} raises its
   * StreamWriteConstraints, while {@link #unflattenAsMap()} writes no JSON. JSON writers and the
   * conversion to a Map are recursive, so how deep they reach also depends on the thread stack
   * size; raising the limit far enough ends in a {@link StackOverflowError}.
   * 
   * @param maxNestingDepth the maximum number of parts in a key, at least 1
   * @return this {@link JsonUnflattener}
   */
  public JsonUnflattener withMaxNestingDepth(int maxNestingDepth) {
    isTrue(maxNestingDepth >= 1, "Maximum nesting depth must be at least 1");
    this.maxNestingDepth = maxNestingDepth;
    return this;
  }

  /**
   * A fluent setter to limit how many array elements the indexed keys may create, which replaces
   * the default limit. An array index pads the array with nulls up to its position (ex:
   * {"a[5]":1} creates 6 elements), so a short key could otherwise allocate an array of any size;
   * when the limit is exceeded, an {@link IllegalArgumentException} is thrown.<br>
   * <br>
   * By default, the number of elements is limited to the total length of all keys in the input
   * plus 10,000, which the output of
   * {@link com.github.wnameless.json.flattener.JsonFlattener} stays within, except an object key
   * which looks like a large array index in {@link FlattenMode#MONGODB}. Use
   * {@link Long#MAX_VALUE} to remove the limit.
   * 
   * @param maxArrayElements the maximum number of array elements created from indexed keys
   * @return this {@link JsonUnflattener}
   */
  public JsonUnflattener withMaxArrayElements(long maxArrayElements) {
    isTrue(maxArrayElements >= 0, "Maximum array elements cannot be negative");
    this.maxArrayElements = maxArrayElements;
    return this;
  }

  // Written by the JsonCore, so the settings it was built with, such as an ObjectMapper's nesting
  // limit, apply to the output as well; those settings may indent it, hence the minimal print
  private String writeByConfig(JsonValueCore<?> jsonValue) {
    switch (printMode) {
      case PRETTY:
        return JsonPrinter.prettyPrint(jsonCore.toJson(jsonValue));
      default:
        return JsonPrinter.minimalPrint(jsonCore.toJson(jsonValue));
    }
  }


  /**
   * Returns a JSON string of nested objects by the given flattened JSON string.
   * 
   * @return a JSON string of nested objects
   */
  public String unflatten() {
    JsonValueCore<?> unflattened = unflattenToValue(newArrayPaddingBudget());
    return root.isObject() || root.isArray() ? writeByConfig(unflattened) : root.toString();
  }

  private ArrayPaddingBudget newArrayPaddingBudget() {
    return new ArrayPaddingBudget(
        maxArrayElements != null ? maxArrayElements : ARRAY_PADDING_ALLOWANCE + totalKeyLength());
  }

  // Objects inside a kept array are unflattened again for every part of the key holding them, so
  // the allowance is measured once over every key of the whole input
  private long totalKeyLength() {
    long length = 0;
    Deque<JsonValueCore<?>> pending = new ArrayDeque<>();
    pending.push(root);
    while (!pending.isEmpty()) {
      JsonValueCore<?> value = pending.pop();
      if (value.isObject()) {
        JsonObjectCore<?> obj = value.asObject();
        Iterator<String> names = obj.names();
        while (names.hasNext()) {
          String name = names.next();
          length += name.length();
          pending.push(obj.get(name));
        }
      } else if (value.isArray()) {
        value.asArray().forEach(pending::push);
      }
    }
    return length;
  }

  // The unflattened structure is built once and handed over as is, so unflattenAsMap and the
  // objects inside kept arrays never write it out and parse it back: that round trip used to add
  // the reading limits of the JSON library, ex: Gson's 255 levels, to the writing ones
  private JsonValueCore<?> unflattenToValue(ArrayPaddingBudget budget) {
    if (root.isArray()) {
      return unflattenArray(root.asArray(), budget).asValue();
    }
    if (!root.isObject()) {
      return root;
    }

    JsonObjectCore<?> flattened = root.asObject();
    JsonValueCore<?> unflattened = flattened.isEmpty() ? jsonCore.parse("{}").asValue() : null;

    Iterator<String> names = flattened.names();
    while (names.hasNext()) {
      String key = names.next();
      JsonValueCore<?> currentVal = unflattened;
      String objKey = null;
      Integer aryIdx = null;
      int depth = 0;

      Matcher matcher = keyPartPattern().matcher(key);
      while (matcher.find()) {
        isTrue(++depth <= maxNestingDepth, "Key nesting depth exceeds the maximum allowed(%d)",
            maxNestingDepth);
        String keyPart = matcher.group();

        if (objKey != null ^ aryIdx != null) {
          if (isJsonArray(keyPart)) {
            currentVal = findOrCreateJsonArray(currentVal, objKey, aryIdx, budget).asValue();
            objKey = null;
            aryIdx = extractIndex(keyPart);
          } else { // JSON object
            if (flattened.get(key).isArray()) { // KEEP_ARRAYS mode
              flattened.set(key, unflattenArray(flattened.get(key).asArray(), budget));
            }
            currentVal = findOrCreateJsonObject(currentVal, objKey, aryIdx, budget).asValue();
            objKey = extractKey(keyPart);
            aryIdx = null;
          }
        }

        if (objKey == null && aryIdx == null) {
          if (isJsonArray(keyPart)) {
            aryIdx = extractIndex(keyPart);
            if (currentVal == null) currentVal = jsonCore.parse("[]").asValue();
          } else { // JSON object
            objKey = extractKey(keyPart);
            if (currentVal == null) currentVal = jsonCore.parse("{}").asValue();
          }
        }

        if (unflattened == null) unflattened = currentVal;
      }

      setUnflattenedValue(flattened, key, currentVal, objKey, aryIdx, budget);
    }

    return unflattened;
  }

  /**
   * Returns a Java Map of nested objects by the given flattened JSON string.
   * 
   * @return a Java Map of nested objects
   */
  public Map<String, Object> unflattenAsMap() {
    JsonValueCore<?> unflattened = unflattenToValue(newArrayPaddingBudget());
    if (unflattened.isObject()) {
      return unflattened.asObject().toMap();
    } else {
      JsonObjectCore<?> jsonObj = jsonCore.parse("{}").asObject();
      jsonObj.set(ROOT, unflattened);
      return jsonObj.toMap();
    }
  }

  private JsonArrayCore<?> unflattenArray(JsonArrayCore<?> array, ArrayPaddingBudget budget) {
    JsonArrayCore<?> unflattenArray = jsonCore.parse("[]").asArray();

    for (JsonValueCore<?> value : array) {
      if (value.isArray()) {
        unflattenArray.add(unflattenArray(value.asArray(), budget));
      } else if (value.isObject()) {
        JsonValueCore<?> obj;
        obj = newJsonUnflattener(value).unflattenToValue(budget);
        unflattenArray.add(obj);
      } else {
        unflattenArray.add(value);
      }
    }

    return unflattenArray;
  }

  private String extractKey(String keyPart) {
    if (objectComplexKeyPattern().matcher(keyPart).matches()) {
      keyPart = keyPart.replaceAll("^" + Pattern.quote(leftBracket.toString()) + "\\s*\"", "");
      keyPart = keyPart.replaceAll("\"\\s*" + Pattern.quote(rightBracket.toString()) + "$", "");
    }

    return keyTrans != null ? keyTrans.transform(keyPart) : keyPart;
  }

  private Integer extractIndex(String keyPart) {
    if (flattenMode.equals(MONGODB))
      return Integer.valueOf(keyPart);
    else
      return Integer.valueOf(keyPart.replaceAll("[" + Pattern.quote(leftBracket.toString())
          + Pattern.quote(rightBracket.toString()) + "\\s]", ""));
  }

  private boolean isJsonArray(String keyPart) {
    return arrayIndexPattern().matcher(keyPart).matches()
        || (flattenMode.equals(MONGODB) && naturalNumberPattern.matcher(keyPart).matches());
  }

  private JsonArrayCore<?> findOrCreateJsonArray(JsonValueCore<?> currentVal, String objKey,
      Integer aryIdx, ArrayPaddingBudget budget) {
    if (objKey != null) {
      JsonObjectCore<?> jsonObj = currentVal.asObject();

      if (jsonObj.get(objKey) == null) {
        JsonArrayCore<?> ary = jsonCore.parse("[]").asArray();
        jsonObj.set(objKey, ary);

        return ary;
      }

      return jsonObj.get(objKey).asArray();
    } else { // aryIdx != null
      JsonArrayCore<?> jsonAry = currentVal.asArray();

      if (jsonAry.size() <= aryIdx || jsonAry.get(aryIdx).isNull()) {
        JsonArrayCore<?> ary = jsonCore.parse("[]").asArray();
        assureJsonArraySize(jsonAry, aryIdx, budget);
        jsonAry.set(aryIdx, ary);

        return ary;
      }

      return jsonAry.get(aryIdx).asArray();
    }
  }

  private JsonObjectCore<?> findOrCreateJsonObject(JsonValueCore<?> currentVal, String objKey,
      Integer aryIdx, ArrayPaddingBudget budget) {
    if (objKey != null) {
      JsonObjectCore<?> jsonObj = currentVal.asObject();

      if (jsonObj.get(objKey) == null) {
        JsonObjectCore<?> obj = jsonCore.parse("{}").asObject();
        jsonObj.set(objKey, obj);

        return obj;
      }

      return jsonObj.get(objKey).asObject();
    } else { // aryIdx != null
      JsonArrayCore<?> jsonAry = currentVal.asArray();

      if (jsonAry.size() <= aryIdx || jsonAry.get(aryIdx).isNull()) {
        JsonObjectCore<?> obj = jsonCore.parse("{}").asObject();
        assureJsonArraySize(jsonAry, aryIdx, budget);
        jsonAry.set(aryIdx, obj);

        return obj;
      }

      return jsonAry.get(aryIdx).asObject();
    }
  }

  private void setUnflattenedValue(JsonObjectCore<?> flattened, String key,
      JsonValueCore<?> currentVal, String objKey, Integer aryIdx, ArrayPaddingBudget budget) {
    JsonValueCore<?> val = flattened.get(key);
    if (objKey != null) {
      if (val.isArray()) {
        JsonArrayCore<?> jsonArray = jsonCore.parse("[]").asArray();
        for (JsonValueCore<?> arrayVal : val.asArray()) {
          jsonArray.add(newJsonUnflattener(arrayVal).unflattenToValue(budget));
        }
        currentVal.asObject().set(objKey, jsonArray);
      } else {
        currentVal.asObject().set(objKey, val);
      }
    } else { // aryIdx != null
      assureJsonArraySize(currentVal.asArray(), aryIdx, budget);
      currentVal.asArray().set(aryIdx, val);
    }
  }

  private void assureJsonArraySize(JsonArrayCore<?> jsonArray, Integer index,
      ArrayPaddingBudget budget) {
    long padding = (long) index - jsonArray.size() + 1;
    if (padding <= 0) return;
    isTrue(padding <= budget.remaining, "Array index(%d) exceeds the allowed number of array elements",
        index);
    budget.remaining -= padding;

    while (index >= jsonArray.size()) {
      jsonArray.add(jsonCore.parse("null"));
    }
  }

  @Override
  public int hashCode() {
    int result = 27;
    result = 31 * result + root.hashCode();
    return result;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof JsonUnflattener)) return false;
    return root.equals(((JsonUnflattener) o).root);
  }

  @Override
  public String toString() {
    return "JsonUnflattener{root=" + root + "}";
  }

}
