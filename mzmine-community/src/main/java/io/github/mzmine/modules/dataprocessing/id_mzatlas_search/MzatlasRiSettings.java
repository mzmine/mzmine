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
 * Retention index (RI) options of the spectral library search. They apply to GC-EI queries of rows
 * with an RI.
 *
 * @param column              the GC column class of the library RI values to use
 * @param penaltyWeight       the RI penalty weight to rank matches; 0 to not rank
 * @param window              the RI window (±) outside which matches are removed; 0 for no window
 * @param includePredicted    whether predicted library RI values are used
 * @param requireLibraryValue whether matches without a library RI are removed
 */
public record MzatlasRiSettings(@NotNull RIColumn column, double penaltyWeight, double window,
                         boolean includePredicted, boolean requireLibraryValue) {

  /**
   * Default without the advanced options: rank by RI on the semi-standard non-polar (DB-5) column
   * class, with predicted values. No matches are removed.
   */
  public static final MzatlasRiSettings DEFAULT = new MzatlasRiSettings(RIColumn.SEMIPOLAR,
      RetentionIndexCheckParameters.DEFAULT_PENALTY_WEIGHT, 0, true, false);

  /**
   * Reads the RI options from the search parameters.
   *
   * @param parameters the {@link UnifiedSpectralLibrarySearchParameters}
   * @return the settings, {@link #DEFAULT} without the advanced options, or {@code null} if the RI
   * is not used: the option is off or neither ranks nor removes matches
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
   * @return whether matches are ranked by RI
   */
  public boolean ranks() {
    return penaltyWeight > 0;
  }

  /**
   * @return whether matches are removed by the RI window or a missing library RI
   */
  boolean removesMatches() {
    return window > 0 || requireLibraryValue;
  }
}
