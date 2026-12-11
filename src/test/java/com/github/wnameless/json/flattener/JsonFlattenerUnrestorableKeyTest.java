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
package com.github.wnameless.json.flattener;

import static org.junit.jupiter.api.Assertions.*;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.github.wnameless.json.unflattener.JsonUnflattener;

// A key containing a double quote followed by the right bracket cannot be unflattened back, and
// JsonFlattener reports it through System.Logger, which logs to java.util.logging by default
public class JsonFlattenerUnrestorableKeyTest {

  // Held in a field: java.util.logging keeps only weak references to its loggers
  private final Logger logger = Logger.getLogger(JsonFlattener.class.getName());
  private final List<LogRecord> records = new ArrayList<>();
  private final Handler handler = new Handler() {
    @Override
    public void publish(LogRecord record) {
      records.add(record);
    }

    @Override
    public void flush() {}

    @Override
    public void close() {}
  };
  private boolean useParentHandlers;

  @BeforeEach
  public void captureLog() {
    useParentHandlers = logger.getUseParentHandlers();
    logger.setUseParentHandlers(false);
    logger.addHandler(handler);
  }

  @AfterEach
  public void releaseLog() {
    logger.removeHandler(handler);
    logger.setUseParentHandlers(useParentHandlers);
  }

  private List<String> warnings() {
    return records.stream().filter(r -> r.getLevel() == Level.WARNING).map(LogRecord::getMessage)
        .toList();
  }

  private static String warning(long count, String escapedKey) {
    return count + " flattened key(s) cannot be unflattened back: the key \"" + escapedKey
        + "\" contains a double quote followed by the right bracket, which ends its"
        + " bracket-quoted form early";
  }

  @Test
  public void testWarnsOnceWithTheNumberOfAffectedKeys() {
    String json = "{\"a\\\"].b\":{\"c\\\"].d\":1},\"e\":{\"f\\\" ].g\":{\"h\":2,\"i\":3}},"
        + "\"ok.key\":4,\"say \\\"hi\\\".x\":5}";
    JsonFlattener flattener = new JsonFlattener(json);

    String flattened = flattener.flatten();
    assertEquals("{\"[\\\"a\\\"].b\\\"][\\\"c\\\"].d\\\"]\":1,\"e[\\\"f\\\" ].g\\\"].h\":2,"
        + "\"e[\\\"f\\\" ].g\\\"].i\":3,\"[\\\"ok.key\\\"]\":4,\"[\\\"say \\\"hi\\\".x\\\"]\":5}",
        flattened);
    assertNotEquals(json, JsonUnflattener.unflatten(flattened));
    assertEquals(List.of(warning(3, "a\\\"].b")), warnings());

    // The result is cached, so it is not reported again
    flattener.flatten();
    flattener.flattenAsMap();
    assertEquals(1, warnings().size());
  }

  @Test
  public void testDoesNotWarnForKeysThatRoundTrip() {
    String json = "{\"say \\\"hi\\\".x\":1,\"a.b\\\"\":2,\"a.b\\\" \":3,\"a\\\"b\":4,"
        + "\"a\\\" .c\":5,\"\":6,\"[0]\":7}";
    String flattened = JsonFlattener.flatten(json);

    assertEquals(json, JsonUnflattener.unflatten(flattened));
    assertEquals(List.of(), warnings());
    assertEquals("1", JsonFlattener.flatten("1"));
    assertEquals(List.of(), warnings());
  }

  @Test
  public void testWarnsInEveryFlattenMode() {
    for (FlattenMode mode : FlattenMode.values()) {
      new JsonFlattener("{\"a\\\"]b\":1}").withFlattenMode(mode).flatten();
    }
    assertEquals(FlattenMode.values().length, warnings().size());
    assertEquals(warning(1, "a\\\"]b"), warnings().get(0));
  }

  @Test
  public void testWarnsOnceForKeysInsideKeptArrays() {
    new JsonFlattener("{\"x\":[{\"a\\\"]b\":1},{\"c\":{\"d\\\"]\":2}}]}")
        .withFlattenMode(FlattenMode.KEEP_ARRAYS).flatten();
    assertEquals(List.of(warning(2, "a\\\"]b")), warnings());
  }

  @Test
  public void testWarningFollowsTheConfiguredKeys() {
    // Only the configured right bracket ends the wrapping
    new JsonFlattener("{\"a\\\"].b\":1}").withLeftAndRightBrackets('(', ')').flatten();
    assertEquals(List.of(), warnings());
    new JsonFlattener("{\"a\\\"\\t).b\":1}").withLeftAndRightBrackets('(', ')').flatten();
    assertEquals(List.of(warning(1, "a\\\"\\t).b")), warnings());
    records.clear();

    // The key is checked as written, after the KeyTransformer
    new JsonFlattener("{\"x\":1}").withKeyTransformer(key -> key + "\"].y").flatten();
    assertEquals(List.of(warning(1, "x\\\"].y")), warnings());
    records.clear();

    // A key which is not wrapped cannot end its wrapping early
    new JsonFlattener("{\"a\\\"].b\":1}").ignoreReservedCharacters().flatten();
    assertEquals(List.of(), warnings());
  }

  @Test
  public void testWarningEscapesAndTruncatesTheKey() {
    String key = "x\n\u592A\"]" + "y".repeat(200);
    new JsonFlattener("{\"" + key.replace("\n", "\\n").replace("\"", "\\\"") + "\":1}").flatten();
    assertEquals(List.of(warning(1, "x\\n\\u592A\\\"]" + "y".repeat(95) + "...")), warnings());
  }

}
