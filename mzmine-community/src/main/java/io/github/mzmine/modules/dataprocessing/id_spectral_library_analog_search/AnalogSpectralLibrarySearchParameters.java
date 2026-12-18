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

package io.github.mzmine.modules.dataprocessing.id_spectral_library_analog_search;

import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralNetworkingOptions;
import io.github.mzmine.parameters.impl.IonMobilitySupport;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelection;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelectionParameter;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnumComboParameter;
import org.jetbrains.annotations.NotNull;

/**
 * Parameters for the analog spectral library search. Offers the four spectral networking
 * similarities ({@link SpectralNetworkingOptions}) as {@link AnalogSearchAlgorithm}s, under the
 * same names, stable ids and nested parameters, so the thresholds, tolerances and scan-merge
 * selection stay consistent with networking and batches saved before load unchanged. Modified
 * cosine and the cosine without precursor add the mzatlas databases (mzmine pro) to their
 * parameters.
 */
public class AnalogSpectralLibrarySearchParameters extends SimpleParameterSet {

  static final String ONLINE_HELP_URL = "https://mzmine.github.io/mzmine_documentation/module_docs/id_spectral_library_analog_search/analog-spectral-library-search.html";

  public static final FeatureListsParameter featureLists = new FeatureListsParameter();

  /**
   * The spectral libraries imported into mzmine. Not required: the task fails only if neither
   * libraries nor mzatlas databases can be searched.
   */
  public static final SpectralLibrarySelectionParameter libraries = new SpectralLibrarySelectionParameter(
      false, new SpectralLibrarySelection());

  public static final ModuleOptionsEnumComboParameter<AnalogSearchAlgorithm> algorithm = new ModuleOptionsEnumComboParameter<>(
      "Algorithm", """
      Similarity algorithm. PyTorch models (MS2Deepscore, DREAMS) score embedding similarity; the \
      cosine fallback is also computed for visualization when an ML score passes the threshold. \
      With mzatlas databases selected (mzmine pro), modified cosine also runs the mzatlas MS2 \
      analog search and the cosine without precursor the mzatlas GC-EI similarity search, with \
      the same thresholds.""", AnalogSearchAlgorithm.MODIFIED_COSINE);

  public AnalogSpectralLibrarySearchParameters() {
    super(ONLINE_HELP_URL, featureLists, libraries, algorithm);
  }

  @NotNull
  @Override
  public IonMobilitySupport getIonMobilitySupport() {
    return IonMobilitySupport.SUPPORTED;
  }

}
