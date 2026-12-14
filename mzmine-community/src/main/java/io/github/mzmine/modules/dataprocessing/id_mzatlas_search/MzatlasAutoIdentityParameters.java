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

/**
 * Auto identity: the shared parameters of {@link MzatlasCosineParameters}, one pair of thresholds
 * for both data kinds and the m/z tolerance. GC-EI pseudo-spectra are searched as GC-EI and
 * fragment scans as MS2, each with the default signal filters of its data kind
 * ({@link GcEiSignalFiltersParameters#GC_EI_SIGNAL_FILTER},
 * {@link MzatlasCosineParameters#MS2_SIGNAL_FILTER}) and GC-EI at the detected resolution. The
 * minimum similarity applies to the cosine of MS2 hits and to the match factor of GC-EI hits, both
 * on the same 0-1 scale.
 */
public class MzatlasAutoIdentityParameters extends SimpleParameterSet {

  public MzatlasAutoIdentityParameters() {
    super(MzatlasCosineParameters.minMatchedSignals.cloneParameter(),
        MzatlasCosineParameters.minSimilarity.cloneParameter(),
        MzatlasCosineParameters.mzTolerance.cloneParameter());
  }
}
