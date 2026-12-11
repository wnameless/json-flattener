/*
 *
 * Copyright 2016 Wei-Ming Wu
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

import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.commons.text.translate.CharSequenceTranslator;
import com.github.wnameless.json.base.JsonPrinter;

/**
 * {@link JsonifyLinkedHashMap} is simple a LinkedHashMap but with an override jsonify toString
 * method.
 * 
 * @author Wei-Ming Wu
 *
 * @param <K> the type of keys
 * @param <V> the type of values
 */
public class JsonifyLinkedHashMap<K, V> extends LinkedHashMap<K, V> {

  private static final long serialVersionUID = 1L;

  /**
   * The translator escaping every string of this map, nested values included, when it is written as
   * JSON.
   */
  private CharSequenceTranslator translator =
      StringEscapePolicy.DEFAULT.getCharSequenceTranslator();

  /**
   * Creates an empty {@link JsonifyLinkedHashMap}.
   */
  public JsonifyLinkedHashMap() {}

  /**
   * Creates a {@link JsonifyLinkedHashMap} holding the mappings of the given map, in its iteration order.
   * 
   * @param map a {@link Map}
   */
  public JsonifyLinkedHashMap(Map<K, V> map) {
    super(map);
  }

  /**
   * Sets the translator escaping strings when this map is written as JSON, ex: the
   * {@link CharSequenceTranslatorFactory#getCharSequenceTranslator()} of a
   * {@link StringEscapePolicy}. It applies to nested values as well.
   * 
   * @param translator a {@link CharSequenceTranslator}
   */
  public void setTranslator(CharSequenceTranslator translator) {
    this.translator = translator;
  }

  /**
   * Returns the JSON of this map in the given {@link PrintMode}.
   * 
   * @param printMode a {@link PrintMode}
   * @return a JSON string
   */
  public String toString(PrintMode printMode) {
    switch (printMode) {
      case PRETTY:
        return JsonPrinter.prettyPrint(toString());
      default:
        return toString();
    }
  }

  @Override
  public String toString() {
    return JsonifyWriter.jsonify(this, translator);
  }

}
