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

import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SignalFiltersParameters;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralSignalFilter;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.IntegerParameter;
import io.github.mzmine.parameters.parametertypes.combowithinput.AutoOrCustomOption;
import io.github.mzmine.parameters.parametertypes.combowithinput.MZToleranceOrAutoParameter;
import io.github.mzmine.parameters.parametertypes.submodules.ParameterSetParameter;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.MZToleranceParameter;

/**
 * Parameters of MS2 cosine identity. Also defines the minimum matched signals, minimum similarity
 * and m/z tolerance that all algorithms share.
 */
public class MzatlasCosineParameters extends SimpleParameterSet {

  /**
   * Default MS2 signal filter, as in spectral networking. Removes the residual precursor. Also used
   * by Auto identity.
   */
  static final SpectralSignalFilter MS2_SIGNAL_FILTER = SpectralSignalFilter.DEFAULT;

  /** Signal filters of the MS2 query spectra, as in spectral networking. */
  public static final ParameterSetParameter<SignalFiltersParameters> signalFilters = new ParameterSetParameter<>(
      SignalFiltersParameters.NAME, SignalFiltersParameters.DESCRIPTION,
      ((SignalFiltersParameters) new SignalFiltersParameters().cloneParameterSet()).setValue(
          MS2_SIGNAL_FILTER));

  /** Default minimum matched signals for GC-EI and MS2, chosen in a benchmark on NIST libraries. */
  static final int MIN_MATCHED_SIGNALS = 3;

  /** Minimum matched signals, shared by all algorithms and both data kinds. */
  public static final IntegerParameter minMatchedSignals = new IntegerParameter(
      "Minimum matched signals",
      "Minimum number of matched signals between the query and a library spectrum for a reported match.",
      MIN_MATCHED_SIGNALS, 1, null);

  /**
   * Presets of the minimum similarity, the usual MS2 cosine thresholds. GC-EI uses them for the
   * match factor, which has the same 0-1 scale.
   */
  static final double SIMILARITY_STRICT = 0.8, SIMILARITY_DEFAULT = 0.7, SIMILARITY_OPEN = 0.6;

  /**
   * Minimum similarity, shared by all algorithms: the cosine for MS2 and the match factor for
   * GC-EI. Applied before the retention index penalty.
   */
  public static final MzatlasThresholdParameter minSimilarity = MzatlasThresholdParameter.similarity(
      "Minimum similarity", """
          Minimum similarity (0-1) of a reported match: a preset or a manual value. MS2 matches \
          are scored by the cosine, GC-EI matches by the identity match factor (at nominal mass \
          the composite of the cosine and the agreement of neighboring signal ratios). With "Rank by \
          RI", the RI penalty lowers only the rank of a GC-EI match, not its similarity.""",
      SIMILARITY_STRICT, SIMILARITY_DEFAULT, SIMILARITY_OPEN);

  /** Default custom m/z tolerance, used when Custom is selected instead of Auto. */
  static final MZTolerance DEFAULT_CUSTOM_MZ_TOLERANCE = new MZTolerance(0.01, 25);

  /**
   * m/z tolerance of the MS2 precursor and the fragment signals, shared by all algorithms. Auto
   * uses default tolerances that depend on the data kind, the resolution and the library.
   */
  public static final MZToleranceOrAutoParameter mzTolerance = new MZToleranceOrAutoParameter(
      new MZToleranceParameter("m/z tolerance", """
          Tolerance to match the precursor m/z of MS2 queries and the fragment signals. Auto uses \
          the tolerances of the data: with imported libraries 0.01 Da or 20 ppm for the MS2 \
          precursor and fragments, and for GC-EI fragments 0.5 Da with nominal-mass data or \
          libraries and 0.01 Da otherwise; each mzatlas database uses its own. Custom uses this \
          tolerance for all of them. GC-EI queries have no precursor m/z.""",
          DEFAULT_CUSTOM_MZ_TOLERANCE.getMzTolerance(),
          DEFAULT_CUSTOM_MZ_TOLERANCE.getPpmTolerance()), AutoOrCustomOption.AUTO);

  public MzatlasCosineParameters() {
    super(signalFilters, minMatchedSignals, minSimilarity, mzTolerance);
  }
}
