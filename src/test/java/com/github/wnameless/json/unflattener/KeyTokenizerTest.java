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
package com.github.wnameless.json.unflattener;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

public class KeyTokenizerTest {

  private static List<String> parts(String key, boolean mongodb, char separator, char left,
      char right) {
    List<String> parts = new ArrayList<>();
    KeyTokenizer tokenizer = new KeyTokenizer(key, mongodb, separator, left, right);
    for (String part = tokenizer.next(); part != null; part = tokenizer.next()) {
      parts.add(part);
    }
    assertNull(tokenizer.next());
    return parts;
  }

  private static List<String> normal(String key) {
    return parts(key, false, '.', '[', ']');
  }

  private static List<String> mongodb(String key) {
    return parts(key, true, '.', '[', ']');
  }

  @Test
  public void testNormalParts() {
    assertEquals(List.of("a", "b", "[0]", "[\"c.d\"]"), normal("a.b[0][\"c.d\"]"));
    assertEquals(List.of("[ 12 ]", "[ \" x \" ]"), normal("[ 12 ][ \" x \" ]"));
    assertEquals(List.of(), normal(""));
    assertEquals(List.of(), normal(".[]"));
    // Separators and stray brackets are skipped
    assertEquals(List.of("a", "b"), normal("a]b"));
    assertEquals(List.of("a", "b"), normal("..a..[b"));
    // A complex key ends at the first quote followed by the right bracket
    assertEquals(List.of("[\"a\"b\"]", "c"), normal("[\"a\"b\"]c"));
    assertEquals(List.of("[\"a\" ]", "b\"", "c"), normal("[\"a\" ]b\"].c"));
    // An unclosed complex key or index leaves its left bracket behind
    assertEquals(List.of("\"a"), normal("[\"a"));
    assertEquals(List.of("\""), normal("[\"]"));
    assertEquals(List.of("1"), normal("[1"));
    assertEquals(List.of("a"), normal("[a"));
    assertEquals(List.of(), normal("["));
    assertEquals(List.of(" "), normal("[ "));
  }

  @Test
  public void testNormalPartsWithDigitBrackets() {
    // \d+ backtracks so that a digit right bracket can close the index
    assertEquals(List.of("[125", "3"), parts("[1253", false, '.', '[', '5'));
    assertEquals(List.of("[12 5"), parts("[12 5", false, '.', '[', '5'));
    assertEquals(List.of("12"), parts("[12", false, '.', '[', '5'));
  }

  @Test
  public void testMongodbParts() {
    assertEquals(List.of("a", "0", "b"), mongodb("a.0.b"));
    assertEquals(List.of("a", "[\"b.c\"]", "d"), mongodb("a[\"b.c\"].d"));
    // Brackets that do not open a complex key are part of a plain key
    assertEquals(List.of("a[0]", "b]"), mongodb("a[0].b]"));
    assertEquals(List.of("a[b", "a["), mongodb("a[b.a["));
    assertEquals(List.of("a", "\"b"), mongodb("a[\"b"));
  }

  @Test
  public void testMongodbEmptyParts() {
    assertEquals(List.of(), mongodb(""));
    assertEquals(List.of("", ""), mongodb("."));
    assertEquals(List.of("", "a"), mongodb(".a"));
    assertEquals(List.of("a", ""), mongodb("a."));
    assertEquals(List.of("a", "", "b"), mongodb("a..b"));
    assertEquals(List.of("", "", ""), mongodb(".."));
    // No empty part between a separator and a complex key, closed or not
    assertEquals(List.of("a", "[\"b\"]"), mongodb("a.[\"b\"]"));
    assertEquals(List.of("a", "\"b"), mongodb("a.[\"b"));
  }

  @Test
  public void testSurrogatesAreComparedAsCodePoints() {
    String pair = "\uD83D\uDE00";
    assertEquals(List.of("a" + pair, "b"), normal("a" + pair + ".b"));
    // A lone surrogate separator never matches half of a surrogate pair
    assertEquals(List.of(pair, "", "b"), parts(pair + "\uDE00\uDE00b", true, '\uDE00', '[', ']'));
    assertEquals(List.of(pair + "a", "b"), parts(pair + "a\uD83Db", true, '\uD83D', '[', ']'));
    assertEquals(List.of(pair), parts("\uDE00" + pair, false, '\uDE00', '[', ']'));
  }

  @Test
  public void testIsBracketedIndex() {
    assertTrue(KeyTokenizer.isBracketedIndex("[0]", '[', ']'));
    assertTrue(KeyTokenizer.isBracketedIndex("[ \t\n\u000B\f\r12 \t\n\u000B\f\r]", '[', ']'));
    assertTrue(KeyTokenizer.isBracketedIndex("(1)", '(', ')'));
    assertFalse(KeyTokenizer.isBracketedIndex("[]", '[', ']'));
    assertFalse(KeyTokenizer.isBracketedIndex("[ ]", '[', ']'));
    assertFalse(KeyTokenizer.isBracketedIndex("a0]", '[', ']'));
    assertFalse(KeyTokenizer.isBracketedIndex("[0a", '[', ']'));
    assertFalse(KeyTokenizer.isBracketedIndex("[0a]", '[', ']'));
    assertFalse(KeyTokenizer.isBracketedIndex("[\u0663]", '[', ']'));
    assertFalse(KeyTokenizer.isBracketedIndex("[\u00A01]", '[', ']'));
  }

  @Test
  public void testIsNaturalNumber() {
    assertTrue(KeyTokenizer.isNaturalNumber("0"));
    assertTrue(KeyTokenizer.isNaturalNumber("0123456789"));
    assertFalse(KeyTokenizer.isNaturalNumber(""));
    assertFalse(KeyTokenizer.isNaturalNumber("1a"));
    assertFalse(KeyTokenizer.isNaturalNumber("/"));
    assertFalse(KeyTokenizer.isNaturalNumber("\u0663"));
  }

  @Test
  public void testUnquoteComplexKey() {
    assertEquals("a.b", KeyTokenizer.unquoteComplexKey("[\"a.b\"]", '[', ']'));
    assertEquals("", KeyTokenizer.unquoteComplexKey("[\"\"]", '[', ']'));
    assertEquals(" a\"b ", KeyTokenizer.unquoteComplexKey("[ \t\" a\"b \"\r\n]", '[', ']'));
    assertEquals("[\"]", KeyTokenizer.unquoteComplexKey("[\"]", '[', ']'));
    assertEquals("[ \"]", KeyTokenizer.unquoteComplexKey("[ \"]", '[', ']'));
    assertEquals("(\"a\"]", KeyTokenizer.unquoteComplexKey("(\"a\"]", '[', ']'));
    assertEquals("[\"a\")", KeyTokenizer.unquoteComplexKey("[\"a\")", '[', ']'));
    assertEquals("[a\"b\"]", KeyTokenizer.unquoteComplexKey("[a\"b\"]", '[', ']'));
    assertEquals("[\"a\"b]", KeyTokenizer.unquoteComplexKey("[\"a\"b]", '[', ']'));
    assertEquals("abc", KeyTokenizer.unquoteComplexKey("abc", '[', ']'));
  }

  @Test
  public void testRemoveBracketsAndWhitespace() {
    assertEquals("12", KeyTokenizer.removeBracketsAndWhitespace("[ 12 ]", '[', ']'));
    assertEquals("2", KeyTokenizer.removeBracketsAndWhitespace("1215", '1', '5'));
  }

  // The regular expressions of json-flattener 0.19.1, which KeyTokenizer replaces
  private static final class RegexOracle {

    private final boolean mongodb;
    private final String separator;
    private final String left;
    private final String right;

    RegexOracle(boolean mongodb, char separator, char left, char right) {
      this.mongodb = mongodb;
      this.separator = Pattern.quote(String.valueOf(separator));
      this.left = Pattern.quote(String.valueOf(left));
      this.right = Pattern.quote(String.valueOf(right));
    }

    String arrayIndex() {
      return left + "\\s*\\d+\\s*" + right;
    }

    String complexKey() {
      return left + "\\s*\"[\\s\\S]*?\"\\s*" + right;
    }

    Pattern keyPart() {
      if (mongodb) {
        return Pattern.compile(complexKey() + "|(?:(?!" + left + "\\s*\")[^" + separator + "])++"
            + "|^(?=" + separator + ")|(?<=" + separator + ")$|(?<=" + separator + ")(?="
            + separator + ")");
      }
      return Pattern
          .compile(arrayIndex() + "|" + complexKey() + "|[^" + separator + left + right + "]+");
    }

    List<String> describe(String key) {
      List<String> parts = new ArrayList<>();
      Matcher matcher = keyPart().matcher(key);
      while (matcher.find()) {
        String part = matcher.group();
        boolean index =
            part.matches(arrayIndex()) || (mongodb && Pattern.matches("\\d+", part));
        if (index) {
          parts.add("index " + part + " " + parseIndex(
              mongodb ? part : part.replaceAll("[" + left + right + "\\s]", "")));
        } else {
          String key2 = part;
          if (part.matches(complexKey())) {
            key2 = key2.replaceAll("^" + left + "\\s*\"", "");
            key2 = key2.replaceAll("\"\\s*" + right + "$", "");
          }
          parts.add("key " + part + " " + key2);
        }
      }
      return parts;
    }
  }

  private static String parseIndex(String digits) {
    try {
      return String.valueOf(Integer.valueOf(digits));
    } catch (NumberFormatException e) {
      return e.getMessage();
    }
  }

  private static List<String> describe(String key, boolean mongodb, char separator, char left,
      char right) {
    List<String> described = new ArrayList<>();
    for (String part : parts(key, mongodb, separator, left, right)) {
      boolean index = KeyTokenizer.isBracketedIndex(part, left, right)
          || (mongodb && KeyTokenizer.isNaturalNumber(part));
      if (index) {
        described.add("index " + part + " " + parseIndex(
            mongodb ? part : KeyTokenizer.removeBracketsAndWhitespace(part, left, right)));
      } else {
        described.add("key " + part + " " + KeyTokenizer.unquoteComplexKey(part, left, right));
      }
    }
    return described;
  }

  @Test
  public void testMatchesTheRegularExpressionsItReplaces() {
    char[][] configs = {{'.', '[', ']'}, {'/', '(', ')'}, {'5', '[', ']'}, {'.', '[', '5'},
        {'.', '7', '3'}, {'a', '^', '-'}, {'\\', '&', '^'}, {'\u2028', '\u0085', '\u2029'},
        {'\uDE00', '[', ']'}, {'.', '\uD83D', '\uDE00'}};
    Random random = new Random(20261211);
    for (char[] config : configs) {
      String[] alphabet = {String.valueOf(config[0]), String.valueOf(config[1]),
          String.valueOf(config[2]), "\"", " ", "\t", "\n", "\u000B", "\f", "\r", "\u00A0",
          "\u2028", "0", "7", "12", "99999999999", "\u0663", "a", "\uD83D\uDE00", "\uD83D",
          "\uDE00", config[1] + "\"x" + config[0] + "\"" + config[2]};
      for (boolean mongodb : new boolean[] {false, true}) {
        RegexOracle oracle = new RegexOracle(mongodb, config[0], config[1], config[2]);
        for (int n = 0; n < 2000; n++) {
          StringBuilder key = new StringBuilder();
          int length = random.nextInt(10);
          for (int i = 0; i < length; i++) {
            key.append(random.nextInt(10) < 4 ? alphabet[random.nextInt(4)]
                : alphabet[random.nextInt(alphabet.length)]);
          }
          String k = key.toString();
          assertEquals(oracle.describe(k), describe(k, mongodb, config[0], config[1], config[2]),
              () -> "mongodb=" + mongodb + " config=" + new String(config) + " key=" + k);
        }
      }
    }
  }

}
