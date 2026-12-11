/*
 * Copyright (c) 2004-2025 The mzmine Development Team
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

package io.github.mzmine.modules;

import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import io.github.mzmine.parameters.ParameterSet;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * This interface represents any component of MZmine that has a ParameterSet, and therefore can
 * store its settings.
 */
public interface MZmineModule extends UniqueIdSupplier {

  /**
   * Returns module name
   *
   * @return Module name
   */
  @NotNull
  public String getName();

  /**
   * Supplies additional keywords and alternative names for module search.
   *
   * @return search tags, or an empty list when the module has no tags
   */
  default @NotNull List<@NotNull String> getSearchTags() {
    return List.of();
  }

  /**
   * Unique ID is used for loading and saving module-related information. This ID should never
   * change.
   *
   * @return a unique ID that should never change
   */
  @NotNull
  default String getUniqueID() {
    return getClass().getSimpleName();
  }

  /**
   * Returns module's parameter class. If the module has no parameters, it can return null. The
   * returned class must provide a public constructor without parameters.
   */
  public @Nullable Class<? extends ParameterSet> getParameterSetClass();

}
