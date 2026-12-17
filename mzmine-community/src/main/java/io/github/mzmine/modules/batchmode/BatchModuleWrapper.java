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

package io.github.mzmine.modules.batchmode;

import io.github.mzmine.gui.framework.fx.TreeItemPredicate;
import io.github.mzmine.modules.MZmineModule;
import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/**
 * A simple wrapper providing the toString() method for adding modules to combo boxes in batch
 * mode.
 */
public class BatchModuleWrapper {

  private final MZmineModule module;

  public BatchModuleWrapper(MZmineModule module) {
    this.module = module;
  }

  public MZmineModule getModule() {
    return module;
  }

  /**
   * Searches module names and tags, or the display text for other nodes in the module tree.
   *
   * @param query search field text
   * @return the filter for the module tree
   */
  static @NotNull TreeItemPredicate<Object> createSearchPredicate(@NotNull final String query) {
    return TreeItemPredicate.createSubStringPredicate(query.split(" "),
        value -> value instanceof BatchModuleWrapper wrapper ? wrapper.getSearchText()
            : value.toString());
  }

  /**
   * @return module text searched in quick access and batch mode
   */
  private @NotNull String getSearchText() {
    final List<String> tags = module.getSearchTags();
    return tags.isEmpty() ? module.getName() : module.getName() + " " + String.join(" ", tags);
  }

  @Override
  public String toString() {
    return module.getName();
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof BatchModuleWrapper that)) {
      return false;
    }
    return getModule().equals(that.getModule());
  }

  @Override
  public int hashCode() {
    return Objects.hash(getModule());
  }
}
