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
import java.util.HexFormat;
import java.util.Iterator;
import java.util.Map;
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

  private static final Pattern illegalSeparatorPattern = Pattern.compile("[\"\\s]");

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
   * @param separator any character but a double quote, whitespace or a lone surrogate
   * @return this {@link JsonUnflattener}
   */
  public JsonUnflattener withSeparator(char separator) {
    String separatorStr = String.valueOf(separator);
    isTrue(!illegalSeparatorPattern.matcher(separatorStr).matches(),
        "Separator contains illegal character(%s)", separatorStr);
    isNotLoneSurrogate("Separator", separator);
    isTrue(!leftBracket.equals(separator) && !rightBracket.equals(separator),
        "Separator(%s) is already used in brackets", separatorStr);

    this.separator = separator;
    return this;
  }

  private Pattern illegalBracketsPattern() {
    return Pattern.compile("[\"\\s" + Pattern.quote(separator.toString()) + "]");
  }

  // A lone surrogate is half of a character, which JsonFlattener cannot write as the separator or a
  // bracket: next to a key part which begins or ends with the other half it joins that half into
  // one code point and stops marking the structure of the key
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
    isNotLoneSurrogate("Left bracket", leftBracket);
    isNotLoneSurrogate("Right bracket", rightBracket);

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

  // Objects inside kept arrays share the budget of the whole input, so the allowance is measured
  // once over every key, theirs included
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

      KeyTokenizer keyParts =
          new KeyTokenizer(key, flattenMode.equals(MONGODB), separator, leftBracket, rightBracket);
      // The empty key has no parts to split, it is an object key by itself
      String firstPart = key.isEmpty() ? key : keyParts.next();
      isTrue(firstPart != null, "Key(%s) contains neither an object key nor an array index", key);
      for (String keyPart = firstPart; keyPart != null; keyPart = keyParts.next()) {
        isTrue(++depth <= maxNestingDepth, "Key nesting depth exceeds the maximum allowed(%d)",
            maxNestingDepth);

        Integer partIdx = arrayIndexOf(keyPart);
        if (objKey != null ^ aryIdx != null) {
          if (partIdx != null) {
            currentVal = findOrCreateJsonArray(key, currentVal, objKey, aryIdx, budget).asValue();
            objKey = null;
            aryIdx = partIdx;
          } else { // JSON object
            currentVal = findOrCreateJsonObject(key, currentVal, objKey, aryIdx, budget).asValue();
            objKey = extractKey(keyPart);
            aryIdx = null;
          }
        }

        if (objKey == null && aryIdx == null) {
          if (partIdx != null) {
            aryIdx = partIdx;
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
    keyPart = KeyTokenizer.unquoteComplexKey(keyPart, leftBracket, rightBracket);
    return keyTrans != null ? keyTrans.transform(keyPart) : keyPart;
  }

  // Returns the array index the part stands for, or null if it is an object key. MONGODB mode
  // writes an index as bare digits, and there brackets are ordinary key characters
  private Integer arrayIndexOf(String keyPart) {
    if (flattenMode.equals(MONGODB)) {
      return KeyTokenizer.isNaturalNumber(keyPart) ? parseIndex(keyPart) : null;
    }
    return KeyTokenizer.isBracketedIndex(keyPart, leftBracket, rightBracket)
        ? parseIndex(
            KeyTokenizer.removeBracketsAndWhitespace(keyPart, leftBracket, rightBracket))
        : null;
  }

  // An index beyond the int range is beyond every array as well, so it fails like any other index
  // which is too large
  private static Integer parseIndex(String digits) {
    try {
      return Integer.valueOf(digits);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException(
          "Array index(" + digits + ") exceeds the allowed number of array elements", e);
    }
  }

  private JsonArrayCore<?> findOrCreateJsonArray(String key, JsonValueCore<?> currentVal,
      String objKey, Integer aryIdx, ArrayPaddingBudget budget) {
    if (objKey != null) {
      JsonObjectCore<?> jsonObj = objectOnPath(key, currentVal);

      if (jsonObj.get(objKey) == null) {
        JsonArrayCore<?> ary = jsonCore.parse("[]").asArray();
        jsonObj.set(objKey, ary);

        return ary;
      }

      return arrayOnPath(key, jsonObj.get(objKey));
    } else { // aryIdx != null
      JsonArrayCore<?> jsonAry = arrayOnPath(key, currentVal);

      if (jsonAry.size() <= aryIdx || jsonAry.get(aryIdx).isNull()) {
        JsonArrayCore<?> ary = jsonCore.parse("[]").asArray();
        assureJsonArraySize(jsonAry, aryIdx, budget);
        jsonAry.set(aryIdx, ary);

        return ary;
      }

      return arrayOnPath(key, jsonAry.get(aryIdx));
    }
  }

  private JsonObjectCore<?> findOrCreateJsonObject(String key, JsonValueCore<?> currentVal,
      String objKey, Integer aryIdx, ArrayPaddingBudget budget) {
    if (objKey != null) {
      JsonObjectCore<?> jsonObj = objectOnPath(key, currentVal);

      if (jsonObj.get(objKey) == null) {
        JsonObjectCore<?> obj = jsonCore.parse("{}").asObject();
        jsonObj.set(objKey, obj);

        return obj;
      }

      return objectOnPath(key, jsonObj.get(objKey));
    } else { // aryIdx != null
      JsonArrayCore<?> jsonAry = arrayOnPath(key, currentVal);

      if (jsonAry.size() <= aryIdx || jsonAry.get(aryIdx).isNull()) {
        JsonObjectCore<?> obj = jsonCore.parse("{}").asObject();
        assureJsonArraySize(jsonAry, aryIdx, budget);
        jsonAry.set(aryIdx, obj);

        return obj;
      }

      return objectOnPath(key, jsonAry.get(aryIdx));
    }
  }

  // A key walks through objects and arrays which earlier keys have created. When an earlier key has
  // put something else on its path, ex: "a.b" holds a string where "a.b.c" needs an object, the two
  // keys conflict and no JSON can hold both. JsonFlattener never writes such keys, but hand-made
  // input can contain them, and casting the value would throw whatever the JSON library throws
  private JsonObjectCore<?> objectOnPath(String key, JsonValueCore<?> value) {
    isTrue(value.isObject(),
        "Key(%s) conflicts with another key: it needs an object where another key has put %s", key,
        kindOf(value));
    return value.asObject();
  }

  private JsonArrayCore<?> arrayOnPath(String key, JsonValueCore<?> value) {
    isTrue(value.isArray(),
        "Key(%s) conflicts with another key: it needs an array where another key has put %s", key,
        kindOf(value));
    return value.asArray();
  }

  private static String kindOf(JsonValueCore<?> value) {
    if (value.isObject()) return "an object";
    if (value.isArray()) return "an array";
    return "a value";
  }

  private void setUnflattenedValue(JsonObjectCore<?> flattened, String key,
      JsonValueCore<?> currentVal, String objKey, Integer aryIdx, ArrayPaddingBudget budget) {
    JsonValueCore<?> val = flattened.get(key);
    // The objects inside a kept array are flattened as well. They must be unflattened only once,
    // or a key like "a.b", which the first time restores from ["a.b"], is split the second time
    if (val.isArray()) val = unflattenArray(val.asArray(), budget).asValue();
    if (objKey != null) {
      objectOnPath(key, currentVal).set(objKey, val);
    } else { // aryIdx != null
      // Kept as two calls: JakartaJsonCore returns a new copy from every asArray(), so one shared
      // copy would change what it unflattens to, not only which exception it throws
      assureJsonArraySize(arrayOnPath(key, currentVal), aryIdx, budget);
      arrayOnPath(key, currentVal).set(aryIdx, val);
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
