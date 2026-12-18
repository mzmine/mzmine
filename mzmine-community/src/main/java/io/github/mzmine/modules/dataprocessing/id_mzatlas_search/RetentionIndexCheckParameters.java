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
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Retention index (RI) checks of GC-EI searches. Ranks library compounds by how well their RI fits
 * the row's RI and can remove those outside an RI window. The RI window and a required library RI
 * apply to all libraries, the RI penalty and predicted values only to mzatlas databases.
 */
public class RetentionIndexCheckParameters extends SimpleParameterSet {

  /** Default RI window (±) when the window is turned on. Smaller windows can remove true hits. */
  public static final double DEFAULT_WINDOW = 50d;

  /** Default RI penalty weight, chosen in a benchmark on NIST and HREI-MSDB compounds. */
  public static final double DEFAULT_PENALTY_WEIGHT = 0.02;

  public static final ComboParameter<RIColumn> column = new ComboParameter<>("RI column class", """
      Stationary phase class of the GC column. Only library RI values of this class count. \
      SEMIPOLAR: semi-standard non-polar (DB-5 type), NONPOLAR: standard non-polar (DB-1 type), \
      POLAR: standard polar (wax type). NIST predicted values exist for SEMIPOLAR only, so on the \
      other classes only measured values count.""",
      List.of(RIColumn.SEMIPOLAR, RIColumn.NONPOLAR, RIColumn.POLAR), RIColumn.SEMIPOLAR);

  public static final BooleanParameter rankByRi = new BooleanParameter("Rank by RI", """
      Rank library compounds lower in the mzatlas results when their RI disagrees with the row's \
      RI, without removing them. The similarity stays the same. mzmine sorts the matches by \
      annotation quality, which does not use this rank yet. In a benchmark on NIST26 and \
      HREI-MSDB compounds the engine rank put the right compound first more often and removed no \
      true hit.""", true);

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
      How much a library RI that disagrees with the row's RI lowers a match's rank with "Rank by \
      RI": weight × max(0, z − 1), where z is the RI difference divided \
      by the SD of the library value (10.2 for measured values, the stored SD for predicted \
      ones). 0.02 ranked best in a benchmark on NIST26 and HREI-MSDB compounds; 0 turns ranking \
      off.""",
      new DecimalFormat("0.####"), DEFAULT_PENALTY_WEIGHT, 0d, null);

  public RetentionIndexCheckParameters() {
    super(column, rankByRi, penaltyWeight, window, usePredictedRi, requireLibraryRi);
  }

  /**
   * Creates the parameters with every value set. A new parameter must be added here, so that all
   * callers set it.
   *
   * @param column           the GC column class of the library RI values
   * @param rankByRi         rank library compounds by their RI difference
   * @param penaltyWeight    the RI penalty weight of the ranking
   * @param window           the RI window (±) outside which matches are removed, or {@code null}
   *                         to remove no match by RI ({@value #DEFAULT_WINDOW} is kept as value)
   * @param usePredictedRi   rank compounds without a measured RI by their predicted RI
   * @param requireLibraryRi remove library compounds without a measured RI
   * @return the parameters
   */
  public static @NotNull RetentionIndexCheckParameters create(final @NotNull RIColumn column,
      final boolean rankByRi, final double penaltyWeight, final @Nullable Double window,
      final boolean usePredictedRi, final boolean requireLibraryRi) {
    final RetentionIndexCheckParameters param = (RetentionIndexCheckParameters) new RetentionIndexCheckParameters().cloneParameterSet();
    param.setParameter(RetentionIndexCheckParameters.column, column);
    param.setParameter(RetentionIndexCheckParameters.rankByRi, rankByRi);
    param.setParameter(RetentionIndexCheckParameters.penaltyWeight, penaltyWeight);
    param.setParameter(RetentionIndexCheckParameters.window, window != null,
        Objects.requireNonNullElse(window, DEFAULT_WINDOW));
    param.setParameter(RetentionIndexCheckParameters.usePredictedRi, usePredictedRi);
    param.setParameter(RetentionIndexCheckParameters.requireLibraryRi, requireLibraryRi);
    return param;
  }

  /**
   * Creates the parameters with the default values: rank by RI on the semi-standard non-polar
   * column class with predicted values, and remove no match. This is the same RI use as
   * {@link MzatlasRiSettings#DEFAULT}.
   *
   * @return the default parameters
   */
  public static @NotNull RetentionIndexCheckParameters createDefault() {
    return create(RIColumn.SEMIPOLAR, true, DEFAULT_PENALTY_WEIGHT, null, true, false);
  }
}
