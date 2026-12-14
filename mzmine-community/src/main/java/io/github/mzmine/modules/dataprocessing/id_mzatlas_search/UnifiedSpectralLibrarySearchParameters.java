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

import static io.github.mzmine.javafx.components.factories.FxTexts.boldText;
import static io.github.mzmine.javafx.components.factories.FxTexts.colored;
import static io.github.mzmine.javafx.components.factories.FxTexts.hyperlinkText;
import static io.github.mzmine.javafx.components.factories.FxTexts.text;

import io.github.mzmine.javafx.components.factories.FxTextFlows;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.modules.dataprocessing.filter_scan_merge_select.SpectraMergeSelectParameter;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.AdvancedParametersParameter;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelection;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelectionParameter;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnumComboParameter;
import java.util.Collection;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import org.jetbrains.annotations.Nullable;

/**
 * Parameters of the spectral library search: which imported libraries ({@link #libraries}) and
 * mzatlas databases ({@link #databases}) to search, the algorithm with its thresholds, the query
 * scans, and optional retention index, retention time and CCS checks.
 */
public class UnifiedSpectralLibrarySearchParameters extends SimpleParameterSet {

  public static final FeatureListsParameter featureLists = new FeatureListsParameter();

  /**
   * The mzatlas databases: all, groups or ids; each query uses those of its data kind. Off searches
   * the imported libraries only.
   */
  public static final OptionalParameter<MzatlasDatabaseSelectionParameter> databases =
      new OptionalParameter<>(new MzatlasDatabaseSelectionParameter(), true);

  /** The spectral libraries imported into mzmine; none is fine. */
  public static final SpectralLibrarySelectionParameter libraries = new SpectralLibrarySelectionParameter(
      false, new SpectralLibrarySelection());

  /** Selects and merges the fragment scans of each row into its query spectra. */
  public static final SpectraMergeSelectParameter spectraMergeSelect = SpectraMergeSelectParameter.createSpectraLibrarySearchDefaultNoMSn();

  public static final ModuleOptionsEnumComboParameter<MzatlasMatchingAlgorithm> algorithm = new ModuleOptionsEnumComboParameter<>(
      "Algorithm", """
      The data kind and its thresholds. Auto searches GC-EI pseudo-spectra as GC-EI and \
      fragment scans as MS2; GC-EI and MS2 restrict the search to one kind.""",
      MzatlasMatchingAlgorithm.AUTO_IDENTITY);

  /**
   * Retention index, retention time, and CCS checks; off ranks GC-EI matches by RI with the
   * defaults.
   */
  public static final AdvancedParametersParameter<UnifiedSpectralLibrarySearchAdvancedParameters> advanced = new AdvancedParametersParameter<>(
      new UnifiedSpectralLibrarySearchAdvancedParameters());

  public UnifiedSpectralLibrarySearchParameters() {
    super(featureLists, databases, libraries, algorithm, spectraMergeSelect, advanced);
  }

  @Override
  public boolean checkParameterValues(final Collection<String> errorMessages,
      final boolean skipRawDataAndFeatureListParameters) {
    final boolean valid = super.checkParameterValues(errorMessages,
        skipRawDataAndFeatureListParameters);
    // RI evidence is for GC-EI queries only. Ranking (on by default) is simply not applied to MS2,
    // but a requested removal would silently do nothing, so it is an error.
    final MzatlasRiSettings ri = MzatlasRiSettings.fromParameters(this);
    if (ri != null && ri.removesMatches() && !getValue(algorithm).supportsRiFilter()) {
      errorMessages.add(
          "Removing matches by retention index applies to GC-EI identity searches only. Use "
              + MzatlasMatchingAlgorithm.GC_EI_COSINE_IDENTITY + " or "
              + MzatlasMatchingAlgorithm.AUTO_IDENTITY + ", or turn off \""
              + RetentionIndexCheckParameters.window.getName() + "\" and \""
              + RetentionIndexCheckParameters.requireLibraryRi.getName() + "\".");
      return false;
    }
    return valid;
  }

  @Override
  public @Nullable Region getMessage() {
    final Color color = ConfigService.getConfiguration().getDefaultColorPalette()
        .getPositiveColor();
    return FxTextFlows.newTextFlowInAccordion("Information", true,
        colored(boldText("NIST library support:"), color), text(
            " mzatlas offers advanced library searches against the latest NIST library obtained through mzio ("),
        hyperlinkText("mzio.io/nist", "https://mzio.io/nist/"), text("""
            ).
            This module combines searches against mzatlas databases and spectral libraries imported \
            from various formats (.mgf, .json, .msp & more) into mzmine, and ranks all matches of \
            a feature by annotation quality (AQS). Make sure to configure mzatlas databases (if \
            available) and import spectral libraries before running this module."""));
  }
}
