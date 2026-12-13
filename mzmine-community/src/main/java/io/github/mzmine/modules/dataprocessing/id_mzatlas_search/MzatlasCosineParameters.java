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
import io.github.mzmine.parameters.parametertypes.tolerances.MZToleranceParameter;

/**
 * MS2 cosine identity, and the parameters every algorithm shares: the minimum matched signals and
 * similarity, one pair for both data kinds, and the m/z tolerance.
 */
public class MzatlasCosineParameters extends SimpleParameterSet {

  /**
   * The MS2 default of the query signal filters: removes the residual precursor ±10, as in spectral
   * networking. Auto identity uses it for its MS2 queries.
   */
  static final SpectralSignalFilter MS2_SIGNAL_FILTER = SpectralSignalFilter.DEFAULT;

  /**
   * Cleans the MS2 query spectra (residual precursor, intensity crop), as in spectral networking.
   */
  public static final ParameterSetParameter<SignalFiltersParameters> signalFilters = new ParameterSetParameter<>(
      SignalFiltersParameters.NAME, SignalFiltersParameters.DESCRIPTION,
      ((SignalFiltersParameters) new SignalFiltersParameters().cloneParameterSet()).setValue(
          MS2_SIGNAL_FILTER));

  /**
   * Default of the minimum matched signals, 3, for both data kinds: against NIST26, MS/MS identity
   * at a 0.7 cosine found 5.4 points more correct top hits with 3 matched signals than with 4, at
   * 1.6 points less precision (mzatlas doc 10 step 10b.5); on NIST26 EI 3 to 8 made no difference
   * (mzatlas doc 10 §4).
   */
  static final int MIN_MATCHED_SIGNALS = 3;

  /**
   * Shared by all algorithms and both data kinds; mzatlas applies it in the engine.
   */
  public static final IntegerParameter minMatchedSignals = new IntegerParameter(
      "Minimum matched signals",
      "Minimum number of matched signals between the query and a library spectrum for a reported match.",
      MIN_MATCHED_SIGNALS, 1, null);

  /**
   * The similarity presets, the usual MS2 cosine thresholds; the default 0.7 is measured (mzatlas
   * doc 10 §4). GC-EI applies them to the match factor on the same 0-1 scale: on held-out NIST26
   * mainlib spectra (mzatlas doc 10 step 10d) precision was 0.70 at a match factor of 0.65 and 0.75
   * at 0.75, at recall@1 0.82 and 0.81.
   */
  static final double SIMILARITY_STRICT = 0.8, SIMILARITY_DEFAULT = 0.7, SIMILARITY_OPEN = 0.6;

  /**
   * Shared by all algorithms and both data kinds: what a match must reach, the cosine for MS2 and
   * the identity match factor for GC-EI, before the retention index ranking penalty (mzatlas doc 03
   * §3). mzatlas applies it in the engine.
   */
  public static final MzatlasThresholdParameter minSimilarity = MzatlasThresholdParameter.similarity(
      "Minimum similarity", """
          Minimum similarity (0-1) of a reported match: a preset or a manual value. MS2 matches \
          are scored by the cosine, GC-EI matches by the identity match factor (at nominal mass \
          the composite of the cosine and the agreement of neighboring signal ratios). With "Rank by \
          RI", a GC-EI match is compared before the RI penalty, which lowers only its rank and \
          the similarity shown.""",
      SIMILARITY_STRICT, SIMILARITY_DEFAULT, SIMILARITY_OPEN);

  /**
   * Shared by all algorithms, for the precursor m/z of MS2 queries and the fragment signals. Auto
   * resolves to {@code null}, the tolerances of the data, which depend on the data kind, the
   * resolution and each mzatlas database.
   */
  public static final MZToleranceOrAutoParameter mzTolerance = new MZToleranceOrAutoParameter(
      new MZToleranceParameter("m/z tolerance", """
          Tolerance to match the precursor m/z of MS2 queries and the fragment signals. Auto uses \
          the tolerances of the data: with imported libraries 0.01 Da or 20 ppm for the MS2 \
          precursor and fragments, and for GC-EI fragments 0.5 Da with nominal-mass data or \
          libraries and 0.01 Da otherwise; each mzatlas database uses its own. Custom uses this \
          tolerance for all of them. GC-EI queries have no precursor m/z.""", 0.005, 25),
      AutoOrCustomOption.AUTO);

  public MzatlasCosineParameters() {
    super(signalFilters, minMatchedSignals, minSimilarity, mzTolerance);
  }
}
