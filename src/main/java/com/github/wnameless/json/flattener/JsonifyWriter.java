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

import java.util.Collection;
import java.util.Map;
import org.apache.commons.text.translate.CharSequenceTranslator;

/**
 * Writes the JSON of {@link JsonifyLinkedHashMap} and {@link JsonifyArrayList}. A whole value,
 * nested collections and maps included, goes into one {@link StringBuilder} with one translator, so
 * the escape policy applies at every level.
 */
final class JsonifyWriter {

  private final StringBuilder sb = new StringBuilder();
  private final CharSequenceTranslator translator;

  private JsonifyWriter(CharSequenceTranslator translator) {
    this.translator = translator;
  }

  static String jsonify(Object value, CharSequenceTranslator translator) {
    JsonifyWriter writer = new JsonifyWriter(translator);
    writer.writeValue(value);
    return writer.sb.toString();
  }

  // JSON has no literal for a non-finite number, so it is written as a string, as Jackson does
  static String jsonifyScalar(Object value) {
    boolean nonFinite = (value instanceof Double d && !Double.isFinite(d))
        || (value instanceof Float f && !Float.isFinite(f));
    return nonFinite ? "\"" + value + "\"" : String.valueOf(value);
  }

  private void writeValue(Object value) {
    if (value instanceof String) {
      writeString((String) value);
    } else if (value instanceof Collection) {
      sb.append('[');
      boolean first = true;
      for (Object e : (Collection<?>) value) {
        if (!first) sb.append(',');
        first = false;
        writeValue(e);
      }
      sb.append(']');
    } else if (value instanceof Map) {
      sb.append('{');
      boolean first = true;
      for (Map.Entry<?, ?> mem : ((Map<?, ?>) value).entrySet()) {
        if (!first) sb.append(',');
        first = false;
        writeString((String) mem.getKey());
        sb.append(':');
        writeValue(mem.getValue());
      }
      sb.append('}');
    } else {
      sb.append(jsonifyScalar(value));
    }
  }

  private void writeString(String str) {
    sb.append('"');
    sb.append(translator.translate(str));
    sb.append('"');
  }

}
