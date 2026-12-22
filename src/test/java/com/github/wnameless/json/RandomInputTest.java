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
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import com.github.wnameless.json.base.GsonJsonCore;
import com.github.wnameless.json.base.Jackson3JsonCore;
import com.github.wnameless.json.base.JakartaJsonCore;
import com.github.wnameless.json.base.JsonCore;
import com.github.wnameless.json.base.OrgJsonCore;
import com.github.wnameless.json.flattener.FlattenMode;
import com.github.wnameless.json.flattener.JsonFlattener;
import com.github.wnameless.json.unflattener.JsonUnflattener;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Checks what must hold for every input on random ones, made of the characters which mean something
 * in a flattened key. The seeds are fixed, so a failure is repeatable.
 *
 * The fuzz targets ignore a RuntimeException, and branch coverage does not tell which combinations
 * of branches were run, so neither noticed that the key "" threw NullPointerException and that
 * "[0]" threw NumberFormatException in MONGODB mode.
 */
public class RandomInputTest {

  private static final int ROUNDS = 40_000;
  private static final JsonMapper MAPPER = JsonMapper.builder().build();
  private static final List<JsonCore<?>> CORES = List.of(new Jackson3JsonCore(),
      new GsonJsonCore(), new OrgJsonCore(), new JakartaJsonCore());
  // Separator, left bracket, right bracket
  private static final String[] SYNTAXES = {".[]", "/()", "_<>"};

  private final Random random = new Random(20261222);

  private <T> T pick(List<T> values) {
    return values.get(random.nextInt(values.size()));
  }

  private String randomKey(String syntax) {
    List<String> pieces = List.of(syntax.substring(0, 1), syntax.substring(1, 2),
        syntax.substring(2), "\"", " ", "\n", "0", "2", "99999999999", "a", "b", "\\",
        "\uD83D\uDE00", syntax.charAt(1) + "0" + syntax.charAt(2), syntax.charAt(1) + "\"",
        "\"" + syntax.charAt(2));
    StringBuilder key = new StringBuilder();
    for (int i = random.nextInt(5); i > 0; i--) key.append(pick(pieces));
    return key.toString();
  }

  private JsonNode randomValue(String syntax, int depth) {
    switch (random.nextInt(depth > 0 ? 6 : 4)) {
      case 0:
        return MAPPER.getNodeFactory().numberNode(random.nextInt(10));
      case 1:
        return MAPPER.getNodeFactory().stringNode(randomKey(syntax));
      case 2:
        return MAPPER.getNodeFactory().booleanNode(true);
      case 3:
        return MAPPER.getNodeFactory().nullNode();
      case 4:
        return randomArray(syntax, depth - 1);
      default:
        return randomObject(syntax, depth - 1);
    }
  }

  private ArrayNode randomArray(String syntax, int depth) {
    ArrayNode array = MAPPER.createArrayNode();
    for (int i = random.nextInt(4); i > 0; i--) array.add(randomValue(syntax, depth));
    return array;
  }

  private ObjectNode randomObject(String syntax, int depth) {
    ObjectNode object = MAPPER.createObjectNode();
    for (int i = random.nextInt(4); i > 0; i--) {
      object.set(randomKey(syntax), randomValue(syntax, depth));
    }
    return object;
  }

  private static JsonUnflattener unflattener(JsonCore<?> core, String json, FlattenMode mode,
      String syntax) {
    return new JsonUnflattener(core, json).withFlattenMode(mode).withSeparator(syntax.charAt(0))
        .withLeftAndRightBrackets(syntax.charAt(1), syntax.charAt(2));
  }

  @Test
  public void testAnyKeyUnflattensOrThrowsIllegalArgumentException() {
    int unflattened = 0;
    for (int n = 0; n < ROUNDS; n++) {
      String syntax = pick(List.of(SYNTAXES));
      FlattenMode mode = pick(List.of(FlattenMode.values()));
      JsonCore<?> core = pick(CORES);
      String json = MAPPER.writeValueAsString(randomObject(syntax, 2));
      try {
        unflattener(core, json, mode, syntax).unflatten();
        unflattened++;
      } catch (RuntimeException e) {
        // A subclass, ex: NumberFormatException, is a failure nobody has thought of
        assertEquals(IllegalArgumentException.class, e.getClass(),
            () -> mode + " " + syntax + " " + core.getClass().getSimpleName() + " " + json);
      }
    }
    assertTrue(unflattened > ROUNDS / 4, "Too few inputs unflattened: " + unflattened);
  }

  @Test
  public void testRoundTrip() {
    int restored = 0;
    for (int n = 0; n < ROUNDS; n++) {
      String syntax = pick(List.of(SYNTAXES));
      FlattenMode mode = pick(List.of(FlattenMode.values()));
      JsonCore<?> core = pick(CORES);
      JsonNode node = random.nextInt(4) == 0 ? randomArray(syntax, 3) : randomObject(syntax, 3);
      if (isKnownLimitation(node, mode, syntax)) continue;

      String json = MAPPER.writeValueAsString(node);
      String input = mode + " " + syntax + " " + core.getClass().getSimpleName() + " " + json;
      String flattened;
      String result;
      try {
        flattened = new JsonFlattener(core, json).withFlattenMode(mode)
            .withSeparator(syntax.charAt(0))
            .withLeftAndRightBrackets(syntax.charAt(1), syntax.charAt(2)).flatten();
        result = unflattener(core, flattened, mode, syntax).unflatten();
      } catch (RuntimeException e) {
        throw new AssertionError(input, e);
      }
      assertEquals(node, MAPPER.readTree(result), () -> input + " flattened to " + flattened);
      restored++;
    }
    assertTrue(restored > ROUNDS / 4, "Too few inputs restored: " + restored);
  }

  // Inputs which are known not to survive the round trip
  private static boolean isKnownLimitation(JsonNode root, FlattenMode mode, String syntax) {
    boolean mongodb = mode == FlattenMode.MONGODB;
    // MONGODB mode writes the index of a root array after a separator, as if below an empty key
    if (mongodb && root.isArray() && !root.isEmpty()) return true;
    return hasUnrestorableKey(root, mongodb, syntax);
  }

  private static boolean hasUnrestorableKey(JsonNode node, boolean mongodb, String syntax) {
    Pattern endsWrappingEarly =
        Pattern.compile("\"\\s*" + Pattern.quote(syntax.substring(2)));
    for (Map.Entry<String, JsonNode> field : node.properties()) {
      String key = field.getKey();
      if (endsWrappingEarly.matcher(key).find()) return true;
      if (mongodb) {
        // Refused by JsonFlattener, or read as an array index
        if (key.contains(syntax.substring(0, 1)) || key.matches("[0-9]+")) return true;
        // No separator is written between an empty key and a wrapped one, which loses the former
        if (key.isEmpty() && field.getValue().propertyNames().stream()
            .anyMatch(k -> k.contains(syntax.substring(1, 2)) || k.contains(syntax.substring(2)))) {
          return true;
        }
      }
    }
    for (JsonNode child : node) {
      if (hasUnrestorableKey(child, mongodb, syntax)) return true;
    }
    return false;
  }

}
