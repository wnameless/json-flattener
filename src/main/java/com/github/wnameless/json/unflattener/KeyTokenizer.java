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

/**
 * Splits a flattened key into its parts, one part at a time.
 * <p>
 * It returns exactly the parts that {@code Matcher#find} used to return for the regular expressions
 * below, where L, R and S stand for the left bracket, the right bracket and the separator:
 *
 * <pre>
 * array index:  L\s*\d+\s*R
 * complex key:  L\s*"[\s\S]*?"\s*R
 * plain key:    [^SLR]+                         (MONGODB: (?:(?!L\s*")[^S])++)
 * empty key:    none                            (MONGODB: ^(?=S) | (?&lt;=S)$ | (?&lt;=S)(?=S))
 * </pre>
 *
 * The alternatives are tried in this order at each position, and a position where none matches is
 * skipped. Matching a regular expression recursed in a way that overflowed the stack on some keys,
 * while this scans each key in a loop.
 * <p>
 * Like the regular expressions, it compares code points: a separator or bracket that is a lone
 * surrogate never matches half of a surrogate pair. {@code \s} is the ASCII whitespace
 * {@code [ \t\n\x0B\f\r]} and {@code \d} is {@code [0-9]}.
 */
final class KeyTokenizer {

  private final String key;
  private final boolean mongodb;
  private final char separator;
  private final char leftBracket;
  private final char rightBracket;

  private int searchFrom = 0;

  KeyTokenizer(String key, boolean mongodb, char separator, char leftBracket, char rightBracket) {
    this.key = key;
    this.mongodb = mongodb;
    this.separator = separator;
    this.leftBracket = leftBracket;
    this.rightBracket = rightBracket;
  }

  /**
   * Returns the next part of the key, or null when there is none left.
   */
  String next() {
    for (int i = searchFrom; i <= key.length(); i++) {
      int end = mongodb ? mongodbPartEnd(i) : normalPartEnd(i);
      if (end >= 0) {
        // As in Matcher#find, an empty part moves the search on by one position
        searchFrom = end == i ? end + 1 : end;
        return key.substring(i, end);
      }
    }
    searchFrom = key.length() + 1;
    return null;
  }

  private int normalPartEnd(int i) {
    int end = arrayIndexEnd(i);
    if (end < 0) end = complexKeyEnd(i);
    if (end < 0) end = plainKeyEnd(i);
    return end;
  }

  private int mongodbPartEnd(int i) {
    int end = complexKeyEnd(i);
    if (end >= 0) return end;

    end = mongodbPlainKeyEnd(i);
    if (end > i) return end;

    // An empty part at the start before a separator, between two separators, or at the end after
    // one. $ also matches before a final line terminator, but there the plain key above has already
    // matched the terminator, unless it is the separator, which makes this the same empty part.
    // A lookbehind reads the code point before i, so half of a surrogate pair is not a separator
    boolean separatorBefore = i > 0 && Character.codePointBefore(key, i) == separator;
    if (codePointIs(i, separator) ? i == 0 || separatorBefore
        : separatorBefore && i == key.length()) {
      return i;
    }
    return -1;
  }

  // L\s*\d+\s*R, backtracking into the digits when the right bracket is itself a digit
  private int arrayIndexEnd(int i) {
    if (!codePointIs(i, leftBracket)) return -1;
    int digitsStart = skipWhitespace(key, i + 1, key.length());
    int digitsEnd = skipDigits(key, digitsStart, key.length());
    if (digitsEnd == digitsStart) return -1;

    int bracket = skipWhitespace(key, digitsEnd, key.length());
    if (codePointIs(bracket, rightBracket)) return bracket + 1;
    for (int j = digitsEnd - 1; j > digitsStart; j--) {
      if (key.charAt(j) == rightBracket) return j + 1;
    }
    return -1;
  }

  // L\s*"[\s\S]*?"\s*R: the key ends at the first quote followed by the right bracket
  private int complexKeyEnd(int i) {
    if (!codePointIs(i, leftBracket)) return -1;
    int open = skipWhitespace(key, i + 1, key.length());
    if (open == key.length() || key.charAt(open) != '"') return -1;

    for (int quote = key.indexOf('"', open + 1); quote >= 0; quote = key.indexOf('"', quote + 1)) {
      int bracket = skipWhitespace(key, quote + 1, key.length());
      if (codePointIs(bracket, rightBracket)) return bracket + 1;
    }
    return -1;
  }

  // [^SLR]+
  private int plainKeyEnd(int i) {
    int j = i;
    while (j < key.length()) {
      int cp = key.codePointAt(j);
      if (cp == separator || cp == leftBracket || cp == rightBracket) break;
      j += Character.charCount(cp);
    }
    return j > i ? j : -1;
  }

  // (?:(?!L\s*")[^S])++
  private int mongodbPlainKeyEnd(int i) {
    int j = i;
    while (j < key.length()) {
      int cp = key.codePointAt(j);
      if (cp == separator || isComplexKeyStart(j)) break;
      j += Character.charCount(cp);
    }
    return j;
  }

  // L\s*"
  private boolean isComplexKeyStart(int i) {
    if (!codePointIs(i, leftBracket)) return false;
    int quote = skipWhitespace(key, i + 1, key.length());
    return quote < key.length() && key.charAt(quote) == '"';
  }

  private boolean codePointIs(int i, char c) {
    return i < key.length() && key.codePointAt(i) == c;
  }

  /**
   * Returns true if the whole part matches {@code L\s*\d+\s*R}.
   */
  static boolean isBracketedIndex(String part, char leftBracket, char rightBracket) {
    int last = part.length() - 1;
    if (last < 2 || part.charAt(0) != leftBracket || part.charAt(last) != rightBracket) {
      return false;
    }
    int digitsStart = skipWhitespace(part, 1, last);
    int digitsEnd = skipDigits(part, digitsStart, last);
    return digitsEnd > digitsStart && skipWhitespace(part, digitsEnd, last) == last;
  }

  /**
   * Returns true if the part is made of ASCII digits only, as {@code \d+} matches.
   */
  static boolean isNaturalNumber(String part) {
    return !part.isEmpty() && skipDigits(part, 0, part.length()) == part.length();
  }

  /**
   * Returns the text between the quotes if the whole part matches {@code L\s*"[\s\S]*?"\s*R}, or
   * the part itself otherwise.
   */
  static String unquoteComplexKey(String part, char leftBracket, char rightBracket) {
    int last = part.length() - 1;
    if (last < 3 || part.charAt(0) != leftBracket || part.charAt(last) != rightBracket) {
      return part;
    }
    int open = skipWhitespace(part, 1, last);
    int close = last - 1;
    while (close > open && isWhitespace(part.charAt(close))) close--;
    if (close <= open || part.charAt(open) != '"' || part.charAt(close) != '"') return part;
    return part.substring(open + 1, close);
  }

  /**
   * Returns the part without its brackets and whitespace, as {@code [LR\s]} removed them.
   */
  static String removeBracketsAndWhitespace(String part, char leftBracket, char rightBracket) {
    StringBuilder sb = new StringBuilder(part.length());
    for (int i = 0; i < part.length(); i++) {
      char c = part.charAt(i);
      if (c != leftBracket && c != rightBracket && !isWhitespace(c)) sb.append(c);
    }
    return sb.toString();
  }

  private static int skipWhitespace(String s, int from, int to) {
    int i = from;
    while (i < to && isWhitespace(s.charAt(i))) i++;
    return i;
  }

  private static int skipDigits(String s, int from, int to) {
    int i = from;
    while (i < to && s.charAt(i) >= '0' && s.charAt(i) <= '9') i++;
    return i;
  }

  // \s without the UNICODE_CHARACTER_CLASS flag
  private static boolean isWhitespace(char c) {
    return c == ' ' || c == '\t' || c == '\n' || c == '\u000B' || c == '\f' || c == '\r';
  }

}
