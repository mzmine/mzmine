/*
 * Copyright (c) 2004-2026 The mzmine Development Team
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

package io.github.mzmine.modules.visualization.molstructure;

import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import org.jetbrains.annotations.NotNull;
import org.openscience.cdk.renderer.generators.standard.StandardGenerator.HighlightStyle;

/**
 * How a substructure, e.g., the fragment that explains a signal, is highlighted in its parent
 * structure.
 */
public enum SubstructureHighlight implements UniqueIdSupplier {
  /**
   * Draws the lost part in grey, the substructure keeps the regular atom and bond colors.
   */
  GREY_OUT_LOSSES,
  /**
   * Draws an outer glow around the substructure.
   */
  HIGHLIGHT_REMAINING;

  /**
   * @return the default highlight
   */
  public static @NotNull SubstructureHighlight getDefault() {
    return GREY_OUT_LOSSES;
  }

  /**
   * @return the CDK highlight style that draws the highlight colors set by
   * {@link StructureHighlights}
   */
  public @NotNull HighlightStyle highlightStyle() {
    return switch (this) {
      case GREY_OUT_LOSSES -> HighlightStyle.Colored;
      case HIGHLIGHT_REMAINING -> HighlightStyle.OuterGlow;
    };
  }

  @Override
  public @NotNull String getUniqueID() {
    return switch (this) {
      case GREY_OUT_LOSSES -> "GREY_OUT_LOSSES";
      case HIGHLIGHT_REMAINING -> "HIGHLIGHT_REMAINING";
    };
  }

  @Override
  public String toString() {
    return switch (this) {
      case GREY_OUT_LOSSES -> "Grey out losses";
      case HIGHLIGHT_REMAINING -> "Highlight remaining";
    };
  }
}
