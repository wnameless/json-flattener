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

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import com.github.wnameless.json.base.GsonJsonCore;
import com.github.wnameless.json.base.Jackson3JsonCore;
import com.github.wnameless.json.base.JsonCore;
import com.github.wnameless.json.flattener.FlattenMode;
import com.github.wnameless.json.flattener.JsonFlattener;
import com.github.wnameless.json.flattener.KeyTransformer;
import com.github.wnameless.json.flattener.PrintMode;
import com.google.common.io.Resources;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.StreamWriteConstraints;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

public class JsonUnflattenerTest {

  ObjectMapper mapper = new ObjectMapper();

  private Map<String, ?> toMap(String json) {
    return mapper.readValue(json, new TypeReference<Map<String, Object>>() {});
  }

  private Map<String, ?> toRootMap(String json) {
    return mapper.readValue("{\"" + JsonUnflattener.ROOT + "\":" + json + "}",
        new TypeReference<Map<String, Object>>() {});
  }

  @Test
  public void testConstructorException() {
    assertThrows(RuntimeException.class, () -> {
      new JsonUnflattener("abc[123]}");
    });
    assertThrows(NullPointerException.class, () -> {
      new JsonUnflattener((JsonCore<?>) null, (String) null);
    });
    assertThrows(NullPointerException.class, () -> {
      new JsonUnflattener((JsonCore<?>) null, (Reader) null);
    });
    assertThrows(NullPointerException.class, () -> {
      new JsonUnflattener((JsonCore<?>) null, (Map<String, ?>) null);
    });
  }

  @Test
  public void testUnflatten() {
    assertEquals(
        "{\"a\":{\"b\":1,\"c\":null,\"d\":[false,true,{\"sss\":777,\"vvv\":888}]},\"e\":\"f\",\"g\":2.3}",
        JsonUnflattener.unflatten(
            "{\"a.b\":1,\"a.c\":null,\"a.d[1]\":true,\"a.d[0]\":false,\"a.d[2].sss\":777,\"a.d[2].vvv\":888,\"e\":\"f\",\"g\":2.3}"));

    assertEquals("[1,[2,3],4,{\"abc\":5}]",
        JsonUnflattener.unflatten("{\"[1][0]\":2,\"[0]\":1,\"[1][1]\":3,\"[2]\":4,\"[3].abc\":5}"));

    assertEquals("{\" \\\"abc\":{\"def \":123}}",
        JsonUnflattener.unflatten(JsonFlattener.flatten("{\" \\\"abc\":{\"def \":123}}")));

    assertEquals("{\" ].$f\":{\"abc\":{\"def\":[123]}}}",
        JsonUnflattener.unflatten("{\"[\\\" ].$f\\\"].abc.def[0]\":123}"));

    assertEquals("[{\"abc\\t\":\" \\\" \\r \\t \1234 \"}]", JsonUnflattener
        .unflatten(JsonFlattener.flatten("[{\"abc\\t\":\" \\\" \\r \\t \1234 \"}]")));

    // Map
    assertEquals(
        "{\"a\":{\"b\":1,\"c\":null,\"d\":[false,true,{\"sss\":777,\"vvv\":888}]},\"e\":\"f\",\"g\":2.3}",
        JsonUnflattener.unflatten(toMap(
            "{\"a.b\":1,\"a.c\":null,\"a.d[1]\":true,\"a.d[0]\":false,\"a.d[2].sss\":777,\"a.d[2].vvv\":888,\"e\":\"f\",\"g\":2.3}")));

    assertEquals("[1,[2,3],4,{\"abc\":5}]", JsonUnflattener
        .unflatten(toMap("{\"[1][0]\":2,\"[0]\":1,\"[1][1]\":3,\"[2]\":4,\"[3].abc\":5}")));

    assertEquals("{\" \\\"abc\":{\"def \":123}}",
        JsonUnflattener.unflatten(toMap(JsonFlattener.flatten("{\" \\\"abc\":{\"def \":123}}"))));

    assertEquals("{\" ].$f\":{\"abc\":{\"def\":[123]}}}",
        JsonUnflattener.unflatten(toMap("{\"[\\\" ].$f\\\"].abc.def[0]\":123}")));

    assertEquals("[{\"abc\\t\":\" \\\" \\r \\t \1234 \"}]", JsonUnflattener
        .unflatten(toMap(JsonFlattener.flatten("[{\"abc\\t\":\" \\\" \\r \\t \1234 \"}]"))));
  }

  @Test
  public void testUnflattenAsMap() {
    assertEquals(toMap(
        "{\"a\":{\"b\":1,\"c\":null,\"d\":[false,true,{\"sss\":777,\"vvv\":888}]},\"e\":\"f\",\"g\":2.3}"),
        JsonUnflattener.unflattenAsMap(
            "{\"a.b\":1,\"a.c\":null,\"a.d[1]\":true,\"a.d[0]\":false,\"a.d[2].sss\":777,\"a.d[2].vvv\":888,\"e\":\"f\",\"g\":2.3}"));

    assertEquals(toRootMap("[1,[2,3],4,{\"abc\":5}]"), JsonUnflattener
        .unflattenAsMap("{\"[1][0]\":2,\"[0]\":1,\"[1][1]\":3,\"[2]\":4,\"[3].abc\":5}"));

    assertEquals(toMap("{\" \\\"abc\":{\"def \":123}}"),
        JsonUnflattener.unflattenAsMap(JsonFlattener.flatten("{\" \\\"abc\":{\"def \":123}}")));

    assertEquals(toMap("{\" ].$f\":{\"abc\":{\"def\":[123]}}}"),
        JsonUnflattener.unflattenAsMap("{\"[\\\" ].$f\\\"].abc.def[0]\":123}"));

    assertEquals(toRootMap("[{\"abc\\t\":\" \\\" \\r \\t \1234 \"}]"), JsonUnflattener
        .unflattenAsMap(JsonFlattener.flatten("[{\"abc\\t\":\" \\\" \\r \\t \1234 \"}]")));

    // Map
    assertEquals(toMap(
        "{\"a\":{\"b\":1,\"c\":null,\"d\":[false,true,{\"sss\":777,\"vvv\":888}]},\"e\":\"f\",\"g\":2.3}"),
        JsonUnflattener.unflattenAsMap(toMap(
            "{\"a.b\":1,\"a.c\":null,\"a.d[1]\":true,\"a.d[0]\":false,\"a.d[2].sss\":777,\"a.d[2].vvv\":888,\"e\":\"f\",\"g\":2.3}")));

    assertEquals(toRootMap("[1,[2,3],4,{\"abc\":5}]"), JsonUnflattener
        .unflattenAsMap(toMap("{\"[1][0]\":2,\"[0]\":1,\"[1][1]\":3,\"[2]\":4,\"[3].abc\":5}")));

    assertEquals(toMap("{\" \\\"abc\":{\"def \":123}}"), JsonUnflattener
        .unflattenAsMap(toMap(JsonFlattener.flatten("{\" \\\"abc\":{\"def \":123}}"))));

    assertEquals(toMap("{\" ].$f\":{\"abc\":{\"def\":[123]}}}"),
        JsonUnflattener.unflattenAsMap(toMap("{\"[\\\" ].$f\\\"].abc.def[0]\":123}")));

    assertEquals(toRootMap("[{\"abc\\t\":\" \\\" \\r \\t \1234 \"}]"), JsonUnflattener
        .unflattenAsMap(toMap(JsonFlattener.flatten("[{\"abc\\t\":\" \\\" \\r \\t \1234 \"}]"))));

    // Single value
    assertEquals(toRootMap("123"), JsonUnflattener.unflattenAsMap("123"));
  }

  @Test
  public void testUnflattenWithArrayOfNestedObjectsInValByKeepArraysMode() throws IOException {
    URL url = Resources.getResource("test6.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    String flattendJson =
        new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten();
    assertEquals("{\"a\":[1,2,3],\"b\":[{\"c.d\":[1,2]}]}", flattendJson);
    assertEquals("{\"a\":[1,2,3],\"b\":[{\"c\":{\"d\":[1,2]}}]}",
        JsonUnflattener.unflatten(flattendJson));

    // Map
    Map<String, Object> flattendMap =
        new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flattenAsMap();
    assertEquals("{\"a\":[1,2,3],\"b\":[{\"c.d\":[1,2]}]}", flattendMap.toString());
    assertEquals("{\"a\":[1,2,3],\"b\":[{\"c\":{\"d\":[1,2]}}]}",
        JsonUnflattener.unflatten(flattendMap));
  }

  @Test
  public void testUnflattenWithKeyContainsDotAndSquareBracket() {
    assertEquals("[1,[2,3],4,{\"ab.c.[\":5}]", JsonUnflattener.unflatten(
        "{\"[1][0]\":2,\"[ 0 ]\":1,\"[1][1]\":3,\"[2]\":4,\"[3][ \\\"ab.c.[\\\" ]\":5}"));

    // Map
    assertEquals("[1,[2,3],4,{\"ab.c.[\":5}]", JsonUnflattener.unflatten(
        toMap("{\"[1][0]\":2,\"[ 0 ]\":1,\"[1][1]\":3,\"[2]\":4,\"[3][ \\\"ab.c.[\\\" ]\":5}")));
  }

  @Test
  public void testUnflattenWithReversedIndexesWithinObjects() throws IOException {
    URL url = Resources.getResource("test3.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    assertEquals("{\"List\":[{\"type\":\"A\"},null,{\"type\":\"B\"}]}",
        JsonUnflattener.unflatten(json));

    // Map
    assertEquals("{\"List\":[{\"type\":\"A\"},null,{\"type\":\"B\"}]}",
        JsonUnflattener.unflatten(toMap(json)));
  }

  @Test
  public void testUnflattenWithReversedIndexes() {
    String json = "{\"[1][1]\":\"B\",\"[0][0]\":\"A\"}";

    assertEquals("[[\"A\"],[null,\"B\"]]", JsonUnflattener.unflatten(json));

    // Map
    assertEquals("[[\"A\"],[null,\"B\"]]", JsonUnflattener.unflatten(toMap(json)));
  }

  @Test
  public void testUnflattenWithInitComplexKey() {
    String json = "{\"[\\\"b.b\\\"].aaa\":123}";

    assertEquals("{\"b.b\":{\"aaa\":123}}", JsonUnflattener.unflatten(json));

    // Map
    assertEquals("{\"b.b\":{\"aaa\":123}}", JsonUnflattener.unflatten(toMap(json)));
  }

  @Test
  public void testHashCode() throws IOException {
    String json1 = "[[123]]";
    String json2 = "[[[123]]]";

    JsonUnflattener unflattener = new JsonUnflattener(json1);
    assertEquals(unflattener.hashCode(), unflattener.hashCode());
    assertEquals(unflattener.hashCode(), new JsonUnflattener(json1).hashCode());
    assertNotEquals(unflattener.hashCode(), new JsonUnflattener(json2).hashCode());
  }

  @SuppressWarnings("unlikely-arg-type")
  @Test
  public void testEquals() throws IOException {
    String json1 = "[[123]]";
    String json2 = "[[[123]]]";

    JsonUnflattener unflattener = new JsonUnflattener(json1);
    assertTrue(unflattener.equals(unflattener));
    assertTrue(unflattener.equals(new JsonUnflattener(json1)));
    assertFalse(unflattener.equals(new JsonUnflattener(json2)));
    assertFalse(unflattener.equals(123L));
  }

  @Test
  public void testToString() throws IOException {
    String json = "[[123]]";

    assertEquals("JsonUnflattener{root=[[123]]}", new JsonUnflattener(json).toString());
  }

  @Test
  public void testWithKeepArrays() throws IOException {
    URL url = Resources.getResource("test4.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    assertEquals(json, JsonUnflattener
        .unflatten(new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten()));

    // Map
    assertEquals(json, JsonUnflattener.unflatten(
        toMap(new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten())));
  }

  @Test
  public void testWithSeparater() {
    String json = "{\"abc\":{\"def\":123}}";
    assertEquals(json, new JsonUnflattener(new JsonFlattener(json).withSeparator('*').flatten())
        .withSeparator('*').unflatten());

    // Map
    assertEquals(json,
        new JsonUnflattener(toMap(new JsonFlattener(json).withSeparator('*').flatten()))
            .withSeparator('*').unflatten());
  }

  @Test
  public void testWithSeparaterException() {
    String json = "{\"abc\":{\"def\":123}}";
    try {
      new JsonUnflattener(json).withSeparator('"');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator contains illegal character(\")", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withSeparator(' ');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator contains illegal character( )", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withSeparator('[');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator([) is already used in brackets", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withSeparator(']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator(]) is already used in brackets", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withSeparator('\uD83D');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator cannot be a lone surrogate(\\uD83D)", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withSeparator('\uDE00');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator cannot be a lone surrogate(\\uDE00)", e.getMessage());
    }

    // Map
    try {
      new JsonUnflattener(toMap(json)).withSeparator('"');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator contains illegal character(\")", e.getMessage());
    }
    try {
      new JsonUnflattener(toMap(json)).withSeparator(' ');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator contains illegal character( )", e.getMessage());
    }
    try {
      new JsonUnflattener(toMap(json)).withSeparator('[');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator([) is already used in brackets", e.getMessage());
    }
    try {
      new JsonUnflattener(toMap(json)).withSeparator(']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Separator(]) is already used in brackets", e.getMessage());
    }
  }

  @Test
  public void testWithLeftAndRightBrackets() {
    String json = "{\"abc[\\\"A.\\\"][0]\":123}";
    assertEquals("{\"abc\":{\"A.\":[123]}}",
        new JsonUnflattener(json).withLeftAndRightBrackets('[', ']').unflatten());

    json = "{\"abc{\\\"A.\\\"}{0}\":123}";
    assertEquals("{\"abc\":{\"A.\":[123]}}",
        new JsonUnflattener(json).withLeftAndRightBrackets('{', '}').unflatten());

    // Map
    json = "{\"abc[\\\"A.\\\"][0]\":123}";
    assertEquals("{\"abc\":{\"A.\":[123]}}",
        new JsonUnflattener(toMap(json)).withLeftAndRightBrackets('[', ']').unflatten());

    json = "{\"abc{\\\"A.\\\"}{0}\":123}";
    assertEquals("{\"abc\":{\"A.\":[123]}}",
        new JsonUnflattener(toMap(json)).withLeftAndRightBrackets('{', '}').unflatten());
  }

  @Test
  public void testWithLeftAndRightBracketsException() {
    String json = "{\"abc\":{\"def\":123}}";
    try {
      new JsonUnflattener(json).withLeftAndRightBrackets('#', '#');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Both brackets cannot be the same", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withLeftAndRightBrackets('"', ']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Left bracket contains illegal character(\")", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withLeftAndRightBrackets(' ', ']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Left bracket contains illegal character( )", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withLeftAndRightBrackets('.', ']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Left bracket contains illegal character(.)", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withLeftAndRightBrackets('[', '"');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Right bracket contains illegal character(\")", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withLeftAndRightBrackets('[', ' ');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Right bracket contains illegal character( )", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withLeftAndRightBrackets('[', '.');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Right bracket contains illegal character(.)", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withLeftAndRightBrackets('\uD83D', ']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Left bracket cannot be a lone surrogate(\\uD83D)", e.getMessage());
    }
    try {
      new JsonUnflattener(json).withLeftAndRightBrackets('[', '\uDE00');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Right bracket cannot be a lone surrogate(\\uDE00)", e.getMessage());
    }

    // Map
    try {
      new JsonUnflattener(toMap(json)).withLeftAndRightBrackets('#', '#');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Both brackets cannot be the same", e.getMessage());
    }
    try {
      new JsonUnflattener(toMap(json)).withLeftAndRightBrackets('"', ']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Left bracket contains illegal character(\")", e.getMessage());
    }
    try {
      new JsonUnflattener(toMap(json)).withLeftAndRightBrackets(' ', ']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Left bracket contains illegal character( )", e.getMessage());
    }
    try {
      new JsonUnflattener(toMap(json)).withLeftAndRightBrackets('.', ']');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Left bracket contains illegal character(.)", e.getMessage());
    }
    try {
      new JsonUnflattener(toMap(json)).withLeftAndRightBrackets('[', '"');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Right bracket contains illegal character(\")", e.getMessage());
    }
    try {
      new JsonUnflattener(toMap(json)).withLeftAndRightBrackets('[', ' ');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Right bracket contains illegal character( )", e.getMessage());
    }
    try {
      new JsonUnflattener(toMap(json)).withLeftAndRightBrackets('[', '.');
      fail();
    } catch (IllegalArgumentException e) {
      assertEquals("Right bracket contains illegal character(.)", e.getMessage());
    }
  }

  @Test
  public void testWithNonObject() {
    assertEquals("123", JsonUnflattener.unflatten("123"));
    assertEquals("\"abc\"", JsonUnflattener.unflatten("\"abc\""));
    assertEquals("true", JsonUnflattener.unflatten("true"));
    assertEquals("[1,2,3]", JsonUnflattener.unflatten("[1,2,3]"));
  }

  @Test
  public void testWithNestedArrays() {
    assertEquals("[[{\"abc\":{\"def\":123}}]]", JsonUnflattener.unflatten("[[{\"abc.def\":123}]]"));
  }

  @Test
  public void testPrintMode() throws IOException {
    String src = "{\"abc.def\":123}";
    String json = new JsonUnflattener(src).withPrintMode(PrintMode.MINIMAL).unflatten();
    assertEquals(mapper.readTree(json).toString(), json);

    json = new JsonUnflattener(src).withPrintMode(PrintMode.PRETTY).unflatten();
    assertEquals(mapper.readTree(json).toPrettyString(), json);
  }

  @Test
  public void testNoCache() {
    JsonUnflattener ju = new JsonUnflattener("{\"abc.def\":123}");
    assertNotSame(ju.unflatten(), ju.unflatten());
    assertEquals("{\"abc\":{\"def\":123}}", ju.withPrintMode(PrintMode.MINIMAL).unflatten());

    // Map
    ju = new JsonUnflattener(toMap("{\"abc.def\":123}"));
    assertNotSame(ju.unflatten(), ju.unflatten());
    assertEquals("{\"abc\":{\"def\":123}}", ju.withPrintMode(PrintMode.MINIMAL).unflatten());
  }

  @Test
  public void testNullPointerException() {
    assertThrows(NullPointerException.class, () -> {
      new JsonUnflattener("{\"abc.def\":123}").withFlattenMode(null);
    });
    assertThrows(NullPointerException.class, () -> {
      new JsonUnflattener("{\"abc.def\":123}").withPrintMode(null);
    });
  }

  @Test
  public void testInitByReader() throws IOException {
    StringReader sr = new StringReader("{\"abc.def\":123}");

    assertEquals(new JsonUnflattener("{\"abc.def\":123}"), new JsonUnflattener(sr));
  }

  @Test
  public void testInitByMap() {
    assertEquals(new JsonUnflattener("{\"abc.def\":123}"),
        new JsonUnflattener(toMap("{\"abc.def\":123}")));
  }

  @Test
  public void testFlattenModeMongodb() throws IOException {
    URL url = Resources.getResource("test_mongo.json");
    String expectedJson = Resources.toString(url, StandardCharsets.UTF_8);

    URL urlMongo = Resources.getResource("test_mongo_flattened.json");
    String json = Resources.toString(urlMongo, StandardCharsets.UTF_8);

    JsonUnflattener ju = new JsonUnflattener(json).withFlattenMode(FlattenMode.MONGODB);
    assertEquals(mapper.readTree(expectedJson).toString(), ju.unflatten());

    // Map
    ju = new JsonUnflattener(toMap(json)).withFlattenMode(FlattenMode.MONGODB);
    assertEquals(mapper.readTree(expectedJson).toString(), ju.unflatten());
  }

  @Test
  public void testWithKeyTransformer() {
    String json = "{\"abc.de_f\":123}";
    JsonUnflattener ju = new JsonUnflattener(json).withFlattenMode(FlattenMode.MONGODB)
        .withKeyTransformer(new KeyTransformer() {

          @Override
          public String transform(String key) {
            return key.replace('_', '.');
          }

        });
    assertEquals("{\"abc\":{\"de.f\":123}}", ju.unflatten());

    // Map
    ju = new JsonUnflattener(toMap(json)).withFlattenMode(FlattenMode.MONGODB)
        .withKeyTransformer(new KeyTransformer() {

          @Override
          public String transform(String key) {
            return key.replace('_', '.');
          }

        });
    assertEquals("{\"abc\":{\"de.f\":123}}", ju.unflatten());
  }

  @Test
  public void testWithFlattenModeKeepBottomArrays() throws IOException {
    URL url = Resources.getResource("test_keep_primitive_arrays.json");
    String expectedJson = Resources.toString(url, StandardCharsets.UTF_8);

    URL urlKBA = Resources.getResource("test_keep_primitive_arrays_flattened.json");
    String json = Resources.toString(urlKBA, StandardCharsets.UTF_8);

    JsonUnflattener ju =
        new JsonUnflattener(json).withFlattenMode(FlattenMode.KEEP_PRIMITIVE_ARRAYS);
    assertEquals(mapper.readTree(expectedJson).toString(), ju.unflatten());

    // Map
    ju = new JsonUnflattener(toMap(json)).withFlattenMode(FlattenMode.KEEP_PRIMITIVE_ARRAYS);
    assertEquals(mapper.readTree(expectedJson).toString(), ju.unflatten());
  }

  @Test
  public void testWithJsonCore() throws IOException {
    URL url = Resources.getResource("test_long_decimal.json");
    String json = Resources.toString(url, StandardCharsets.UTF_8);

    ObjectMapper mapper =
        JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(DeserializationFeature.USE_BIG_INTEGER_FOR_INTS).build();

    JsonUnflattener ju = new JsonUnflattener(new Jackson3JsonCore(mapper), json);
    ju.withPrintMode(PrintMode.PRETTY);
    assertEquals(mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(json)),
        ju.unflatten());

    ju = new JsonUnflattener(new Jackson3JsonCore(mapper), new StringReader(json));
    ju.withPrintMode(PrintMode.PRETTY);
    assertEquals(mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(json)),
        ju.unflatten());

    ju = new JsonUnflattener(new Jackson3JsonCore(mapper),
        mapper.readValue(json, new TypeReference<Map<String, Object>>() {}));
    ju.withPrintMode(PrintMode.PRETTY);
    assertEquals(mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(json)),
        ju.unflatten());
  }

  @Test
  public void testWithEmptyStringKey() {
    String json = "{\"item_list[0][\\\"\\\"]\":67,\"item_list[0].val\":6}";
    assertEquals("{\"item_list\":[{\"\":67,\"val\":6}]}", JsonUnflattener.unflatten(json));
  }

  @Test
  public void testWithEmptyStringKeyAndMONGDB() {
    String json = "{\"item_list.0.\":67,\"item_list.0.val\":6}";
    assertEquals("{\"item_list\":[{\"\":67,\"val\":6}]}",
        new JsonUnflattener(json).withFlattenMode(FlattenMode.MONGODB).unflatten());
  }

  @Test
  public void testWithEmptyStringKeyAndMONGDBAndSeparator() {
    String json = "{\"item_list-0-\":67,\"item_list-0-val\":6}";
    assertEquals("{\"item_list\":[{\"\":67,\"val\":6}]}", new JsonUnflattener(json)
        .withFlattenMode(FlattenMode.MONGODB).withSeparator('-').unflatten());
  }

  @Test
  public void testWithEmptyStringKeyAtBeginningAndEnd() {
    String json = "{\"-0-\":67,\"-0-val\":6}";
    assertEquals("{\"\":[{\"\":67,\"val\":6}]}", new JsonUnflattener(json)
        .withFlattenMode(FlattenMode.MONGODB).withSeparator('-').unflatten());
  }

  @Test
  public void testEmptyKey() {
    for (FlattenMode mode : FlattenMode.values()) {
      for (String json : new String[] {"{\"\":1}", "{\"a\":1,\"\":2}", "{\"\":[]}"}) {
        assertEquals(json, new JsonUnflattener(json).withFlattenMode(mode).unflatten());
        assertEquals(toMap(json), new JsonUnflattener(json).withFlattenMode(mode).unflattenAsMap());
        String flattened = new JsonFlattener(json).withFlattenMode(mode).flatten();
        assertEquals(json, new JsonUnflattener(flattened).withFlattenMode(mode).unflatten());
      }
    }
    assertEquals("{\"\":1}", JsonUnflattener.unflatten(Collections.singletonMap("", 1)));
    // It is transformed as any other object key
    assertEquals("{\"empty\":1}", new JsonUnflattener("{\"\":1}")
        .withKeyTransformer(k -> k.isEmpty() ? "empty" : k).unflatten());
    // It is an object key, so it conflicts with an array at the root
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> JsonUnflattener.unflatten("{\"[0]\":1,\"\":2}"));
    assertEquals("Key() conflicts with another key: it needs an object where another key has put"
        + " an array", e.getMessage());
  }

  @Test
  public void testKeyOfSeparatorsAndBracketsOnly() {
    for (String key : new String[] {".", "[", "]", "[]", "..", "]["}) {
      for (String json : new String[] {"{\"" + key + "\":1}", "{\"a\":1,\"" + key + "\":2}",
          "{\"[0]\":1,\"" + key + "\":2}"}) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
            () -> JsonUnflattener.unflatten(json), json);
        assertEquals("Key(" + key + ") contains neither an object key nor an array index",
            e.getMessage());
      }
    }
  }

  @Test
  public void testComplexKeyWithLineTerminator() {
    // Issue: a complex key containing a line terminator and array-index-like text was split as
    // if "[7]" were an array index, because "." in the regex does not match line terminators
    String[] lineTerminators = {"\n", "\r", "\u0085", "\u2028", "\u2029"};
    for (String lt : lineTerminators) {
      String json = String.format("{\"\\u%04x[7]\":false}", (int) lt.charAt(0));
      Map<String, Object> expected = Map.of(lt + "[7]", false);
      for (FlattenMode mode : new FlattenMode[] {FlattenMode.NORMAL, FlattenMode.KEEP_ARRAYS,
          FlattenMode.KEEP_PRIMITIVE_ARRAYS}) {
        String flattened = new JsonFlattener(json).withFlattenMode(mode).flatten();
        assertEquals(expected,
            new JsonUnflattener(flattened).withFlattenMode(mode).unflattenAsMap(),
            "mode=" + mode + " key=U+" + Integer.toHexString(lt.charAt(0)));
      }
    }
  }

  @Test
  public void testComplexKeyWithLineTerminatorInReadmeExample() {
    String json = "[{\"a.a.[\\r\":1},2,{\"c\":[3,4]}]";
    assertEquals(json, JsonUnflattener.unflatten(JsonFlattener.flatten(json)));
  }

  @Test
  public void testComplexKeyWithLineTerminatorAndCustomBrackets() {
    String json = "{\"a<0>\\n\":1,\"b\":{\"c\\r<0>\":2}}";
    String flattened = new JsonFlattener(json).withLeftAndRightBrackets('<', '>').flatten();
    assertEquals("{\"<\\\"a<0>\\n\\\">\":1,\"b<\\\"c\\r<0>\\\">\":2}", flattened);
    assertEquals(json,
        new JsonUnflattener(flattened).withLeftAndRightBrackets('<', '>').unflatten());
  }

  @Test
  public void testMongodbModeKeysWithWhitespaceOrBrackets() {
    // Keys containing whitespace, brackets or line terminators were mangled in MONGODB mode
    // because the key part pattern relied on \b and excluded \s
    String[] jsons = {"{\"a[7]\":false}", // bracket-quoted by the flattener
        "{\"\\rx\":false}", // whitespace inside a plain key
        "{\"\\r[7]\":false}", // the fuzzer input
        "{\"a b\":{\"c d\":[1,2]}}", // whitespace in nested plain keys
        "{\"x\":{\"a[1]\":2}}", // complex key appended to a plain key without separator
        "{\"x\":{\"a[1]\":{\"y\":2}}}", // plain key after a complex key
        "{\"x\":{\"\":{\"y\":2}}}"}; // empty key still works
    for (String json : jsons) {
      String flattened = new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB).flatten();
      assertEquals(json,
          new JsonUnflattener(flattened).withFlattenMode(FlattenMode.MONGODB).unflatten(),
          "flattened=" + flattened);
    }
  }

  @Test
  public void testMongodbModeKeysWithWhitespaceOrBracketsAndSeparator() {
    String json = "{\"x\":{\"a[1]\":2,\"b c\":{\"d.e\":[3]}}}";
    String flattened = new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB)
        .withSeparator('-').flatten();
    assertEquals("{\"x[\\\"a[1]\\\"]\":2,\"x-b c-d.e-0\":3}", flattened);
    assertEquals(json, new JsonUnflattener(flattened).withFlattenMode(FlattenMode.MONGODB)
        .withSeparator('-').unflatten());
  }

  @Test
  public void testMongodbModeKeysWithBracketsAndIgnoreReservedCharacters() {
    // Brackets are not structural in MONGODB mode, so raw brackets must survive as-is
    String json = "{\"a[7]\":{\"b]c\":false}}";
    String flattened = new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB)
        .ignoreReservedCharacters().flatten();
    assertEquals("{\"a[7].b]c\":false}", flattened);
    assertEquals(json,
        new JsonUnflattener(flattened).withFlattenMode(FlattenMode.MONGODB).unflatten());
  }

  @Test
  public void testMongodbModeBracketedDigitsAreAnObjectKey() {
    for (String[] pair : new String[][] {{"{\"[0]\":1}", "{\"[0]\":1}"},
        {"{\"a.[ 7 ].b\":1}", "{\"a\":{\"[ 7 ]\":{\"b\":1}}}"},
        {"{\"a.1.[0]\":1}", "{\"a\":[null,{\"[0]\":1}]}"},
        {"{\"[0]\":1,\"\":2}", "{\"[0]\":1,\"\":2}"}}) {
      assertEquals(pair[1],
          new JsonUnflattener(pair[0]).withFlattenMode(FlattenMode.MONGODB).unflatten());
    }

    String json = "{\"[7]\":{\"b]c\":false}}";
    String flattened = new JsonFlattener(json).withFlattenMode(FlattenMode.MONGODB)
        .ignoreReservedCharacters().flatten();
    assertEquals("{\"[7].b]c\":false}", flattened);
    assertEquals(json,
        new JsonUnflattener(flattened).withFlattenMode(FlattenMode.MONGODB).unflatten());
  }

  @Test
  public void testObjectsInKeptArraysAreUnflattenedOnce() {
    // They were unflattened again for every object key on the path to the array
    for (String json : new String[] {"{\"a\":[{\"c.d\":1}]}", "{\"a\":{\"b\":[{\"c.d\":1}]}}",
        "{\"a\":{\"b\":{\"x\":[[{\"c.d\":1}]]}}}"}) {
      String flattened =
          new JsonFlattener(json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten();
      assertEquals(json,
          new JsonUnflattener(flattened).withFlattenMode(FlattenMode.KEEP_ARRAYS).unflatten());
    }
    assertEquals("{\"a!\":{\"b!\":{\"c!\":[{\"k!\":1}]}}}",
        new JsonUnflattener("{\"a.b.c\":[{\"k\":1}]}").withFlattenMode(FlattenMode.KEEP_ARRAYS)
            .withKeyTransformer(k -> k + "!").unflatten());
    // An array below an index is handled the same way
    assertEquals("{\"a\":[[{\"b\":{\"c\":1}}]]}",
        JsonUnflattener.unflatten("{\"a[0]\":[{\"b.c\":1}]}"));
  }

  @Test
  public void testArrayIndexBeyondIntRange() {
    for (FlattenMode mode : new FlattenMode[] {FlattenMode.NORMAL, FlattenMode.MONGODB}) {
      String key = mode == FlattenMode.MONGODB ? "a.99999999999" : "a[99999999999]";
      IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
          () -> new JsonUnflattener("{\"" + key + "\":1}").withFlattenMode(mode).unflatten());
      assertEquals(IllegalArgumentException.class, e.getClass());
      assertEquals("Array index(99999999999) exceeds the allowed number of array elements",
          e.getMessage());
    }
  }

  @Test
  public void testUnflattenMapWithControlCharacters() {
    // The Map constructor serializes through StringEscapePolicy.DEFAULT, which used to leave
    // control characters other than \b \t \n \f \r unescaped and produce invalid JSON
    Map<String, Object> flattened = Map.of("a\u000b.b", "\u001f");
    assertEquals(Map.of("a\u000b", Map.of("b", "\u001f")),
        new JsonUnflattener(flattened).unflattenAsMap());
  }

  @Test
  public void testMongodbModeKeyAlternatingSurrogatePairs() throws InterruptedException {
    // The MONGODB plain key pattern is a quantified group, and Pattern$GroupCurly recursed once
    // per change of match width, so a key alternating between BMP characters and surrogate pairs
    // used to overflow the stack(OSS-Fuzz issue 563678627)
    String json = "{\"" + "a\uD83D\uDE00".repeat(10000) + "\":1}";
    AtomicReference<Throwable> failure = new AtomicReference<>();
    Runnable unflatten = () -> assertEquals(json,
        new JsonUnflattener(json).withFlattenMode(FlattenMode.MONGODB).unflatten());

    // A dedicated 256KB stack keeps the test independent of the default thread stack size
    Thread thread = new Thread(null, unflatten, "small-stack-unflatten", 256 * 1024);
    thread.setUncaughtExceptionHandler((t, e) -> failure.set(e));
    thread.start();
    thread.join();

    if (failure.get() != null) {
      throw new AssertionError("Unflattening failed on a 256KB stack", failure.get());
    }
  }

  @Test
  public void testKeyNestingDepthLimit() {
    // Every key part becomes one nesting level, so a long flat key used to build a structure too
    // deep for a recursive JSON writer such as Gson's to serialize(OSS-Fuzz issue 529936493)
    JsonCore<?> gson = new GsonJsonCore();
    String deepest = "{\"a" + ".a".repeat(499) + "\":1}";
    String nested = "{\"a\":".repeat(500) + "1" + "}".repeat(500);
    assertEquals(nested, new JsonUnflattener(gson, deepest).unflatten());
    assertEquals(nested, new JsonUnflattener(deepest).unflatten());

    String tooDeep = "{\"a" + ".a".repeat(500) + "\":1}";
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(gson, tooDeep).unflatten());
    assertEquals("Key nesting depth exceeds the maximum allowed(500)", e.getMessage());
    assertThrows(IllegalArgumentException.class, () -> new JsonUnflattener(tooDeep).unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(gson, "{\"" + "[0]".repeat(501) + "\":1}").unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(gson, "{\"a" + ".0".repeat(500) + "\":1}")
            .withFlattenMode(FlattenMode.MONGODB).unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(gson, "{\"a" + ".a".repeat(100000) + "\":1}").unflatten());
  }

  @Test
  public void testKeyNestingDepthLimitIsPerKey() {
    String json = "{\"a" + ".a".repeat(499) + "\":1,\"b" + ".b".repeat(499) + "\":2}";
    assertDoesNotThrow(() -> new JsonUnflattener(new GsonJsonCore(), json).unflatten());
  }

  @Test
  public void testArrayPaddingLimit() {
    // An array index is padded with nulls up to its position, so a few bytes used to allocate an
    // array of any size, ex: {"[200000000]":1} ran out of a 2 GB heap
    JsonCore<?> gson = new GsonJsonCore();
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(gson, "{\"[10000000]\":1}").unflatten());
    assertEquals("Array index(10000000) exceeds the allowed number of array elements", e.getMessage());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener("{\"[10000000]\":1}").unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(gson, "{\"[2147483647]\":1}").unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(gson, "{\"a[10000000].b\":1}").unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(gson, "{\"a.10000000\":1}").withFlattenMode(FlattenMode.MONGODB)
            .unflatten());

    // The allowance is 10000 nulls plus the total length of the keys: "[10006]" pads 10007 nulls
    List<?> padded = (List<?>) new JsonUnflattener(gson, "{\"[10006]\":1}").unflattenAsMap()
        .get(JsonUnflattener.ROOT);
    assertEquals(10007, padded.size());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(gson, "{\"[10007]\":1}").unflatten());
    assertEquals("{\"a\":[null,null,null,null,null,1]}",
        new JsonUnflattener(gson, "{\"a[5]\":1}").unflatten());
  }

  @Test
  public void testArrayPaddingLimitIsSharedByAllKeys() {
    StringBuilder json = new StringBuilder("{");
    for (int i = 0; i < 20; i++) {
      json.append(i == 0 ? "" : ",").append("\"k").append(i).append("[999]\":1");
    }
    String twentyKeys = json.append('}').toString();
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(new GsonJsonCore(), twentyKeys).unflatten());

    // Objects in a kept array are unflattened one by one, and they draw on the same allowance
    String keptArray = "[{\"[6000]\":1},{\"[6000]\":1}]";
    assertDoesNotThrow(() -> new JsonUnflattener("[{\"[6000]\":1}]").unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(keptArray).withFlattenMode(FlattenMode.KEEP_ARRAYS).unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener("{\"a\":" + keptArray + "}")
            .withFlattenMode(FlattenMode.KEEP_ARRAYS).unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener("{\"a.b\":" + keptArray + "}")
            .withFlattenMode(FlattenMode.KEEP_ARRAYS).unflatten());

    // A kept array is unflattened again for every part of its key, its keys still count once
    String longKey = "k".repeat(3000);
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener(
            "{\"a.b.c.d.e.f\":[{\"" + longKey + "\":1}],\"z[20000]\":1}").unflatten());
  }

  @Test
  public void testArrayPaddingLimitAcceptsLargeArraysInAnyKeyOrder() {
    JsonUnflattener ju = new JsonUnflattener("{\"[9000]\":1}");
    assertEquals(ju.unflatten(), ju.unflatten());
    assertDoesNotThrow(() -> ju.unflattenAsMap());

    StringBuilder sb = new StringBuilder("{\"a\":[");
    for (int i = 0; i < 50000; i++) {
      sb.append(i == 0 ? "" : ",").append(i % 3 == 0 ? "null" : "{\"b\":" + i + "}");
    }
    String json = sb.append("]}").toString();
    Map<String, Object> flat = JsonFlattener.flattenAsMap(json);
    Map<String, Object> reversed = new LinkedHashMap<>();
    List<String> keys = new ArrayList<>(flat.keySet());
    Collections.reverse(keys);
    keys.forEach(k -> reversed.put(k, flat.get(k)));
    assertEquals(json, JsonUnflattener.unflatten(reversed));
  }

  @Test
  public void testArraysOfObjectsWithNonDefaultJsonCore() {
    // Objects and arrays inside an array value used to be unflattened with Jackson3JsonCore whatever
    // JsonCore was given, so mixing Gson values into Jackson nodes threw ClassCastException
    JsonCore<?> gson = new GsonJsonCore();
    assertEquals("{\"a\":[{\"b\":1}]}",
        new JsonUnflattener(gson, "{\"a\":[{\"b\":1}]}").unflatten());
    assertEquals("{\"a\":[1,[2]]}", new JsonUnflattener(gson, "{\"a\":[1,[2]]}").unflatten());
    assertEquals("[{\"b\":1}]", new JsonUnflattener(gson, "[{\"b\":1}]")
        .withFlattenMode(FlattenMode.KEEP_ARRAYS).unflatten());

    String json = "{\"a\":{\"c\":[{\"b\":[1,{\"d\":null}]},[{\"e\":\"f\"}],3]}}";
    String flat = new JsonFlattener(gson, json).withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten();
    assertEquals(json,
        new JsonUnflattener(gson, flat).withFlattenMode(FlattenMode.KEEP_ARRAYS).unflatten());
    assertEquals(Map.of("a", List.of(Map.of("b", 1))),
        new JsonUnflattener(gson, "{\"a\":[{\"b\":1}]}").unflattenAsMap());
  }

  @Test
  public void testWithMaxArrayElements() {
    List<?> padded = (List<?>) new JsonUnflattener("{\"[20000]\":1}")
        .withMaxArrayElements(Long.MAX_VALUE).unflattenAsMap().get(JsonUnflattener.ROOT);
    assertEquals(20001, padded.size());

    // Every element created from an indexed key counts, padded or not
    assertEquals("[null,null,1]",
        new JsonUnflattener("{\"[2]\":1}").withMaxArrayElements(3).unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener("{\"[3]\":1}").withMaxArrayElements(3).unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener("{\"[0]\":1,\"[1]\":1,\"[2]\":1,\"[3]\":1}")
            .withMaxArrayElements(3).unflatten());
    assertEquals("{\"a\":1}", new JsonUnflattener("{\"a\":1}").withMaxArrayElements(0).unflatten());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener("{\"a\":1}").withMaxArrayElements(-1));

    // Objects inside a kept array count towards the same limit
    String kept = "{\"x\":[{\"[1]\":1},{\"[1]\":1}]}";
    assertEquals("{\"x\":[[null,1],[null,1]]}", new JsonUnflattener(kept)
        .withFlattenMode(FlattenMode.KEEP_ARRAYS).withMaxArrayElements(4).unflatten());
    assertThrows(IllegalArgumentException.class, () -> new JsonUnflattener(kept)
        .withFlattenMode(FlattenMode.KEEP_ARRAYS).withMaxArrayElements(3).unflatten());
  }

  @Test
  public void testWithMaxNestingDepth() {
    assertEquals("{\"a\":{\"b\":1}}",
        new JsonUnflattener("{\"a.b\":1}").withMaxNestingDepth(2).unflatten());
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener("{\"a.b.c\":1}").withMaxNestingDepth(2).unflatten());
    assertEquals("Key nesting depth exceeds the maximum allowed(2)", e.getMessage());
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener("{\"a\":1}").withMaxNestingDepth(0));

    // Objects inside a kept array are unflattened with the same limit
    assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener("{\"x\":[{\"a.b.c\":1}]}").withMaxNestingDepth(2).unflatten());

    // Gson writes 600 levels on the default stack, while the default limit refuses them
    JsonCore<?> gson = new GsonJsonCore();
    String deep = "{\"a" + ".a".repeat(599) + "\":1}";
    assertThrows(IllegalArgumentException.class, () -> new JsonUnflattener(gson, deep).unflatten());
    assertEquals("{\"a\":".repeat(600) + "1" + "}".repeat(600),
        new JsonUnflattener(gson, deep).withMaxNestingDepth(600).unflatten());
  }

  @Test
  public void testOutputIsWrittenByJsonCore() {
    // The output is written with the ObjectMapper of the JsonCore, so a raised nesting limit applies
    JsonFactory factory = JsonFactory.builder()
        .streamWriteConstraints(StreamWriteConstraints.builder().maxNestingDepth(1000).build())
        .streamReadConstraints(StreamReadConstraints.builder().maxNestingDepth(1000).build())
        .build();
    JsonCore<?> raised = new Jackson3JsonCore(JsonMapper.builder(factory).build());
    String deep = "{\"a" + ".a".repeat(599) + "\":1}";
    assertEquals("{\"a\":".repeat(600) + "1" + "}".repeat(600),
        new JsonUnflattener(raised, deep).withMaxNestingDepth(600).unflatten());
    assertThrows(RuntimeException.class,
        () -> new JsonUnflattener(deep).withMaxNestingDepth(600).unflatten());

    // PrintMode.MINIMAL stays minimal when the ObjectMapper indents
    JsonCore<?> indenting =
        new Jackson3JsonCore(JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build());
    assertEquals("{\"a\":{\"b\":\"c d\"}}",
        new JsonUnflattener(indenting, "{\"a.b\":\"c d\"}").unflatten());
    assertEquals(
        new JsonUnflattener("{\"a.b\":\"c d\"}").withPrintMode(PrintMode.PRETTY).unflatten(),
        new JsonUnflattener(indenting, "{\"a.b\":\"c d\"}").withPrintMode(PrintMode.PRETTY)
            .unflatten());
  }

  @Test
  public void testNonFiniteNumbersRoundTrip() {
    Map<String, Object> flattened = JsonFlattener.flattenAsMap("{\"a\":{\"b\":1e400}}");
    assertEquals(Double.POSITIVE_INFINITY, flattened.get("a.b"));
    assertEquals("{\"a\":{\"b\":\"Infinity\"}}", JsonUnflattener.unflatten(flattened));
    assertEquals(Double.POSITIVE_INFINITY,
        ((Map<?, ?>) JsonUnflattener.unflattenAsMap("{\"a.b\":1e400}").get("a")).get("b"));
  }

  @Test
  public void testUnflattenAsMapWritesNoJson() {
    // unflattenAsMap and the objects inside kept arrays used to write their result and parse it back,
    // so Gson refused anything deeper than its 255-level reading limit below the default of 500
    JsonCore<?> gson = new GsonJsonCore();
    String deep = "{\"a" + ".a".repeat(499) + "\":1}";
    Map<String, Object> map = new JsonUnflattener(gson, deep).unflattenAsMap();
    for (int i = 0; i < 499; i++) {
      @SuppressWarnings("unchecked")
      Map<String, Object> inner = (Map<String, Object>) map.get("a");
      map = inner;
    }
    assertEquals(1, ((Number) map.get("a")).intValue());

    String kept = "{\"x\":[{\"a" + ".a".repeat(299) + "\":1}]}";
    assertEquals("{\"x\":[" + "{\"a\":".repeat(300) + "1" + "}".repeat(300) + "]}",
        new JsonUnflattener(gson, kept).withFlattenMode(FlattenMode.KEEP_ARRAYS).unflatten());

    // Jackson 3 refuses to write more than 500 levels, which a Map never needs
    String deeper = "{\"a" + ".a".repeat(599) + "\":1}";
    assertDoesNotThrow(
        () -> new JsonUnflattener(deeper).withMaxNestingDepth(600).unflattenAsMap());
  }

  private static void assertConflict(String json, String message) {
    for (JsonCore<?> core : List.of(new Jackson3JsonCore(), new GsonJsonCore())) {
      IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
          () -> new JsonUnflattener(core, json).unflatten());
      assertEquals(message, e.getMessage());
      assertThrows(IllegalArgumentException.class,
          () -> new JsonUnflattener(core, json).unflattenAsMap());
    }
  }

  // Keys which put different things on the same path cannot come from JsonFlattener, but
  // hand-made input can hold them, ex: a spreadsheet with both "a.b" and "a.b.c" (issue #94).
  // Each JSON library used to throw its own exception from a cast, which named no key
  @Test
  public void testConflictingKeysThrowIllegalArgumentException() {
    String conflict =
        "Key(%s) conflicts with another key: it needs %s where another key has put %s";

    assertConflict("{\"a.b\":\"title\",\"a.b.c\":\"fieldName\"}",
        String.format(conflict, "a.b.c", "an object", "a value"));
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("a.b", "title");
    map.put("a.b.c", "fieldName");
    assertThrows(IllegalArgumentException.class, () -> JsonUnflattener.unflattenAsMap(map));

    // Every place a key walks through: an object or an array, found under a key or an index
    assertConflict("{\"[0]\":1,\"a[0]\":2}",
        String.format(conflict, "a[0]", "an object", "an array"));
    assertConflict("{\"a\":1,\"a[0]\":2}", String.format(conflict, "a[0]", "an array", "a value"));
    assertConflict("{\"a.b\":1,\"a[0]\":2}",
        String.format(conflict, "a[0]", "an array", "an object"));
    assertConflict("{\"a\":1,\"[0][0]\":2}",
        String.format(conflict, "[0][0]", "an array", "an object"));
    assertConflict("{\"[0]\":1,\"[0][0]\":2}",
        String.format(conflict, "[0][0]", "an array", "a value"));
    assertConflict("{\"[0]\":1,\"a.b\":2}",
        String.format(conflict, "a.b", "an object", "an array"));
    assertConflict("{\"a[0]\":1,\"a.b\":2}",
        String.format(conflict, "a.b", "an object", "an array"));
    assertConflict("{\"a\":1,\"[0].b\":2}",
        String.format(conflict, "[0].b", "an array", "an object"));
    assertConflict("{\"[0]\":1,\"[0].b\":2}",
        String.format(conflict, "[0].b", "an object", "a value"));
    assertConflict("{\"[0]\":1,\"a\":2}", String.format(conflict, "a", "an object", "an array"));
    assertConflict("{\"a\":1,\"[0]\":2}", String.format(conflict, "[0]", "an array", "an object"));
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener("{\"[0]\":1,\"a\":[2]}")
            .withFlattenMode(FlattenMode.KEEP_ARRAYS).unflatten());
    assertEquals(String.format(conflict, "a", "an object", "an array"), e.getMessage());
    e = assertThrows(IllegalArgumentException.class,
        () -> new JsonUnflattener("{\"a.b\":1,\"a.0\":2}").withFlattenMode(FlattenMode.MONGODB)
            .unflatten());
    assertEquals(String.format(conflict, "a.0", "an array", "an object"), e.getMessage());

    // Only the exception changes: in the other order the later value still replaces the earlier
    assertEquals("{\"a\":{\"b\":\"title\"}}",
        JsonUnflattener.unflatten("{\"a.b.c\":\"fieldName\",\"a.b\":\"title\"}"));
    assertEquals("{\"a\":1}", JsonUnflattener.unflatten("{\"a[0]\":2,\"a\":1}"));
  }

}
