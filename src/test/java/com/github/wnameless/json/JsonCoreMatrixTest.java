/*
 *
 * Copyright 2026 Wei-Ming Wu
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
package com.github.wnameless.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import com.github.wnameless.json.base.GsonJsonCore;
import com.github.wnameless.json.base.Jackson3JsonCore;
import com.github.wnameless.json.base.JacksonJsonCore;
import com.github.wnameless.json.base.JakartaJsonCore;
import com.github.wnameless.json.base.JsonCore;
import com.github.wnameless.json.base.JsonValueCore;
import com.github.wnameless.json.base.JsonValueUtils;
import com.github.wnameless.json.base.OrgJsonCore;
import com.github.wnameless.json.flattener.FlattenMode;
import com.github.wnameless.json.flattener.JsonFlattener;
import com.github.wnameless.json.flattener.JsonFlattenerFactory;
import com.github.wnameless.json.unflattener.JsonUnflattener;
import com.github.wnameless.json.unflattener.JsonUnflattenerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the same flattening and unflattening on every JsonCore and compares each result with the one
 * of the default Jackson3JsonCore.
 *
 * Line coverage cannot tell which JsonCore ran a line, so a bug which shows up only with one JSON
 * library passes the rest of the suite: unflattening arrays of objects threw ClassCastException
 * with every core but Jackson3JsonCore from 0.12.0 until 0.18.7, and JakartaJsonCore unflattened
 * every input wrong until json-base 3.2.0.
 *
 * Results are compared as JSON trees, so the key order and the number format of each library do
 * not count, while the Java type of a number in a Map does, ex: OrgJsonCore put a BigDecimal where
 * the other cores put a Double before json-base 3.2.0. An exception counts by its class.
 *
 * Numbers which the libraries read differently, ex: 1e2 is a double for Jackson and an integer for
 * the others, are left out of the comparison and pinned per library by
 * testNumbersFollowTheJsonLibrary instead.
 */
public class JsonCoreMatrixTest {

  private static final JsonCore<?> REFERENCE = new Jackson3JsonCore();
  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  static Stream<Named<JsonCore<?>>> cores() {
    return Stream.of(Named.of("Jackson3JsonCore", new Jackson3JsonCore()),
        Named.of("JacksonJsonCore", new JacksonJsonCore()),
        Named.of("GsonJsonCore", new GsonJsonCore()), Named.of("OrgJsonCore", new OrgJsonCore()),
        Named.of("JakartaJsonCore", new JakartaJsonCore()));
  }

  private static final List<String> JSONS = List.of( //
      "{\"a\":{\"b\":1,\"c\":[1,2,{\"d\":true}]},\"e\":null}",
      "{\"a\":[[{\"b\":[{\"c\":\"x\"}]}],[]],\"f\":{},\"g\":[{},[]]}",
      "{\"a\":[1,{\"b\":2}],\"c\":[[3,4],[5]],\"d\":[null,false,\"s\"]}",
      "[1,[2,[3,{\"a\":[]}]],{}]", "[[{\"a\":1}],{\"b\":[2]}]",
      "{\"i\":0,\"n\":-7,\"d\":1.5,\"l\":12345678901234,\"t\":true,\"z\":null}",
      "{\"中文\":\"太極\\n\\t\\\"\\\\/\",\"emoji\":\"😀\",\"ctl\":\"\\u0001\"}",
      "{\"a.b\":1,\"c[0]\":{\"d\":2},\"\":3,\"e\":{\"\":4}}", //
      "{}", "[]", "\"text\"", "true", "123", "null");

  // Keys which conflict ({"a.b":"x","a.b.c":1}) give a result which depends on their order, and
  // org.json keeps object keys in no particular order, so only the order which throws on every
  // core is here; JsonUnflattenerTest covers the other one
  private static final List<String> FLATTENED = List.of( //
      "{\"a.b\":1,\"a.c\":2}", "{\"a[0]\":1,\"a[2]\":3}",
      "{\"a[0].b\":1,\"a[0].c[1].d\":2,\"a[1]\":true}", "{\"[0][1]\":1,\"[0][0].x\":null}",
      "{\"[1]\":{}}", "{\"a.0.b\":1,\"a.1\":[2]}", "{\"[\\\"a.b\\\"].c\":1,\"d\":[{\"e.f\":2}]}",
      "{\"a\":[{\"b.c\":1},[2,{\"d[0]\":3}]],\"e.f\":4}", "{\"a.b\":\"x\",\"a.b.c\":1}", "{}",
      "{\"root\":[1,2]}");

  // Every case runs in every mode, so each one also covers the keys a mode does not accept
  private static Map<String, Object> results(JsonCore<?> core) {
    Map<String, Object> results = new LinkedHashMap<>();
    for (FlattenMode mode : FlattenMode.values()) {
      for (String json : JSONS) {
        String c = mode + " " + json + " ";
        results.put(c + "flatten",
            tree(() -> new JsonFlattener(core, json).withFlattenMode(mode).flatten()));
        results.put(c + "flattenAsMap",
            map(() -> new JsonFlattener(core, json).withFlattenMode(mode).flattenAsMap()));
        results.put(c + "flatten(JsonValueBase)",
            tree(() -> new JsonFlattener(core.parse(json)).withFlattenMode(mode).flatten()));
        // A read-only view offers no way to change the tree, so this also shows that flattening
        // needs none
        results.put(c + "flatten(read-only view)", tree(() -> new JsonFlattener(
            JsonValueUtils.unmodifiableValue(core.parse(json))).withFlattenMode(mode).flatten()));
        results.put(c + "flattenAsMap(read-only view)",
            map(() -> new JsonFlattener(JsonValueUtils.unmodifiableValue(core.parse(json)))
                .withFlattenMode(mode).flattenAsMap()));
        results.put(c + "round trip", tree(() -> {
          String flattened = new JsonFlattener(core, json).withFlattenMode(mode).flatten();
          return new JsonUnflattener(core, flattened).withFlattenMode(mode).unflatten();
        }));
        results.put(c + "round trip through Map", tree(() -> {
          Map<String, Object> flattened =
              new JsonFlattener(core, json).withFlattenMode(mode).flattenAsMap();
          return new JsonUnflattener(core, flattened).withFlattenMode(mode).unflatten();
        }));
      }
      for (String json : FLATTENED) {
        String c = mode + " " + json + " ";
        results.put(c + "unflatten",
            tree(() -> new JsonUnflattener(core, json).withFlattenMode(mode).unflatten()));
        results.put(c + "unflattenAsMap",
            map(() -> new JsonUnflattener(core, json).withFlattenMode(mode).unflattenAsMap()));
      }
    }
    return results;
  }

  private static Object tree(Supplier<String> json) {
    try {
      return MAPPER.readTree(json.get());
    } catch (RuntimeException e) {
      return e.getClass().getName();
    }
  }

  private static Object map(Supplier<Map<String, Object>> map) {
    try {
      return MAPPER.valueToTree(map.get());
    } catch (RuntimeException e) {
      return e.getClass().getName();
    }
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("cores")
  public void testSameResultsAsJackson3JsonCore(JsonCore<?> core) {
    Map<String, Object> expected = results(REFERENCE);
    Map<String, Object> actual = results(core);
    List<String> differences = new ArrayList<>();
    expected.forEach((c, result) -> {
      if (!result.equals(actual.get(c))) {
        differences.add(c + "\n  expected: " + result + "\n  actual:   " + actual.get(c));
      }
    });
    assertEquals("", String.join("\n", differences));
  }

  // The table of numbers in the README: each library reads numbers in its own way, and
  // json-flattener keeps what it reads
  @ParameterizedTest(name = "{0}")
  @MethodSource("cores")
  public void testNumbersFollowTheJsonLibrary(JsonCore<?> core) {
    boolean jackson = core instanceof Jackson3JsonCore || core instanceof JacksonJsonCore;
    String huge = "1" + "0".repeat(400);
    assertNumber(core, "1.5", "1.5", 1.5);
    assertNumber(core, "1.50", jackson ? "1.5" : "1.50", jackson ? 1.5 : new BigDecimal("1.50"));
    assertNumber(core, "1e2", jackson ? "100.0" : "100", jackson ? 100.0 : BigInteger.valueOf(100));
    assertNumber(core, "1e400", jackson ? "\"Infinity\"" : huge,
        jackson ? Double.POSITIVE_INFINITY : new BigInteger(huge));
    assertNumber(core, "12345678901234567890", "12345678901234567890",
        new BigInteger("12345678901234567890"));
  }

  private static void assertNumber(JsonCore<?> core, String number, String flattened,
      Object value) {
    String json = "{\"a\":" + number + "}";
    assertEquals("{\"a\":" + flattened + "}", new JsonFlattener(core, json).flatten(), json);
    assertEquals(value, new JsonFlattener(core, json).flattenAsMap().get("a"), json);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("cores")
  public void testFactoriesUseTheJsonCore(JsonCore<?> core) {
    String json = "{\"a\":[{\"b\":[1,{\"c\":2}]}]}";
    JsonFlattenerFactory flattenerFactory =
        new JsonFlattenerFactory(f -> f.withFlattenMode(FlattenMode.KEEP_ARRAYS), core);
    JsonUnflattenerFactory unflattenerFactory =
        new JsonUnflattenerFactory(u -> u.withFlattenMode(FlattenMode.KEEP_ARRAYS), core);
    String flattened = flattenerFactory.build(json).flatten();
    assertEquals(tree(() -> json),
        tree(() -> unflattenerFactory.build(flattened).unflatten()));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("cores")
  public void testFlatteningLeavesTheInputUnchanged(JsonCore<?> core) {
    for (FlattenMode mode : FlattenMode.values()) {
      for (String json : JSONS) {
        JsonValueCore<?> input = core.parse(json);
        tree(() -> new JsonFlattener(input).withFlattenMode(mode).flatten());
        assertEquals(tree(() -> json), tree(() -> core.toJson(input)), mode + " " + json);
      }
    }
  }

}
