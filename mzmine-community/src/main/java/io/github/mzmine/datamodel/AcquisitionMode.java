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

package io.github.mzmine.datamodel;

import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import io.github.mzmine.modules.dataprocessing.filter_diams2.auto.AcquisitionModeClassifier;
import org.jetbrains.annotations.NotNull;

/**
 * MS2 acquisition mode of a raw data file as classified by {@link AcquisitionModeClassifier}
 */
public enum AcquisitionMode implements UniqueIdSupplier {
  /**
   * No isolation windows repeating every cycle, e.g., DDA or MS1 only
   */
  DDA_OR_MS1_ONLY,
  /**
   * Fixed isolation windows repeating every cycle, e.g., SWATH or diaPASEF
   */
  DIA,
  /**
   * Targeted precursors, only narrow isolation windows (below 5 Da) repeating every cycle
   */
  PRM,
  /**
   * SCIEX ZT Scan DIA, many contiguous isolation windows sliding over the m/z range every cycle
   */
  ZTSCAN,
  /**
   * Many contiguous narrow isolation windows sliding over the m/z range every cycle by other
   * vendors, e.g., Waters SONAR
   */
  NARROW_WINDOW_DIA;

  @Override
  public @NotNull String getUniqueID() {
    // saved in projects, never change
    return switch (this) {
      case DDA_OR_MS1_ONLY -> "dda_or_ms1_only";
      case DIA -> "dia";
      case PRM -> "prm";
      case ZTSCAN -> "ztscan";
      case NARROW_WINDOW_DIA -> "narrow_window_dia";
    };
  }

  @Override
  public String toString() {
    return switch (this) {
      case DDA_OR_MS1_ONLY -> "DDA or MS1 only";
      case DIA -> "DIA";
      case PRM -> "PRM";
      case ZTSCAN -> "ZT Scan DIA";
      case NARROW_WINDOW_DIA -> "Narrow window DIA";
    };
  }
}
