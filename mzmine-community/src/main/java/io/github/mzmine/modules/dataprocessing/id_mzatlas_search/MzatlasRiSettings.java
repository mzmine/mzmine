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

import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.util.RIColumn;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The retention index options of one mzatlas search as the engine takes them (mzatlas doc 05 §4,
 * doc 03 §2): each GC-EI identity query of a row with an RI carries one RI filter of these
 * options.
 *
 * @param column              the column class whose library values count
 * @param penaltyWeight       the RI ranking penalty weight; 0 = no ranking
 * @param window              the RI window (±) outside which matches are removed; 0 = no window
 * @param includePredicted    whether predicted library values count
 * @param requireLibraryValue whether library compounds without a counted value are removed
 */
public record MzatlasRiSettings(@NotNull RIColumn column, double penaltyWeight, double window,
                         boolean includePredicted, boolean requireLibraryValue) {

  /**
   * The RI evidence without the advanced options: rank by RI with the benchmarked weight on the
   * DB-5 column class, predicted values included, nothing removed.
   */
  public static final MzatlasRiSettings DEFAULT = new MzatlasRiSettings(RIColumn.SEMIPOLAR,
      RetentionIndexCheckParameters.DEFAULT_PENALTY_WEIGHT, 0, true, false);

  /**
   * The RI options of the search parameters.
   *
   * @param parameters the {@link UnifiedSpectralLibrarySearchParameters}
   * @return the settings ({@link #DEFAULT} without the advanced options), or {@code null} if the
   * search uses no RI evidence: the option is off, or it neither ranks nor removes matches (the
   * engine rejects such a filter)
   */
  public static @Nullable MzatlasRiSettings fromParameters(@NotNull final ParameterSet parameters) {
    if (!parameters.getValue(UnifiedSpectralLibrarySearchParameters.advanced)) {
      return DEFAULT;
    }
    final ParameterSet advanced = parameters.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchParameters.advanced);
    if (!advanced.getValue(UnifiedSpectralLibrarySearchAdvancedParameters.retentionIndex)) {
      return null;
    }
    final ParameterSet ri = advanced.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchAdvancedParameters.retentionIndex);
    final double penaltyWeight = ri.getValue(RetentionIndexCheckParameters.rankByRi) ? ri.getValue(
        RetentionIndexCheckParameters.penaltyWeight) : 0;
    final Double window = ri.getEmbeddedParameterValueIfSelectedOrElse(
        RetentionIndexCheckParameters.window, null);
    final MzatlasRiSettings settings = new MzatlasRiSettings(
        ri.getValue(RetentionIndexCheckParameters.column), penaltyWeight,
        window == null ? 0 : window, ri.getValue(RetentionIndexCheckParameters.usePredictedRi),
        ri.getValue(RetentionIndexCheckParameters.requireLibraryRi));
    return settings.ranks() || settings.removesMatches() ? settings : null;
  }

  /**
   * @return whether the engine re-ranks matches by RI
   */
  public boolean ranks() {
    return penaltyWeight > 0;
  }

  /**
   * @return whether the engine removes matches by RI: a window or a required library value
   */
  boolean removesMatches() {
    return window > 0 || requireLibraryValue;
  }
}
