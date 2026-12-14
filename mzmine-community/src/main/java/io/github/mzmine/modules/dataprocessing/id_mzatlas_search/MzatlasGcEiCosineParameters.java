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
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.ComboParameter;
import io.github.mzmine.parameters.parametertypes.submodules.ParameterSetParameter;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.GcEiMassResolution;

/**
 * GC-EI cosine identity: the resolution of the data, signal filters without a precursor removal,
 * and the shared parameters of {@link MzatlasCosineParameters}: the minimum matched signals, the
 * minimum similarity, which GC-EI applies to the identity match factor (NIST's MF on the cosine's
 * 0-1 scale, which separates right from wrong GC-EI top hits better than the cosine, mzatlas doc
 * 10 §4), and the m/z tolerance, here for the fragments only. Queries have no precursor m/z.
 * Imported libraries are matched with the same match factor (mzmine's mzatlas GC-EI identity
 * function).
 */
public class MzatlasGcEiCosineParameters extends SimpleParameterSet {

  public static final ComboParameter<GcEiMassResolution> resolution = new ComboParameter<>(
      "GC-EI resolution", """
      Resolution of the GC-EI data. High-resolution data is matched at high resolution against \
      high-resolution libraries; nominal-mass libraries such as NIST EI are always matched at \
      nominal mass. Detect looks at the m/z precision of the GC-EI spectra.""",
      GcEiMassResolution.values(), GcEiMassResolution.DETECT);

  /**
   * Cleans the GC-EI query spectra (intensity crop); named as the MS2 signal filters.
   */
  public static final ParameterSetParameter<GcEiSignalFiltersParameters> signalFilters = new ParameterSetParameter<>(
      SignalFiltersParameters.NAME, SignalFiltersParameters.DESCRIPTION,
      GcEiSignalFiltersParameters.createDefault());

  public MzatlasGcEiCosineParameters() {
    super(resolution, signalFilters, MzatlasCosineParameters.minMatchedSignals.cloneParameter(),
        MzatlasCosineParameters.minSimilarity.cloneParameter(),
        MzatlasCosineParameters.mzTolerance.cloneParameter());
  }
}
