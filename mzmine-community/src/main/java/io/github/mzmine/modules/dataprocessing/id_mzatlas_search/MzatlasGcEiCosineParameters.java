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
 * Parameters of GC-EI cosine identity. Adds the GC-EI resolution and signal filters without
 * precursor removal to the shared parameters of {@link MzatlasCosineParameters}. The minimum
 * similarity applies to the match factor (0-1 scale) and the m/z tolerance to the fragments only.
 */
public class MzatlasGcEiCosineParameters extends SimpleParameterSet {

  public static final ComboParameter<GcEiMassResolution> resolution = new ComboParameter<>(
      "GC-EI resolution", """
      Resolution of the GC-EI data. High-resolution data is matched at high resolution against \
      high-resolution libraries; nominal-mass libraries such as NIST EI are always matched at \
      nominal mass. Auto looks at the m/z precision of the GC-EI spectra.""",
      GcEiMassResolution.values(), GcEiMassResolution.AUTO);

  /** Signal filters of the GC-EI query spectra, with the same name as the MS2 signal filters. */
  public static final ParameterSetParameter<GcEiSignalFiltersParameters> signalFilters = new ParameterSetParameter<>(
      SignalFiltersParameters.NAME, SignalFiltersParameters.DESCRIPTION,
      GcEiSignalFiltersParameters.createDefault());

  public MzatlasGcEiCosineParameters() {
    super(resolution, signalFilters, MzatlasCosineParameters.minMatchedSignals.cloneParameter(),
        MzatlasCosineParameters.minSimilarity.cloneParameter(),
        MzatlasCosineParameters.mzTolerance.cloneParameter());
  }
}
