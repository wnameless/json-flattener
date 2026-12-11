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

/**
 * 
 * {@link FlattenMode} lists all acceptable modes of the {@link JsonFlattener}.
 * 
 * @author Wei-Ming Wu
 *
 */
public enum FlattenMode {

  /**
   * Flattens every object.
   */
  NORMAL,

  /**
   * Flattens every object except arrays.
   */
  KEEP_ARRAYS,

  /**
   * Flattens every object in the dot notation of MongoDB, which can address fields of nested
   * documents, ex: in an update.
   * <p>
   * An array index becomes a key part of its own, preceded by the separator instead of being
   * wrapped in brackets, ex: <code>{"a":[1,{"b":2}]}</code> flattens to
   * <code>{"a.0":1,"a.1.b":2}</code>. MongoDB rules apply to object keys as well:
   * <ul>
   * <li>A key containing the separator throws IllegalArgumentException, unless
   * {@link JsonFlattener#ignoreReservedCharacters()} is set.</li>
   * <li>An empty key is written as is, ex: <code>{"a":{"":1}}</code> flattens to
   * <code>{"a.":1}</code>.</li>
   * </ul>
   * A key containing the left or right bracket is still wrapped in brackets and double quotes, as
   * in {@link #NORMAL}.
   * <p>
   * Dot notation cannot tell an object key which looks like an array index from the index itself,
   * so {@link com.github.wnameless.json.unflattener.JsonUnflattener} restores such a key as an
   * array, ex: <code>{"a":{"1":2}}</code> flattens to <code>{"a.1":2}</code>, which unflattens to
   * <code>{"a":[null,2]}</code>.
   */
  MONGODB,

  /**
   * Flattens every object except arrays which contain only primitive types(strings, numbers,
   * booleans, and null).
   */
  KEEP_PRIMITIVE_ARRAYS;

}
