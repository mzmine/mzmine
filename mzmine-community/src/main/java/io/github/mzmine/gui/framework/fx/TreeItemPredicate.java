/*
 * Copyright (c) 2004-2022 The MZmine Development Team
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 */

package io.github.mzmine.gui.framework.fx;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;
import javafx.scene.control.TreeItem;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Used in {@link FilterableTreeItem}
 *
 * @param <T> the value type within the treeitem
 */
public interface TreeItemPredicate<T> {

  /**
   * Creates a TreeItemPredicate
   *
   * @param predicate
   * @param <T>       value type within treeitem
   * @return a filter
   */
  static <T> TreeItemPredicate<T> create(Predicate<T> predicate) {
    return (parent, value) -> predicate.test(value);
  }

  /**
   * Creates a TreeItemPredicate that matches a sub string within the name of the tree items
   *
   * @param subStr a sub string to match. will be stripped and toLower for matching
   * @return a sub string filter
   */
  static TreeItemPredicate<Object> createSubStringPredicate(final String subStr) {
    final String cleanSub = subStr.strip().toLowerCase();
    return create(name -> subStr.isBlank() || name.toString().toLowerCase().contains(cleanSub));
  }

  /**
   * Creates a TreeItemPredicate that matches a sub string within the name of the tree items
   *
   * @param subStrs a list of sub strings to match. will be stripped and toLower for matching
   * @return a sub string filter
   */
  static @NotNull TreeItemPredicate<Object> createSubStringPredicate(
      @Nullable final String[] subStrs) {
    return createSubStringPredicate(subStrs, Object::toString);
  }

  /**
   * Creates a tree filter that matches all search terms against the text supplied for an item.
   *
   * @param subStrs query terms to match as case-insensitive substrings
   * @param searchText supplies the text to search for each item
   * @param <T> value type within the tree item
   * @return a filter that matches every term in the item's search text
   */
  static <T> @NotNull TreeItemPredicate<T> createSubStringPredicate(
      @Nullable final String[] subStrs, @NotNull final Function<T, String> searchText) {
    final boolean noFilter =
        subStrs == null || subStrs.length == 0 || Arrays.stream(subStrs).allMatch(String::isBlank);
    if (noFilter) {
      return create(value -> true);
    }
    final String[] cleanStrs = Arrays.stream(subStrs).map(String::strip)
        .map(term -> term.toLowerCase(Locale.ROOT)).toArray(String[]::new);
    return create(value -> {
      final String text = searchText.apply(value).toLowerCase(Locale.ROOT);
      return Arrays.stream(cleanStrs).allMatch(text::contains);
    });
  }

  /**
   * The actual test if a tree item conforms with this predicate
   *
   * @param parent     the parent treeitem
   * @param childValue the value in within the child treeitem
   * @return true if match
   */
  boolean test(TreeItem<T> parent, T childValue);

}
