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

package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.BooleanParameter;
import io.github.mzmine.parameters.parametertypes.ComboParameter;
import io.github.mzmine.parameters.parametertypes.DoubleParameter;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.util.RIColumn;
import java.text.DecimalFormat;
import java.util.List;

/**
 * Retention index checks of GC-EI searches: rank library compounds by how well their RI fits the
 * row's RI, optionally remove those outside an RI window, and choose which library values count.
 * The window and a required library RI apply to all libraries; the RI penalty and predicted values
 * are mzatlas' (mzatlas doc 03 §2). The final sort by annotation quality also weighs the RI.
 */
public class RetentionIndexCheckParameters extends SimpleParameterSet {

  /**
   * Default RI window when it is turned on: ±20 removed up to one true hit in ten (mzatlas doc 05
   * §4, doc 03 §2).
   */
  public static final double DEFAULT_WINDOW = 50d;

  /**
   * The benchmarked RI penalty weight: on held-out NIST26 compounds and HREI-MSDB standards it
   * raised top-1 without removing true hits (mzatlas ml doc 04 §8).
   */
  public static final double DEFAULT_PENALTY_WEIGHT = 0.02;

  public static final ComboParameter<RIColumn> column = new ComboParameter<>("RI column class", """
      Stationary phase class of the GC column. Only library RI values of this class count. \
      SEMIPOLAR: semi-standard non-polar (DB-5 type), NONPOLAR: standard non-polar (DB-1 type), \
      POLAR: standard polar (wax type). NIST predicted values exist for SEMIPOLAR only, so on the \
      other classes only measured values count.""",
      List.of(RIColumn.SEMIPOLAR, RIColumn.NONPOLAR, RIColumn.POLAR), RIColumn.SEMIPOLAR);

  public static final BooleanParameter rankByRi = new BooleanParameter("Rank by RI", """
      Lower the rank and the shown similarity of library compounds whose RI disagrees with the \
      row's RI, without removing them. In a benchmark on NIST26 and HREI-MSDB compounds this put \
      the right compound first more often and removed no true hit.""", true);

  public static final OptionalParameter<DoubleParameter> window = new OptionalParameter<>(
      new DoubleParameter("Remove matches outside RI window", """
          Remove library compounds whose measured RI lies further than this (±) from the row's \
          RI. Only measured library values count; compounds without one stay unless a library RI \
          is required. Use ±50 or more: in a benchmark, a ±20 window removed up to one true hit \
          in ten.""", new DecimalFormat("0.#"), DEFAULT_WINDOW, 1d, null), false);

  public static final BooleanParameter usePredictedRi = new BooleanParameter(
      "Use predicted library RI", """
      Rank compounds without a measured RI by their predicted library RI (NIST AI-predicted and \
      estimated Kovats indices, semi-standard non-polar only). Applies to "Rank by RI" only: the \
      RI window and a required library RI count measured values alone.""", true);

  public static final BooleanParameter requireLibraryRi = new BooleanParameter(
      "Require a library RI", """
      Remove library compounds without a measured RI value of the column class. Off keeps them, \
      so a missing library RI never removes a match.""", false);

  public static final DoubleParameter penaltyWeight = new DoubleParameter("RI penalty weight", """
      How much a library RI that disagrees with the row's RI lowers a match's rank and shown \
      similarity with "Rank by RI": weight × max(0, z − 1), where z is the RI difference divided \
      by the SD of the library value (10.2 for measured values, the stored SD for predicted \
      ones). 0.02 ranked best in a benchmark on NIST26 and HREI-MSDB compounds; 0 turns ranking \
      off.""",
      new DecimalFormat("0.####"), DEFAULT_PENALTY_WEIGHT, 0d, null);

  public RetentionIndexCheckParameters() {
    super(column, rankByRi, penaltyWeight, window, usePredictedRi, requireLibraryRi);
  }
}
