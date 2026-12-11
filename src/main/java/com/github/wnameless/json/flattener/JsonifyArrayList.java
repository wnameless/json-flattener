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

import java.util.ArrayList;
import java.util.Collection;
import org.apache.commons.text.translate.CharSequenceTranslator;
import com.github.wnameless.json.base.JsonPrinter;

/**
 * {@link JsonifyArrayList} is simply a ArrayList but with an override jsonify toString method.
 * 
 * @author Wei-Ming Wu
 * 
 * @param <E> the type of elements
 */
public class JsonifyArrayList<E> extends ArrayList<E> {

  private static final long serialVersionUID = 1L;

  /**
   * The translator escaping every string of this list, nested values included, when it is written as
   * JSON.
   */
  private CharSequenceTranslator translator =
      StringEscapePolicy.DEFAULT.getCharSequenceTranslator();

  /**
   * Creates an empty {@link JsonifyArrayList}.
   */
  public JsonifyArrayList() {}

  /**
   * Creates a {@link JsonifyArrayList} holding the elements of the given collection, in its iteration order.
   * 
   * @param coll a {@link Collection}
   */
  public JsonifyArrayList(Collection<E> coll) {
    super(coll);
  }

  /**
   * Sets the translator escaping strings when this list is written as JSON, ex: the
   * {@link CharSequenceTranslatorFactory#getCharSequenceTranslator()} of a
   * {@link StringEscapePolicy}. It applies to nested values as well.
   * 
   * @param translator a {@link CharSequenceTranslator}
   */
  public void setTranslator(CharSequenceTranslator translator) {
    this.translator = translator;
  }

  /**
   * Returns the JSON of this list in the given {@link PrintMode}.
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
