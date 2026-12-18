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

package io.github.mzmine.datamodel.features.annotationpriority;

import org.jetbrains.annotations.NotNull;

/**
 * https://doi.org/10.1007/s11306-007-0082-2
 */
public enum MsiAnnotationLevel {

  LEVEL_1(1), LEVEL_2(2), LEVEL_3(3), LEVEL_4(4);

  private final static String LABEL = "MSI (Sumner et. al.) level";
  private final int numberLevel;

  MsiAnnotationLevel(int numberLevel) {
    this.numberLevel = numberLevel;
  }

  public int numberLevel() {
    return numberLevel;
  }

  @Override
  public String toString() {
    return LABEL + " " + numberLevel;
  }

  @NotNull
  public String getLabel() {
    return LABEL;
  }

  /**
   * @return short description of the level after Sumner et al. 2007
   */
  public @NotNull String description() {
    return switch (this) {
      case LEVEL_1 -> "Identified compound - 2 orthogonal methods";
      case LEVEL_2 -> "Putatively annotated compound - Spectral similarity";
      case LEVEL_3 -> "Putatively characterized compound classes";
      case LEVEL_4 -> "Unknown compounds";
    };
  }
}