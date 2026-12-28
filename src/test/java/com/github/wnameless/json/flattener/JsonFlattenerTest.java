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

import static com.google.common.collect.Lists.newArrayList;
import static com.google.common.collect.Maps.newHashMap;
import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import com.github.wnameless.json.base.GsonJsonCore;
import com.github.wnameless.json.base.Jackson3JsonCore;
import com.github.wnameless.json.base.Jackson3JsonValue;
import com.github.wnameless.json.base.JsonValueBase;
import com.github.wnameless.json.unflattener.JsonUnflattener;
import com.google.common.collect.ImmutableMap;
import com.google.common.io.Resources;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;

public class JsonFlattenerTest {

  ObjectMapper mapper = new ObjectMapper();

  @Test
  public void testConstructorException() {
    assertThrows(RuntimeException.class, () -> {
      new JsonFlattener("abc[123]}");
    });
    assertThrows(NullPointerException.class, () -> {
      new JsonFlattener((JsonValueBase<?>) null);
    });
  }

  @Test
  public void testFlatten() throws IOException {
    URL url = Resources.getResource("test2.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    assertEquals("{\"a.b\":1,\"a.c\":null,\"a.d[0]\":false,\"a.d[1]\":true,\"e\":\"f\",\"g\":2.3}",
        JsonFlattener.flatten(json));

    assertEquals("{\"[0].a\":1,\"[1]\":2,\"[2].c[0]\":3,\"[2].c[1]\":4}",
        JsonFlattener.flatten("[{\"a\":1},2,{\"c\":[3,4]}]"));
  }

  @Test
  public void testFlattenWithExactFloat() {
    assertEquals("{\"[0].a\":1,\"[1]\":2.0,\"[2].c[0]\":3,\"[2].c[1]\":4}",
        JsonFlattener.flatten("[{\"a\":1},2.00,{\"c\":[3,4]}]"));

    ObjectMapper mapper = JsonMapper.builder().nodeFactory(new JsonNodeFactory())
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    JsonFlattener jsonFlattener =
        new JsonFlattener(new Jackson3JsonCore(mapper), "[{\"a\":1},2.00,{\"c\":[3,4]}]");
    assertEquals("{\"[0].a\":1,\"[1]\":2.00,\"[2].c[0]\":3,\"[2].c[1]\":4}",
        jsonFlattener.flatten());
  }

  @Test
  public void testFlattenAsMap() throws IOException {
    URL url = Resources.getResource("test2.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    assertEquals("{\"a.b\":1,\"a.c\":null,\"a.d[0]\":false,\"a.d[1]\":true,\"e\":\"f\",\"g\":2.3}",
        JsonFlattener.flattenAsMap(json).toString());
  }

  @Test
  public void testFlattenAsMapWithExactFloat() throws IOException {
    URL url = Resources.getResource("test2.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    ObjectMapper mapper = JsonMapper.builder().nodeFactory(new JsonNodeFactory())
        .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    JsonFlattener jsonFlattener = new JsonFlattener(new Jackson3JsonCore(mapper), json);
    assertEquals("{\"a.b\":1,\"a.c\":null,\"a.d[0]\":false,\"a.d[1]\":true,\"e\":\"f\",\"g\":2.30}",
        jsonFlattener.flattenAsMap().toString());
  }

  @Test
  public void testFlattenWithJsonValueBase() throws IOException {
    URL url = Resources.getResource("test2.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    JsonNode jsonVal = new ObjectMapper().readTree(json);
    assertEquals("{\"a.b\":1,\"a.c\":null,\"a.d[0]\":false,\"a.d[1]\":true,\"e\":\"f\",\"g\":2.3}",
        JsonFlattener.flatten(new Jackson3JsonValue(jsonVal)));

    assertEquals("{\"[0].a\":1,\"[1]\":2,\"[2].c[0]\":3,\"[2].c[1]\":4}",
        JsonFlattener.flatten("[{\"a\":1},2,{\"c\":[3,4]}]"));
  }

  @Test
  public void testFlattenAsMapWithJsonValueBase() throws IOException {
    URL url = Resources.getResource("test2.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    JsonNode jsonVal = new ObjectMapper().readTree(json);
    assertEquals("{\"a.b\":1,\"a.c\":null,\"a.d[0]\":false,\"a.d[1]\":true,\"e\":\"f\",\"g\":2.3}",
        JsonFlattener.flattenAsMap(new Jackson3JsonValue(jsonVal)).toString());

    assertEquals("{\"[0].a\":1,\"[1]\":2,\"[2].c[0]\":3,\"[2].c[1]\":4}",
        JsonFlattener.flattenAsMap("[{\"a\":1},2,{\"c\":[3,4]}]").toString());
  }

  @Test
  public void testFlattenWithKeyContainsDotAndSquareBracket() throws IOException {
    assertEquals("{\"[0][\\\"a.a.[\\\"]\":1,\"[1]\":2,\"[2].c[0]\":3,\"[2].c[1]\":4}",
        JsonFlattener.flatten("[{\"a.a.[\":1},2,{\"c\":[3,4]}]"));
  }

  @Test
  public void testHashCode() throws IOException {
    URL url1 = Resources.getResource("test.json");
    String json1 = Resources.toString(url1, StandardCharsets.UTF_8);
    URL url2 = Resources.getResource("test2.json");
    String json2 = Resources.toString(url2, StandardCharsets.UTF_8);

    JsonFlattener flattener = new JsonFlattener(json1);
    assertEquals(flattener.hashCode(), flattener.hashCode());
    assertEquals(flattener.hashCode(), new JsonFlattener(json1).hashCode());
    assertNotEquals(flattener.hashCode(), new JsonFlattener(json2).hashCode());
  }

  @SuppressWarnings("unlikely-arg-type")
  @Test
  public void testEquals() throws IOException {
    URL url1 = Resources.getResource("test.json");
    String json1 = Resources.toString(url1, StandardCharsets.UTF_8);
    URL url2 = Resources.getResource("test2.json");
    String json2 = Resources.toString(url2, StandardCharsets.UTF_8);

    JsonFlattener flattener = new JsonFlattener(json1);
    assertTrue(flattener.equals(flattener));
    assertTrue(flattener.equals(new JsonFlattener(json1)));
    assertFalse(flattener.equals(new JsonFlattener(json2)));
    assertFalse(flattener.equals(123L));
  }

  @Test
  public void testToString() throws IOException {
    URL url = Resources.getResource("test2.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    assertEquals(
        "JsonFlattener{source={\"a\":{\"b\":1,\"c\":null,\"d\":[false,true]},\"e\":\"f\",\"g\":2.3}}",
        new JsonFlattener(json).toString());
  }

  @Test
  public void testWithNoPrecisionDouble() throws IOException {
    String json = "{\"39473331\":{\"mega\":6.0,\"goals\":1.0}}";
    assertEquals("{\"39473331.mega\":6.0,\"39473331.goals\":1.0}",
        new JsonFlattener(json).flatten());
  }

  @Test
  public void testWithEmptyJsonObject() throws IOException {
    String json = "{}";
    assertEquals("{}", new JsonFlattener(json).flatten());
    assertEquals(json, JsonUnflattener.unflatten(new JsonFlattener(json).flatten()));
    assertEquals(newHashMap(), new JsonFlattener(json).flattenAsMap());
  }

  @Test
  public void testWithEmptyJsonArray() throws IOException {
    String json = "[]";
    assertEquals("[]", new JsonFlattener(json).flatten());
    assertEquals(ImmutableMap.of("root", newArrayList()), new JsonFlattener(json).flattenAsMap());
    assertEquals(json, JsonUnflattener.unflatten(new JsonFlattener(json).flatten()));
    assertEquals("[]", new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten());
    assertEquals(ImmutableMap.of("root", newArrayList()),
        new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flattenAsMap());
    assertEquals(json, JsonUnflattener
        .unflatten(new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten()));
  }

  @Test
  public void testWithEmptyArray() {
    String json = "{\"no\":\"1\",\"name\":\"riya\",\"marks\":[]}";
    assertEquals("{\"no\":\"1\",\"name\":\"riya\",\"marks\":[]}",
        new JsonFlattener(json).flatten());
    assertEquals(json, JsonUnflattener.unflatten(new JsonFlattener(json).flatten()));
  }

  @Test
  public void testWithEmptyObject() {
    String json = "{\"no\":\"1\",\"name\":\"riya\",\"marks\":[{}]}";
    assertEquals("{\"no\":\"1\",\"name\":\"riya\",\"marks[0]\":{}}",
        new JsonFlattener(json).flatten());
    assertEquals(json, JsonUnflattener.unflatten(new JsonFlattener(json).flatten()));
  }

  @Test
  public void testWithArray() {
    String json = "[{\"abc\":123},456,[null]]";
    assertEquals("{\"[0].abc\":123,\"[1]\":456,\"[2][0]\":null}",
        new JsonFlattener(json).flatten());
    assertEquals(json, JsonUnflattener.unflatten(new JsonFlattener(json).flatten()));
  }

  @Test
  public void testWithSpecialCharacters() {
    String json = "[{\"abc\\t\":\" \\\" \\r \\t \1234 \"}]";
    assertEquals("{\"[0].abc\\t\":\" \\\" \\r \\t \1234 \"}", new JsonFlattener(json).flatten());
    json = "{\" \":[123,\"abc\"]}";
    assertEquals("{\" [0]\":123,\" [1]\":\"abc\"}", new JsonFlattener(json).flatten());
  }

  @Test
  public void testWithUnicodeCharacters() {
    String json = "[{\"姓名\":123}]";
    assertEquals("{\"[0].姓名\":123}", new JsonFlattener(json).flatten());
  }

  @Test
  public void testWithFlattenMode() throws IOException {
    URL url = Resources.getResource("test4.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);
    assertEquals(
        "{\"a.b\":1,\"a.c\":null,\"a.d\":[false,{\"i.j\":[false,true,\"xy\"]}],\"e\":\"f\",\"g\":2.3,\"z\":[]}",
        new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten());
  }

  @Test
  public void testWithStringEscapePolicyALL() {
    String json = "{\"abc\":{\"def\":\"太極/兩儀\"}}";
    assertEquals("{\"abc.def\":\"\\u592A\\u6975\\/\\u5169\\u5100\"}",
        new JsonFlattener(json).withStringEscapePolicy(StringEscapePolicy.ALL).flatten());
  }

  @Test
  public void testWithStringEscapePolicyALL_BUT_SLASH() {
    String json = "{\"abc\":{\"def\":\"太極/兩儀\"}}";
    assertEquals("{\"abc.def\":\"\\u592A\\u6975/\\u5169\\u5100\"}",
        new JsonFlattener(json).withStringEscapePolicy(StringEscapePolicy.ALL_BUT_SLASH).flatten());
  }

  @Test
  public void testWithStringEscapePolicyALL_BUT_UNICODE() {
    String json = "{\"abc\":{\"def\":\"太極/兩儀\"}}";
    assertEquals("{\"abc.def\":\"太極\\/兩儀\"}", new JsonFlattener(json)
        .withStringEscapePolicy(StringEscapePolicy.ALL_BUT_UNICODE).flatten());
  }

  @Test
  public void testWithStringEscapePolicyALL_BUT_SLASH_AND_UNICODE() {
    String json = "{\"abc\":{\"def\":\"太極/兩儀\"}}";
    assertEquals("{\"abc.def\":\"太極/兩儀\"}", new JsonFlattener(json)
        .withStringEscapePolicy(StringEscapePolicy.ALL_BUT_SLASH_AND_UNICODE).flatten());
  }

  @Test
  public void testControlCharactersAreEscapedByEveryPolicy() {
    // U+0000 to U+001F are never allowed unescaped in a JSON string, but only \b \t \n \f \r
    // used to be escaped by the policies that do not escape Unicode
    StringBuilder json = new StringBuilder("{");
    Map<String, Object> expected = new java.util.LinkedHashMap<>();
    for (int c = 0; c < 0x20; c++) {
      if (c > 0) json.append(',');
      json.append(String.format("\"k\\u%04x\":\"v\\u%04x\"", c, c));
      expected.put("k" + (char) c, "v" + (char) c);
    }
    json.append('}');

    for (StringEscapePolicy policy : StringEscapePolicy.values()) {
      String flattened =
          new JsonFlattener(json.toString()).withStringEscapePolicy(policy).flatten();
      for (int i = 0; i < flattened.length(); i++) {
        assertTrue(flattened.charAt(i) >= 0x20,
            policy + " left U+" + Integer.toHexString(flattened.charAt(i)) + " unescaped");
      }
      assertEquals(expected, JsonUnflattener.unflattenAsMap(flattened), policy.toString());
    }
  }

  @Test
  public void testControlCharactersEscapeForm() {
    // Short forms are kept for the common control characters, \\uXXXX is used for the rest
    String json = "{\"a\\u0000b\":\"\\u000b\\u001f\\n\"}";
    assertEquals("{\"a\\u0000b\":\"\\u000B\\u001F\\n\"}", JsonFlattener.flatten(json));
  }

  @Test
  public void testWithSeparator() {
    String json = "{\"abc\":{\"def\":123}}";
    assertEquals("{\"abc*def\":123}", new JsonFlattener(json).withSeparator('*').flatten());
  }

  @Test
  public void testWithSeparatorException() {
    String json = "{\"abc\":{\"def\":123}}";
    try {
      new JsonFlattener(json).withSeparator('"');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator contains illegal character(\")", e.getMessage());
    }
    try {
      new JsonFlattener(json).withSeparator(' ');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator contains illegal character( )", e.getMessage());
    }
    try {
      new JsonFlattener(json).withSeparator('[');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator([) is already used in brackets", e.getMessage());
    }
    try {
      new JsonFlattener(json).withSeparator(']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator(]) is already used in brackets", e.getMessage());
    }
    try {
      new JsonFlattener(json).withSeparator('\uD83D');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator cannot be a lone surrogate(\\uD83D)", e.getMessage());
    }
    try {
      new JsonFlattener(json).withSeparator('\uDE00');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator cannot be a lone surrogate(\\uDE00)", e.getMessage());
    }
  }

  @Test
  public void testWithLeftAndRightBracket() {
    String json = "{\"abc\":{\"A.\":[123,\"def\"]}}";
    assertEquals("{\"abc{\\\"A.\\\"}{0}\":123,\"abc{\\\"A.\\\"}{1}\":\"def\"}",
        new JsonFlattener(json).withLeftAndRightBrackets('{', '}').flatten());
  }

  @Test
  public void testWithLeftAndRightBracketsException() {
    String json = "{\"abc\":{\"def\":123}}";
    try {
      new JsonFlattener(json).withLeftAndRightBrackets('#', '#');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Both brackets cannot be the same", e.getMessage());
    }
    try {
      new JsonFlattener(json).withLeftAndRightBrackets('"', ']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Left bracket contains illegal character(\")", e.getMessage());
    }
    try {
      new JsonFlattener(json).withLeftAndRightBrackets(' ', ']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Left bracket contains illegal character( )", e.getMessage());
    }
    try {
      new JsonFlattener(json).withLeftAndRightBrackets('.', ']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Left bracket contains illegal character(.)", e.getMessage());
    }
    try {
      new JsonFlattener(json).withLeftAndRightBrackets('[', '"');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Right bracket contains illegal character(\")", e.getMessage());
    }
    try {
      new JsonFlattener(json).withLeftAndRightBrackets('[', ' ');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Right bracket contains illegal character( )", e.getMessage());
    }
    try {
      new JsonFlattener(json).withLeftAndRightBrackets('[', '.');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Right bracket contains illegal character(.)", e.getMessage());
    }
    try {
      new JsonFlattener(json).withLeftAndRightBrackets('\uD83D', ']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Left bracket cannot be a lone surrogate(\\uD83D)", e.getMessage());
    }
    try {
      new JsonFlattener(json).withLeftAndRightBrackets('[', '\uDE00');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Right bracket cannot be a lone surrogate(\\uDE00)", e.getMessage());
    }
  }

  @SuppressWarnings("unchecked")
  @Test
  public void testRootInMap() {
    assertEquals("null", JsonFlattener.flatten("null"));
    assertEquals(null, JsonFlattener.flattenAsMap("null").get("root"));
    assertEquals("123", JsonFlattener.flatten("123"));
    assertEquals(123, JsonFlattener.flattenAsMap("123").get("root"));
    assertEquals("\"abc\"", JsonFlattener.flatten("\"abc\""));
    assertEquals("abc", JsonFlattener.flattenAsMap("\"abc\"").get("root"));
    assertEquals("true", JsonFlattener.flatten("true"));
    assertEquals(true, JsonFlattener.flattenAsMap("true").get("root"));
    assertEquals("[]", JsonFlattener.flatten("[]"));
    assertEquals(Collections.emptyList(), JsonFlattener.flattenAsMap("[]").get("root"));
    assertEquals("[[{\"abc.def\":123}]]", new JsonFlattener("[[{\"abc\":{\"def\":123}}]]")
        .withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten());
    List<List<Map<String, Object>>> root =
        (List<List<Map<String, Object>>>) new JsonFlattener("[[{\"abc\":{\"def\":123}}]]")
            .withFlattenMode(FlattenMode.KEEP_ARRAYS).flattenAsMap().get("root");
    assertEquals(ImmutableMap.of("abc.def", 123), root.get(0).get(0));
  }

  @Test
  public void testPrintMode() throws IOException {
    URL url = Resources.getResource("test.json");
    String src = Resources.toString(url, StandardCharsets.UTF_8);

    String json = new JsonFlattener(src).withPrintMode(PrintMode.MINIMAL).flatten();
    assertEquals(mapper.readTree(json).toString(), json);

    json = new JsonFlattener(src).withPrintMode(PrintMode.PRETTY).flatten();
    assertEquals(mapper.readTree(json).toPrettyString(), json);

    src = "[[123]]";
    json = new JsonFlattener(src).withFlattenMode(FlattenMode.KEEP_ARRAYS)
        .withPrintMode(PrintMode.MINIMAL).flatten();
    assertEquals(mapper.readTree(json).toString(), json);

    json = new JsonFlattener(src).withFlattenMode(FlattenMode.KEEP_ARRAYS)
        .withPrintMode(PrintMode.PRETTY).flatten();
    assertEquals(mapper.readTree(json).toPrettyString(), json);
  }

  @Test
  public void testPrintModeWithEscapedDoubleQoutesAndBackslash() throws IOException {
    URL url = Resources.getResource("test_print_mode_unflatten_minimal.json");
    String input = Resources.toString(url, StandardCharsets.UTF_8);
    JsonFlattener jf = new JsonFlattener(input);
    jf.withPrintMode(PrintMode.MINIMAL);
    String flattendJsonWithDotKey = jf.flatten();

    url = Resources.getResource("test_print_mode_flatten_minimal.json");
    String output = Resources.toString(url, StandardCharsets.UTF_8);
    assertEquals(output, flattendJsonWithDotKey);

    jf.withPrintMode(PrintMode.PRETTY);
    flattendJsonWithDotKey = jf.flatten();

    url = Resources.getResource("test_print_mode_flatten_pretty.json");
    output = Resources.toString(url, StandardCharsets.UTF_8);
    assertEquals(output, flattendJsonWithDotKey);

    JsonUnflattener ju = new JsonUnflattener(flattendJsonWithDotKey);
    ju.withPrintMode(PrintMode.MINIMAL);
    String nestedJsonWithDotKey = ju.unflatten();

    assertEquals(input, nestedJsonWithDotKey);

    ju.withPrintMode(PrintMode.PRETTY);
    nestedJsonWithDotKey = ju.unflatten();

    url = Resources.getResource("test_print_mode_unflatten_pretty.json");
    output = Resources.toString(url, StandardCharsets.UTF_8);
    assertEquals(output, nestedJsonWithDotKey);
  }

  @Test
  public void testNoCache() {
    JsonFlattener jf = new JsonFlattener("{\"abc\":{\"def\":123}}");
    assertSame(jf.flattenAsMap(), jf.flattenAsMap());
    assertNotSame(jf.flatten(), jf.flatten());
    assertEquals("{\"abc*def\":123}", jf.withSeparator('*').flatten());
    assertEquals(jf.flatten(), jf.withPrintMode(PrintMode.MINIMAL).flatten());
  }

  @Test
  public void testNullPointerException() {
    try {
      new JsonFlattener("{\"abc\":{\"def\":123}}").withFlattenMode(null);
      fail();
    } catch (NullPointerException e) {}
    try {
      new JsonFlattener("{\"abc\":{\"def\":123}}").withStringEscapePolicy(null);
      fail();
    } catch (NullPointerException e) {}
    try {
      new JsonFlattener("{\"abc\":{\"def\":123}}").withPrintMode(null);
      fail();
    } catch (NullPointerException e) {}
  }

  @Test
  public void testFlattenWithNestedEmptyJsonObjectAndKeepArraysMode() throws IOException {
    URL url = Resources.getResource("test5.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    assertEquals(
        "{\"a.b\":1,\"a.c\":null,\"a.d\":[false,{\"i.j\":[false,true]}],\"e\":\"f\",\"g\":2.3,\"z\":{}}",
        new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten());
  }

  @Test
  public void testWithSeparatorAndNestedObject() throws IOException {
    URL url = Resources.getResource("test5.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);
    assertEquals(
        "{\"a_b\":1,\"a_c\":null,\"a_d\":[false,{\"i_j\":[false,true]}],\"e\":\"f\",\"g\":2.3,\"z\":{}}",
        new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).withSeparator('_')
            .flatten());
  }

  @Test
  public void testWithRootKeyInSourceObject() {
    String json = "{\"" + JsonFlattener.ROOT + "\":null, \"ss\":[123]}";
    assertEquals("{\"" + JsonFlattener.ROOT + "\":null,\"ss[0]\":123}",
        JsonFlattener.flatten(json));
  }

  @Test
  public void testInitByReader() throws IOException {
    URL url = Resources.getResource("test.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    JsonFlattener jf = new JsonFlattener(new InputStreamReader(url.openStream()));
    assertEquals(jf, new JsonFlattener(json));
  }

  @Test
  public void testFlattenModeMongodb() throws IOException {
    URL url = Resources.getResource("test_mongo.json");
    String src = Resources.toString(url, StandardCharsets.UTF_8);

    URL urlMongo = Resources.getResource("test_mongo_flattened.json");
    String expectedJson = Resources.toString(urlMongo, StandardCharsets.UTF_8);

    String flattened = new JsonFlattener(src).withFlattenMode(FlattenMode.MONGODB)
        .withPrintMode(PrintMode.PRETTY).flatten();

    assertEquals(expectedJson, flattened);
  }

  @Test
  public void testFlattenModeMongodbException() {
    String json = "{\"abc\":{\"de.f\":123}}";
    JsonFlattener jf = new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB);
    try {
      jf.flatten();
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Key cannot contain separator(.) in FlattenMode.MONGODB", e.getMessage());
    }
  }

  @Test
  public void testWithKeyTransformer() {
    String json = "{\"abc\":{\"de.f\":123}}";
    JsonFlattener jf = new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB)
        .withKeyTransformer(new KeyTransformer() {

          @Override
          public String transform(String key) {
            return key.replace('.', '_');
          }

        });
    assertEquals("{\"abc.de_f\":123}", jf.flatten());
  }

  @Test
  public void testWithFlattenModeKeepBottomArrays() throws IOException {
    URL url = Resources.getResource("test_keep_primitive_arrays.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    URL urlKBA = Resources.getResource("test_keep_primitive_arrays_flattened.json");
    String expectedJson = Resources.toString(urlKBA, StandardCharsets.UTF_8);

    JsonFlattener jf = new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_PRIMITIVE_ARRAYS)
        .withPrintMode(PrintMode.PRETTY);
    String flattened = jf.flatten();

    assertEquals(expectedJson, flattened);
  }

  @Test
  public void testWithJsonCore() throws IOException {
    URL url = Resources.getResource("test_long_decimal.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    ObjectMapper mapper =
        JsonMapper.builder().enable(DeserializationFeature.USE_BIG_INTEGER_FOR_INTS)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();

    JsonFlattener jf = new JsonFlattener(new Jackson3JsonCore(mapper), json);
    jf.withPrintMode(PrintMode.PRETTY);

    assertEquals(mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(json)),
        jf.flatten());

    jf = new JsonFlattener(new Jackson3JsonCore(mapper), new StringReader(json));
    jf.withPrintMode(PrintMode.PRETTY);
    assertEquals(mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(json)),
        jf.flatten());

    jf = new JsonFlattener(new Jackson3JsonCore(mapper), new Jackson3JsonCore(mapper).parse(json));
    jf.withPrintMode(PrintMode.PRETTY);
    assertEquals(mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(json)),
        jf.flatten());
  }

  @Test
  public void testWithIgnoreReservedCharacters() {
    String json = "{\"matrix\":{\"agent.smith\":\"1999\"}}";

    assertEquals("{\"matrix[\\\"agent.smith\\\"]\":\"1999\"}", JsonFlattener.flatten(json));
    assertEquals("{\"matrix.agent.smith\":\"1999\"}",
        new JsonFlattener(json).ignoreReservedCharacters().flatten());

    assertThrows(IllegalArgumentException.class, () -> {
      new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB).flatten();
    });
    assertEquals("{\"matrix.agent.smith\":\"1999\"}", new JsonFlattener(json)
        .withFlattenMode(FlattenMode.MONGODB).ignoreReservedCharacters().flatten());

    String jsonArray = "[{\"matrix\":\"reloaded\",\"agent\":{\"smith_no\":\"1\"}},"
        + "{\"matrix\":\"reloaded\",\"agent\":{\"smith_no\":\"2\"}}]";

    assertEquals(
        "{\"_0_matrix\":\"reloaded\",\"_0_agent_smith_no\":\"1\",\"_1_matrix\":\"reloaded\",\"_1_agent_smith_no\":\"2\"}",
        new JsonFlattener(jsonArray).withFlattenMode(FlattenMode.MONGODB).withSeparator('_')
            .ignoreReservedCharacters().flatten());
    assertEquals(
        "[{\"matrix\":\"reloaded\",\"agent_smith_no\":\"1\"},{\"matrix\":\"reloaded\",\"agent_smith_no\":\"2\"}]",
        new JsonFlattener(jsonArray).withFlattenMode(FlattenMode.KEEP_ARRAYS).withSeparator('_')
            .ignoreReservedCharacters().flatten());
  }

  @Test
  public void testWithEmptyStringKey() {
    String json = "{\"item_list\": [{\"\": 67,\"val\": 6}]}";
    assertEquals("{\"item_list[0][\\\"\\\"]\":67,\"item_list[0].val\":6}",
        JsonFlattener.flatten(json));
  }

  @Test
  public void testWithEmptyStringKeyAndMONGDB() {
    String json = "{\"item_list\": [{\"\": 67,\"val\": 6}]}";
    assertEquals("{\"item_list.0.\":67,\"item_list.0.val\":6}",
        new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB).flatten());
  }

  @Test
  public void testWithEmptyStringKeyAndMONGDBAndSeparator() {
    String json = "{\"item_list\": [{\"\": 67,\"val\": 6}]}";
    assertEquals("{\"item_list-0-\":67,\"item_list-0-val\":6}",
        new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB).withSeparator('-').flatten());
  }

  @Test
  public void testWithEmptyStringKeyAtBeginningAndEnd() {
    String json = "{\"\": [{\"\": 67,\"val\": 6}]}";
    assertEquals("{\"-0-\":67,\"-0-val\":6}",
        new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB).withSeparator('-').flatten());
  }

  @Test
  public void testWithEmptyStringKeyAtBeginningFollowedByObjectAndMONGODB() {
    // A leading empty key used to vanish because the separator was only added when the key
    // buffer was non-empty, and MONGODB mode does not wrap empty keys
    String json = "{\"\":{\"a\":1}}";
    String flattened = new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB).flatten();
    assertEquals("{\".a\":1}", flattened);
    assertEquals(json,
        new JsonUnflattener(flattened).withFlattenMode(FlattenMode.MONGODB).unflatten());

    json = "{\"\":{\"\":{\"a\":1}}}";
    flattened = new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB).flatten();
    assertEquals("{\"..a\":1}", flattened);
    assertEquals(json,
        new JsonUnflattener(flattened).withFlattenMode(FlattenMode.MONGODB).unflatten());

    json = "{\"\":{\"a\":[1]}}";
    flattened = new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB).withSeparator('-')
        .flatten();
    assertEquals("{\"-a-0\":1}", flattened);
    assertEquals(json, new JsonUnflattener(flattened).withFlattenMode(FlattenMode.MONGODB)
        .withSeparator('-').unflatten());
  }

  @Test
  public void testTotalKeyLengthLimit() {
    // Every leaf repeats the whole key path, so a long key over many fields used to flatten into
    // hundreds of millions of characters and run out of memory(OSS-Fuzz issue 560614361)
    StringBuilder sb = new StringBuilder("{\"" + "k".repeat(5000) + "\":{\"s\":\"v\",\"t\":true,"
        + "\"f\":false,\"n\":null,\"e\":[],\"o\":{},\"a\":[1,\"x\"],\"b\":{\"c\":2}");
    for (int i = 0; i < 2100; i++) {
      sb.append(",\"").append(i).append("\":0");
    }
    String json = sb.append("}}").toString();

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattener(new GsonJsonCore(), json).flatten());
    assertEquals("Total length of flattened keys exceeds the maximum allowed(10000000)",
        e.getMessage());
    assertThrows(IllegalArgumentException.class, () -> new JsonFlattener(json).flattenAsMap());
    // A parsed value has no text, so the shortest JSON which gives it is measured instead
    assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattener(new GsonJsonCore().parse(json)).flattenAsMap());
    assertEquals(2109,
        new JsonFlattener(json).withMaxTotalKeyLength(Long.MAX_VALUE).flattenAsMap().size());
  }

  @Test
  public void testTotalKeyLengthLimitMeasuresInputText() throws IOException {
    // The limit was taken from the parsed value written back as JSON, which can be far longer than
    // the input: Gson reads every comma of [,,,] as a null, and 1e300 becomes a 301-digit integer.
    // Such input slipped past the limit and ran out of memory(OSS-Fuzz issue 596464741)
    String nulls = "{\"" + "k".repeat(400) + "\":[" + ",".repeat(30_000) + "]}";
    String numbers =
        "{\"" + "k".repeat(3000) + "\":[" + String.join(",", Collections.nCopies(4000, "1e300")) + "]}";

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattener(new GsonJsonCore(), nulls).flattenAsMap());
    assertEquals("Total length of flattened keys exceeds the maximum allowed(10000000)",
        e.getMessage());
    assertThrows(IllegalArgumentException.class, () -> new JsonFlattener(numbers).flattenAsMap());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattener(new GsonJsonCore(), numbers).flattenAsMap());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattener(new StringReader(numbers)).flattenAsMap());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattener(new GsonJsonCore().parse(nulls)).flattenAsMap());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattener(new GsonJsonCore(), new StringReader(nulls)).flattenAsMap());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattener(new Jackson3JsonCore().parse(numbers)).flattenAsMap());
    // A parsed value given with a JsonCore is measured as a parsed value too, not as its JSON
    // written back, which spells out every null
    assertThrows(IllegalArgumentException.class, () -> new JsonFlattener(new GsonJsonCore(),
        new GsonJsonCore().parse(nulls)).flattenAsMap());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattenerFactory(jf -> {}, new GsonJsonCore())
            .build(new GsonJsonCore().parse(nulls)).flattenAsMap());

    assertEquals(4000,
        new JsonFlattener(numbers).withMaxTotalKeyLength(Long.MAX_VALUE).flattenAsMap().size());
  }

  @Test
  public void testTotalKeyLengthLimitScalesWithInput() {
    // Past 10 million characters, the keys may total 100 times the input
    int fields = 13000;
    StringBuilder sb = new StringBuilder();
    long digits = 0;
    for (int i = 0; i < fields; i++) {
      sb.append(",\"").append(i).append("\":0");
      digits += String.valueOf(i).length();
    }
    String body = "\":{" + sb.substring(1) + "}}";
    long inputWithoutKey = "{\"".length() + body.length();

    int keyLength = 1;
    while ((long) fields * (keyLength + 1) + digits <= 100 * (inputWithoutKey + keyLength)) {
      keyLength++;
    }
    assertTrue((long) fields * keyLength + digits > 10_000_000);
    String within = "{\"" + "k".repeat(keyLength - 1) + body;
    String beyond = "{\"" + "k".repeat(keyLength) + body;

    assertEquals(fields, new JsonFlattener(within).flattenAsMap().size());
    assertEquals(fields, new JsonFlattener(new GsonJsonCore(), within).flattenAsMap().size());
    assertThrows(IllegalArgumentException.class, () -> new JsonFlattener(beyond).flattenAsMap());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattener(new GsonJsonCore(), beyond).flattenAsMap());
  }

  @Test
  public void testWithMaxTotalKeyLength() {
    String json = "{\"abc\":{\"def\":1}}";
    assertEquals("{\"abc.def\":1}", new JsonFlattener(json).withMaxTotalKeyLength(7).flatten());
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattener(json).withMaxTotalKeyLength(6).flatten());
    assertEquals("Total length of flattened keys exceeds the maximum allowed(6)", e.getMessage());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonFlattener(json).withMaxTotalKeyLength(-1));

    JsonFlattener jf = new JsonFlattener(json);
    assertEquals(1, jf.flattenAsMap().size());
    jf.withMaxTotalKeyLength(6);
    assertThrows(IllegalArgumentException.class, jf::flattenAsMap);

    // Objects inside a kept array count towards the same limit: "a", "bbbb" and "cccc"
    String kept = "{\"a\":[{\"bbbb\":1},{\"cccc\":1}]}";
    assertEquals(kept, new JsonFlattener(kept).withFlattenMode(FlattenMode.KEEP_ARRAYS)
        .withMaxTotalKeyLength(9).flatten());
    assertThrows(IllegalArgumentException.class, () -> new JsonFlattener(kept)
        .withFlattenMode(FlattenMode.KEEP_ARRAYS).withMaxTotalKeyLength(8).flatten());
  }

  @Test
  public void testStringEscapePolicyAppliesInsideKeptArrays() {
    // Values below the top level used to be escaped by the default policy, whatever was configured
    for (FlattenMode mode : new FlattenMode[] {FlattenMode.KEEP_ARRAYS,
        FlattenMode.KEEP_PRIMITIVE_ARRAYS}) {
      assertEquals("{\"abc.def\":[\"\\u592A\\u6975\\/\"]}",
          new JsonFlattener("{\"abc\":{\"def\":[\"太極/\"]}}").withFlattenMode(mode)
              .withStringEscapePolicy(StringEscapePolicy.ALL).flatten());
    }
    assertEquals("{\"a\":[{\"b\":\"\\u592A\\u6975\",\"c\":[\"\\u2028\"]}]}",
        new JsonFlattener("{\"a\":[{\"b\":\"太極\",\"c\":[\"\u2028\"]}]}")
            .withFlattenMode(FlattenMode.KEEP_ARRAYS)
            .withStringEscapePolicy(StringEscapePolicy.ALL).flatten());
    assertEquals("[[\"\\u592A\\u6975\"]]", new JsonFlattener("[[\"太極\"]]")
        .withFlattenMode(FlattenMode.KEEP_ARRAYS).withStringEscapePolicy(StringEscapePolicy.ALL)
        .flatten());

    // A custom policy reaches every level as well, ex: one escaping '<' to embed JSON in HTML
    CharSequenceTranslatorFactory noLessThan = () -> new org.apache.commons.text.translate.AggregateTranslator(
        StringEscapePolicy.DEFAULT.getCharSequenceTranslator(),
        new org.apache.commons.text.translate.LookupTranslator(
            Collections.singletonMap("<", "\\u003C")));
    assertEquals("{\"a\":[{\"b\":[\"\\u003C/x>\"]}]}",
        new JsonFlattener("{\"a\":[{\"b\":[\"</x>\"]}]}").withFlattenMode(FlattenMode.KEEP_ARRAYS)
            .withStringEscapePolicy(noLessThan).flatten());
  }

  @Test
  public void testJsonifyWritersApplyTheirTranslatorToNestedValues() {
    JsonifyLinkedHashMap<String, Object> map = new JsonifyLinkedHashMap<>();
    map.put("太", newArrayList("極", ImmutableMap.of("兩", newArrayList("儀")), newArrayList()));
    map.put("e", Collections.emptyMap());
    assertEquals("{\"太\":[\"極\",{\"兩\":[\"儀\"]},[]],\"e\":{}}", map.toString());
    map.setTranslator(StringEscapePolicy.ALL.getCharSequenceTranslator());
    assertEquals("{\"\\u592A\":[\"\\u6975\",{\"\\u5169\":[\"\\u5100\"]},[]],\"e\":{}}",
        map.toString());

    JsonifyArrayList<Object> list = new JsonifyArrayList<>();
    list.add(newArrayList("極"));
    list.add(ImmutableMap.of("兩", "儀"));
    list.setTranslator(StringEscapePolicy.ALL.getCharSequenceTranslator());
    assertEquals("[[\"\\u6975\"],{\"\\u5169\":\"\\u5100\"}]", list.toString());

    // The copy constructors are public API, though nested values no longer go through them
    assertEquals("[\"a\",1,null]", new JsonifyArrayList<>(newArrayList("a", 1, null)).toString());
  }

  @Test
  public void testNonFiniteNumbersAreWrittenAsStrings() {
    // Jackson parses a number beyond the double range as an infinite double, and JSON has no
    // literal for it, so the flattened JSON used to read {"a":Infinity}
    assertEquals("{\"a\":\"Infinity\"}", new JsonFlattener("{\"a\":1e400}").flatten());
    assertEquals("{\"a\":\"-Infinity\"}", new JsonFlattener("{\"a\":-1e400}").flatten());
    assertEquals("{\"[0]\":\"Infinity\",\"[1]\":1}", new JsonFlattener("[1e400,1]").flatten());
    assertEquals("\"Infinity\"", new JsonFlattener("1e400").flatten());
    assertEquals("{\"a\":[\"Infinity\",\"-Infinity\"]}", new JsonFlattener("{\"a\":[1e400,-1e400]}")
        .withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten());
    assertEquals(Double.POSITIVE_INFINITY, new JsonFlattener("{\"a\":1e400}").flattenAsMap().get("a"));

    JsonifyLinkedHashMap<String, Object> map = new JsonifyLinkedHashMap<>();
    map.put("d", Double.NaN);
    map.put("f", Float.NEGATIVE_INFINITY);
    map.put("g", Float.MAX_VALUE);
    map.put("n", null);
    assertEquals("{\"d\":\"NaN\",\"f\":\"-Infinity\",\"g\":3.4028235E38,\"n\":null}", map.toString());
    JsonifyArrayList<Object> list = new JsonifyArrayList<>();
    list.add(Double.POSITIVE_INFINITY);
    list.add(Float.NaN);
    list.add(1.5);
    assertEquals("[\"Infinity\",\"NaN\",1.5]", list.toString());
  }

  @Test
  public void testFailedFlatteningIsNotCached() {
    // A failure used to leave a partial map behind, which the next call returned as the result
    JsonFlattener jf =
        new JsonFlattener("{\"a\":1,\"b.c\":2}").withFlattenMode(FlattenMode.MONGODB);
    assertThrows(IllegalArgumentException.class, jf::flattenAsMap);
    assertThrows(IllegalArgumentException.class, jf::flattenAsMap);
    assertThrows(IllegalArgumentException.class, jf::flatten);
  }

}
