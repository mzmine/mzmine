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

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.javafx.components.factories.FxTextFlows;
import io.github.mzmine.javafx.components.factories.FxTexts;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.modules.dataprocessing.filter_scan_merge_select.SpectraMergeSelectParameter;
import io.github.mzmine.modules.dataprocessing.filter_scan_merge_select.options.SpectraMergeSelectPresets;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.impl.IonMobilitySupport;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.AdvancedParametersParameter;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelection;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelectionParameter;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnumComboParameter;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import java.util.Collection;
import java.util.Objects;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import org.jetbrains.annotations.NotNull;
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
    super(
        "https://mzmine.github.io/mzmine_documentation/module_docs/id_mzatlas_library_search/mzatlas.html",
        featureLists, databases, libraries, algorithm, spectraMergeSelect, advanced);
  }

  /**
   * Creates the parameters with every value set, including the embedded parameters. A new
   * parameter must be added here, so that all callers set it.
   *
   * @param featureListSelection the feature lists to search
   * @param databaseSelection    the mzatlas databases, or {@code null} to search the imported
   *                             libraries only (all databases are kept as value)
   * @param librarySelection     the imported spectral libraries
   * @param matchingAlgorithm    the matching algorithm
   * @param algorithmParameters  the parameters of the algorithm, e.g.,
   *                             {@link MzatlasAutoIdentityParameters#create}
   * @param mergePreset          how each row's fragment scans are merged into query spectra
   * @param mergeMzTolerance     the m/z tolerance to merge fragment scans
   * @param advancedParameters   the RI, RT and CCS checks, see
   *                             {@link UnifiedSpectralLibrarySearchAdvancedParameters#create}, or
   *                             {@code null} to turn them off, which ranks GC-EI matches by RI
   *                             with {@link MzatlasRiSettings#DEFAULT} (the defaults are kept as
   *                             values)
   * @return the parameters
   */
  public static @NotNull UnifiedSpectralLibrarySearchParameters create(
      final @NotNull FeatureListsSelection featureListSelection,
      final @Nullable MzatlasSelection databaseSelection,
      final @NotNull SpectralLibrarySelection librarySelection,
      final @NotNull MzatlasMatchingAlgorithm matchingAlgorithm,
      final @NotNull ParameterSet algorithmParameters,
      final @NotNull SpectraMergeSelectPresets mergePreset,
      final @NotNull MZTolerance mergeMzTolerance,
      final @Nullable UnifiedSpectralLibrarySearchAdvancedParameters advancedParameters) {
    final UnifiedSpectralLibrarySearchParameters param = (UnifiedSpectralLibrarySearchParameters) new UnifiedSpectralLibrarySearchParameters().cloneParameterSet();
    param.setParameter(UnifiedSpectralLibrarySearchParameters.featureLists, featureListSelection);
    param.setParameter(UnifiedSpectralLibrarySearchParameters.databases, databaseSelection != null,
        Objects.requireNonNullElseGet(databaseSelection, () -> MzatlasSelection.of(null)));
    param.setParameter(UnifiedSpectralLibrarySearchParameters.libraries, librarySelection);
    param.getParameter(UnifiedSpectralLibrarySearchParameters.algorithm)
        .setValue(matchingAlgorithm, algorithmParameters);
    param.getParameter(UnifiedSpectralLibrarySearchParameters.spectraMergeSelect)
        .setSimplePreset(mergePreset, mergeMzTolerance);
    param.setParameter(UnifiedSpectralLibrarySearchParameters.advanced,
        advancedParameters != null);
    param.getParameter(UnifiedSpectralLibrarySearchParameters.advanced).setEmbeddedParameters(
        Objects.requireNonNullElseGet(advancedParameters,
            UnifiedSpectralLibrarySearchAdvancedParameters::createDefault));
    return param;
  }

  @Override
  public boolean checkParameterValues(@NotNull final MZmineProject project,
      @NotNull final Collection<String> errorMessages,
      final boolean skipRawDataAndFeatureListParameters) {
    final boolean valid = super.checkParameterValues(project, errorMessages,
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
        FxTexts.colored(FxTexts.boldText("NIST library support:"), color), FxTexts.text(
            " mzatlas offers advanced library searches against the latest NIST library obtained through mzio ("),
        FxTexts.hyperlinkText("mzio.io/nist", "https://mzio.io/nist/"), FxTexts.text("""
            ).
            This module combines searches against mzatlas databases and spectral libraries imported \
            from various formats (.mgf, .json, .msp & more) into mzmine, and ranks all matches of \
            a feature by annotation quality (AQS). Make sure to configure mzatlas databases (if \
            available) and import spectral libraries before running this module."""));
  }

  @Override
  public @NotNull IonMobilitySupport getIonMobilitySupport() {
    return IonMobilitySupport.SUPPORTED;
  }
}
