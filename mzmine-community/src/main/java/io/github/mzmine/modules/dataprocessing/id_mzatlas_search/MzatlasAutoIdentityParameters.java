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
import io.github.mzmine.parameters.parametertypes.combowithinput.MZToleranceOrAuto;
import org.jetbrains.annotations.NotNull;

/**
 * Parameters of Auto identity, which searches GC-EI pseudo-spectra and MS1 scans as GC-EI and
 * fragment scans as MS2. Uses the default signal filter of each data kind and the Auto GC-EI
 * resolution. The minimum similarity applies to the cosine for MS2 and to the match factor for
 * GC-EI.
 */
public class MzatlasAutoIdentityParameters extends SimpleParameterSet {

  public MzatlasAutoIdentityParameters() {
    super(MzatlasCosineParameters.minMatchedSignals.cloneParameter(),
        MzatlasCosineParameters.minSimilarity.cloneParameter(),
        MzatlasCosineParameters.mzTolerance.cloneParameter());
  }

  /**
   * Creates the parameters with every value set. A new parameter must be added here, so that all
   * callers set it.
   *
   * @param minMatchedSignals the minimum number of matched signals
   * @param minSimilarity     the minimum similarity, a preset or a manual value, e.g.,
   *                          {@link MzatlasThresholdParameter#preset(MzatlasThresholdParameter.Level)}
   * @param mzTolerance       Auto, or a custom m/z tolerance of the precursor and the fragments
   * @return the parameters
   */
  public static @NotNull MzatlasAutoIdentityParameters create(final int minMatchedSignals,
      final @NotNull MzatlasThresholdParameter.Value minSimilarity,
      final @NotNull MZToleranceOrAuto mzTolerance) {
    final MzatlasAutoIdentityParameters param = (MzatlasAutoIdentityParameters) new MzatlasAutoIdentityParameters().cloneParameterSet();
    param.setParameter(MzatlasCosineParameters.minMatchedSignals, minMatchedSignals);
    param.setParameter(MzatlasCosineParameters.minSimilarity, minSimilarity);
    param.setParameter(MzatlasCosineParameters.mzTolerance, mzTolerance);
    return param;
  }

  /**
   * Creates the parameters with the default values: the default minimum matched signals and
   * similarity, and the Auto m/z tolerance.
   *
   * @return the default parameters
   */
  public static @NotNull MzatlasAutoIdentityParameters createDefault() {
    return create(MzatlasCosineParameters.MIN_MATCHED_SIGNALS,
        new MzatlasThresholdParameter.Value(MzatlasCosineParameters.minSimilarity.option(
            MzatlasThresholdParameter.Level.DEFAULT), MzatlasCosineParameters.SIMILARITY_DEFAULT),
        MZToleranceOrAuto.auto(MzatlasCosineParameters.DEFAULT_CUSTOM_MZ_TOLERANCE));
  }
}
