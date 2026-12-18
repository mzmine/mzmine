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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mzmine.project.ProjectService;
import io.github.mzmine.modules.dataprocessing.filter_scan_merge_select.PresetSimpleSpectraMergeSelectParameters;
import io.github.mzmine.modules.dataprocessing.filter_scan_merge_select.options.SpectraMergeSelectPresets;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SignalFiltersParameters;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralSignalFilter;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasMatchingAlgorithm.DataKind;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasThresholdParameter.Level;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.parametertypes.IntegerParameter;
import io.github.mzmine.parameters.parametertypes.combowithinput.MZToleranceOrAuto;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelection;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelectionType;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance;
import io.github.mzmine.util.RIColumn;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.GcEiMassResolution;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

class UnifiedSpectralLibrarySearchParametersTest {

  @Test
  void everyAlgorithmHasOnePairOfThresholds() {
    // one minimum matched signals and one minimum similarity, the cosine for MS2 and the match
    // factor for GC-EI on the same 0-1 scale, with the MS2 defaults
    for (final MzatlasMatchingAlgorithm algorithm : MzatlasMatchingAlgorithm.values()) {
      final ParameterSet parameters = algorithm.getModuleParameters();
      assertEquals(new MzatlasMatchThreshold(3, 0.7),
          MzatlasMatchingAlgorithm.matchThreshold(parameters), algorithm.toString());
      assertEquals(2, Arrays.stream(parameters.getParameters())
          .filter(p -> p instanceof IntegerParameter || p instanceof MzatlasThresholdParameter)
          .count(), algorithm.toString());
    }

    final ParameterSet auto = MzatlasMatchingAlgorithm.AUTO_IDENTITY.getModuleParameters();
    auto.setParameter(MzatlasCosineParameters.minSimilarity,
        MzatlasCosineParameters.minSimilarity.preset(Level.STRICT));
    auto.setParameter(MzatlasCosineParameters.minMatchedSignals, 6);
    assertEquals(new MzatlasMatchThreshold(6, 0.8), MzatlasMatchingAlgorithm.matchThreshold(auto));
    // the algorithms keep their own values
    assertEquals(new MzatlasMatchThreshold(3, 0.7), MzatlasMatchingAlgorithm.matchThreshold(
        MzatlasMatchingAlgorithm.GC_EI_COSINE_IDENTITY.getModuleParameters()));
  }

  @Test
  void thresholdPresetsShowTheirValueAndManualTakesAnyValue() {
    final MzatlasThresholdParameter cosine = MzatlasCosineParameters.minSimilarity.cloneParameter();
    assertEquals(List.of("Strict (0.80)", "Default (0.70)", "Open (0.60)", "Manual"),
        Arrays.stream(Level.values())
            .map(level -> cosine.option(level).toString().replace(',', '.')).toList());
    assertEquals(Level.DEFAULT,
        cosine.getValue().getSelectedOption().level());
    assertEquals(0.7, cosine.getValue().threshold(), 1e-9);
    assertFalse(cosine.useEmbeddedParameter(), "presets hide the number field");

    cosine.setValue(cosine.preset(Level.OPEN));
    assertEquals(0.6, cosine.getValue().threshold(), 1e-9);
    cosine.setValue(cosine.manual(0.42));
    assertTrue(cosine.useEmbeddedParameter());
    assertEquals(0.42, cosine.getValue().threshold(), 1e-9);
    // the manual value survives selecting a preset and cloning
    cosine.setValue(cosine.preset(Level.STRICT));
    final MzatlasThresholdParameter clone = cosine.cloneParameter();
    assertEquals(cosine.getValue(), clone.getValue());
    assertEquals(0.42, clone.getValue().manual(), 1e-9);
    assertEquals(0.8, clone.getValue().threshold(), 1e-9);
  }

  @Test
  void thresholdsSaveTheirLevelAndManualValue() throws Exception {
    final Document document = DocumentBuilderFactory.newInstance()
        .newDocumentBuilder().newDocument();
    final Element element = document.createElement("parameter");
    final MzatlasThresholdParameter saved = MzatlasCosineParameters.minSimilarity
        .cloneParameter();
    saved.setValue(saved.manual(0.812));
    saved.saveValueToXML(ProjectService.getProject(), element);
    assertEquals("manual", element.getAttribute("selected"));

    final MzatlasThresholdParameter loaded = MzatlasCosineParameters.minSimilarity
        .cloneParameter();
    loaded.loadValueFromXML(ProjectService.getProject(), element);
    assertEquals(saved.getValue(), loaded.getValue());
    assertEquals(0.812, loaded.getValue().threshold(), 1e-9);
  }

  @Test
  void selectionParameterCleansAndStoresTokens() {
    assertEquals(List.of(), MzatlasDatabaseSelectionParameter.parse(" , "));
    assertEquals(List.of("ALL_MS2", "nist26", "msnlib"),
        MzatlasDatabaseSelectionParameter.parse("ALL_MS2, nist26 ,msnlib,nist26"));
    assertEquals(List.of("ALL"), MzatlasDatabaseSelectionParameter.parse("msnlib, ALL"));

    final MzatlasDatabaseSelectionParameter parameter = new MzatlasDatabaseSelectionParameter();
    assertEquals(List.of("ALL"), parameter.getValue().tokens());
    assertTrue(parameter.getValue().includeLowResolutionMs2(),
        "low resolution MS2 is on by default");
    assertFalse(parameter.getValue().includeNonCommercial(), "NC is off by default");
    parameter.setValue(MzatlasSelection.of(List.of()));
    assertEquals(List.of("ALL"), parameter.getValue().tokens(), "blank is the default");
    parameter.setValue(new MzatlasSelection(List.of("open", "nist26"), true, true));
    assertEquals(parameter.getValue(), parameter.cloneParameter().getValue());
    assertEquals("All databases", MzatlasDatabaseSelectionComponent.summary(List.of("ALL")));
    assertEquals("open, nist26 + low resolution MS2",
        MzatlasDatabaseSelectionComponent.summary(parameter.getValue().tokens(), true, false));
    assertEquals("open, nist26 + low resolution MS2 + NC",
        MzatlasDatabaseSelectionComponent.summary(parameter.getValue().tokens(), true, true));
    assertEquals("All databases + NC",
        MzatlasDatabaseSelectionComponent.summary(List.of("ALL"), false, true));
  }

  @Test
  void selectionParameterSavesTheLowResolutionAndNonCommercialFilters() throws Exception {
    final Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .newDocument();
    final MzatlasDatabaseSelectionParameter saved = new MzatlasDatabaseSelectionParameter();
    for (final boolean lowResolution : new boolean[]{false, true}) {
      for (final boolean nonCommercial : new boolean[]{false, true}) {
        final Element element = document.createElement("parameter");
        saved.setValue(new MzatlasSelection(List.of("nist26"), lowResolution, nonCommercial));
        saved.saveValueToXML(ProjectService.getProject(), element);
        assertEquals("nist26", element.getTextContent());
        assertEquals(Boolean.toString(lowResolution), element.getAttribute("include_lr_ms2"));
        assertEquals(nonCommercial, element.hasAttribute("include_non_commercial"));
        final MzatlasDatabaseSelectionParameter loaded = new MzatlasDatabaseSelectionParameter();
        loaded.loadValueFromXML(ProjectService.getProject(), element);
        assertEquals(saved.getValue(), loaded.getValue());
      }
    }
    // a selection saved without the filter attributes gets the defaults
    final Element bare = document.createElement("parameter");
    bare.setTextContent("nist26");
    final MzatlasDatabaseSelectionParameter loaded = new MzatlasDatabaseSelectionParameter();
    loaded.loadValueFromXML(ProjectService.getProject(), bare);
    assertEquals(MzatlasSelection.of(List.of("nist26")), loaded.getValue());
    assertTrue(loaded.getValue().includeLowResolutionMs2());
    assertFalse(loaded.getValue().includeNonCommercial());
  }

  @Test
  void algorithmsFixOrDetectTheDataKind() {
    assertEquals(DataKind.GC_EI,
        MzatlasMatchingAlgorithm.GC_EI_COSINE_IDENTITY.dataKindOf(false, 2));
    assertEquals(DataKind.MS2, MzatlasMatchingAlgorithm.MS2_COSINE_IDENTITY.dataKindOf(true, 1));
    // Auto: EI pseudo-spectra and MS1 scans are GC-EI, fragment scans MS2
    assertEquals(DataKind.GC_EI, MzatlasMatchingAlgorithm.AUTO_IDENTITY.dataKindOf(true, 2));
    assertEquals(DataKind.GC_EI, MzatlasMatchingAlgorithm.AUTO_IDENTITY.dataKindOf(false, 1));
    assertEquals(DataKind.MS2, MzatlasMatchingAlgorithm.AUTO_IDENTITY.dataKindOf(false, 2));
    assertNull(MzatlasMatchingAlgorithm.AUTO_IDENTITY.dataKind());
  }

  @Test
  void autoIdentityKeepsTheThresholdsAndTheMzTolerance() {
    final MzatlasMatchingAlgorithm auto = MzatlasMatchingAlgorithm.AUTO_IDENTITY;
    final ParameterSet parameters = auto.getModuleParameters();
    // one pair of thresholds for both data kinds, then the tolerance
    assertEquals(3, parameters.getParameters().length);
    assertEquals(MzatlasCosineParameters.mzTolerance.getName(),
        parameters.getParameters()[2].getName(), "the m/z tolerance comes last");
    assertFalse(parameters.hasParameter(MzatlasCosineParameters.signalFilters));
    assertNull(auto.mzTolerance(parameters), "each routed shard keeps its tolerances");
    assertEquals(GcEiMassResolution.AUTO, auto.gcEiResolution(parameters));

    final ParameterSet gc = MzatlasMatchingAlgorithm.GC_EI_COSINE_IDENTITY.getModuleParameters();
    assertEquals(GcEiMassResolution.AUTO,
        MzatlasMatchingAlgorithm.GC_EI_COSINE_IDENTITY.gcEiResolution(gc));
    gc.setParameter(MzatlasGcEiCosineParameters.resolution, GcEiMassResolution.NOMINAL);
    assertEquals(GcEiMassResolution.NOMINAL,
        MzatlasMatchingAlgorithm.GC_EI_COSINE_IDENTITY.gcEiResolution(gc));
  }

  @Test
  void signalFiltersRemoveTheResidualPrecursorOfMs2QueriesOnly() {
    final SpectralSignalFilter ms2Default = new SpectralSignalFilter(true, 10d, 250, 50, 0.98);
    final SpectralSignalFilter gcEiDefault = new SpectralSignalFilter(false, 0d, 250, 50, 0.98);

    final MzatlasMatchingAlgorithm ms2 = MzatlasMatchingAlgorithm.MS2_COSINE_IDENTITY;
    assertEquals(ms2Default, ms2.signalFilter(DataKind.MS2, ms2.getModuleParameters()));

    final MzatlasMatchingAlgorithm gcEi = MzatlasMatchingAlgorithm.GC_EI_COSINE_IDENTITY;
    final ParameterSet gcEiParameters = gcEi.getModuleParameters();
    assertEquals(gcEiDefault, gcEi.signalFilter(DataKind.GC_EI, gcEiParameters));
    final ParameterSet gcEiFilters = gcEiParameters.getValue(
        MzatlasGcEiCosineParameters.signalFilters);
    assertFalse(gcEiFilters.hasParameter(SignalFiltersParameters.removePrecursor));
    gcEiFilters.setParameter(GcEiSignalFiltersParameters.cropToMaxSignals, 100);
    assertEquals(new SpectralSignalFilter(false, 0d, 100, 50, 0.98),
        gcEi.signalFilter(DataKind.GC_EI, gcEiParameters));

    // Auto uses the default of each data kind once a query's kind is known
    final MzatlasMatchingAlgorithm auto = MzatlasMatchingAlgorithm.AUTO_IDENTITY;
    final ParameterSet autoParameters = auto.getModuleParameters();
    assertEquals(gcEiDefault, auto.signalFilter(DataKind.GC_EI, autoParameters));
    assertEquals(ms2Default, auto.signalFilter(DataKind.MS2, autoParameters));
  }

  @Test
  void mzToleranceIsTheDataDefaultUnlessCustom() {
    final MZTolerance custom = new MZTolerance(0.02, 0);
    for (final MzatlasMatchingAlgorithm algorithm : MzatlasMatchingAlgorithm.values()) {
      final ParameterSet parameters = algorithm.getModuleParameters();
      assertNull(algorithm.mzTolerance(parameters), algorithm + " starts on auto");
      parameters.setParameter(MzatlasCosineParameters.mzTolerance,
          MZToleranceOrAuto.custom(custom));
      assertEquals(custom, algorithm.mzTolerance(parameters), algorithm + " custom");
      // auto keeps the custom value for a later switch, but does not use it
      parameters.setParameter(MzatlasCosineParameters.mzTolerance, MZToleranceOrAuto.auto(custom));
      assertNull(algorithm.mzTolerance(parameters), algorithm + " auto");
    }
  }

  @Test
  void mzToleranceKeepsAutoOrCustomThroughSaveAndClone() throws Exception {
    final Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .newDocument();
    final MzatlasMatchingAlgorithm algorithm = MzatlasMatchingAlgorithm.MS2_COSINE_IDENTITY;

    // auto: saved and loaded as auto
    final ParameterSet saved = algorithm.getModuleParameters();
    final Element autoElement = document.createElement("parameters");
    saved.saveValuesToXML(ProjectService.getProject(), autoElement);
    final ParameterSet loadedAuto = algorithm.getModuleParameters();
    loadedAuto.setParameter(MzatlasCosineParameters.mzTolerance,
        MZToleranceOrAuto.custom(new MZTolerance(1, 0)));
    loadedAuto.loadValuesFromXML(ProjectService.getProject(), autoElement);
    assertNull(algorithm.mzTolerance(loadedAuto));

    // custom: saved, loaded and cloned with its value
    final MZTolerance custom = new MZTolerance(0.02, 10);
    saved.setParameter(MzatlasCosineParameters.mzTolerance, MZToleranceOrAuto.custom(custom));
    final Element customElement = document.createElement("parameters");
    saved.saveValuesToXML(ProjectService.getProject(), customElement);
    final ParameterSet loadedCustom = algorithm.getModuleParameters();
    loadedCustom.loadValuesFromXML(ProjectService.getProject(), customElement);
    assertEquals(custom, algorithm.mzTolerance(loadedCustom));
    assertEquals(custom, algorithm.mzTolerance(loadedCustom.cloneParameterSet()));
  }

  @Test
  void riRemovalIsRejectedOutsideGcEiIdentityButDefaultRankingIsNot() {
    final UnifiedSpectralLibrarySearchParameters parameters = searchParameters();
    final ParameterSet ri = riParameters(parameters);
    for (final MzatlasMatchingAlgorithm algorithm : MzatlasMatchingAlgorithm.values()) {
      parameters.getParameter(UnifiedSpectralLibrarySearchParameters.algorithm).setValue(algorithm);
      final boolean rejected = algorithm.dataKind() == DataKind.MS2;
      // the default ranks only: valid everywhere, applied to GC-EI queries only
      assertFalse(riRemovalRejected(parameters), algorithm.toString());
      ri.setParameter(RetentionIndexCheckParameters.window, true, 50d);
      assertEquals(rejected, riRemovalRejected(parameters), algorithm + " window");
      ri.setParameter(RetentionIndexCheckParameters.window, false);
      ri.setParameter(RetentionIndexCheckParameters.requireLibraryRi, true);
      assertEquals(rejected, riRemovalRejected(parameters), algorithm + " required library RI");
      ri.setParameter(RetentionIndexCheckParameters.requireLibraryRi, false);
    }
  }

  private static boolean riRemovalRejected(final @NotNull ParameterSet parameters) {
    final List<String> errors = new ArrayList<>();
    parameters.checkParameterValues(ProjectService.getProject(), errors, true);
    return errors.stream().anyMatch(error -> error.contains("GC-EI identity searches only"));
  }

  private static @NotNull UnifiedSpectralLibrarySearchParameters searchParameters() {
    return (UnifiedSpectralLibrarySearchParameters) new UnifiedSpectralLibrarySearchParameters().cloneParameterSet();
  }

  /**
   * Turn on the advanced options of the search parameters and return their RI options.
   */
  private static @NotNull ParameterSet riParameters(final @NotNull ParameterSet parameters) {
    return advancedParameters(parameters).getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchAdvancedParameters.retentionIndex);
  }

  private static @NotNull ParameterSet advancedParameters(final @NotNull ParameterSet parameters) {
    parameters.setParameter(UnifiedSpectralLibrarySearchParameters.advanced, true);
    return parameters.getEmbeddedParameterValue(UnifiedSpectralLibrarySearchParameters.advanced);
  }


  @Test
  void noRiEvidenceSendsNoFilter() {
    final UnifiedSpectralLibrarySearchParameters parameters = searchParameters();
    final ParameterSet advanced = advancedParameters(parameters);
    advanced.setParameter(UnifiedSpectralLibrarySearchAdvancedParameters.retentionIndex, false);
    assertNull(MzatlasRiSettings.fromParameters(parameters));
    // on, but neither ranking nor removing: the engine would reject the filter
    advanced.setParameter(UnifiedSpectralLibrarySearchAdvancedParameters.retentionIndex, true);
    riParameters(parameters).setParameter(RetentionIndexCheckParameters.rankByRi, false);
    assertNull(MzatlasRiSettings.fromParameters(parameters));
  }

  @Test
  void savedAdvancedOptionsLoadBack() throws Exception {
    final UnifiedSpectralLibrarySearchParameters saved = searchParameters();
    final ParameterSet ri = riParameters(saved);
    ri.setParameter(RetentionIndexCheckParameters.column, RIColumn.NONPOLAR);
    ri.setParameter(RetentionIndexCheckParameters.window, true, 60d);
    ri.setParameter(RetentionIndexCheckParameters.usePredictedRi, false);
    ri.setParameter(RetentionIndexCheckParameters.penaltyWeight, 0.03);
    final ParameterSet advanced = advancedParameters(saved);
    advanced.setParameter(UnifiedSpectralLibrarySearchAdvancedParameters.retentionTime, true);
    final ParameterSet rt = advanced.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchAdvancedParameters.retentionTime);
    rt.setParameter(RetentionTimeCheckParameters.methodId, "rtm-test");
    rt.setParameter(RetentionTimeCheckParameters.requireRtMatch, true);
    advanced.setParameter(UnifiedSpectralLibrarySearchAdvancedParameters.ccsTolerance, true, 0.02);
    final Element element = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .newDocument().createElement("batchstep");
    saved.saveValuesToXML(ProjectService.getProject(), element);

    final UnifiedSpectralLibrarySearchParameters loaded = searchParameters();
    loaded.setParameter(UnifiedSpectralLibrarySearchParameters.advanced, false);
    loaded.loadValuesFromXML(ProjectService.getProject(), element);
    assertEquals(new MzatlasRiSettings(RIColumn.NONPOLAR, 0.03, 60, false, false),
        MzatlasRiSettings.fromParameters(loaded));
    final ParameterSet loadedAdvanced = loaded.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchParameters.advanced);
    final ParameterSet loadedRt = loadedAdvanced.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchAdvancedParameters.retentionTime);
    assertTrue(
        loadedAdvanced.getValue(UnifiedSpectralLibrarySearchAdvancedParameters.retentionTime));
    assertEquals("rtm-test", loadedRt.getValue(RetentionTimeCheckParameters.methodId));
    assertTrue(loadedRt.getValue(RetentionTimeCheckParameters.requireRtMatch));
    assertEquals(0.02, loadedAdvanced.getEmbeddedParameterValueIfSelectedOrElse(
        UnifiedSpectralLibrarySearchAdvancedParameters.ccsTolerance, null), 1e-12);
  }

  @Test
  void databasesAreSearchedByDefaultAndCanBeTurnedOff() throws Exception {
    final UnifiedSpectralLibrarySearchParameters saved = searchParameters();
    assertTrue(saved.getValue(UnifiedSpectralLibrarySearchParameters.databases));
    assertEquals(List.of(MzatlasDatabaseSelectionParameter.ALL),
        saved.getEmbeddedParameterValue(UnifiedSpectralLibrarySearchParameters.databases)
            .tokens());

    saved.setParameter(UnifiedSpectralLibrarySearchParameters.databases, false);
    final Element element = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .newDocument().createElement("batchstep");
    saved.saveValuesToXML(ProjectService.getProject(), element);
    final UnifiedSpectralLibrarySearchParameters loaded = searchParameters();
    loaded.loadValuesFromXML(ProjectService.getProject(), element);
    assertFalse(loaded.getValue(UnifiedSpectralLibrarySearchParameters.databases));
  }

  @Test
  void createSetsEveryValueIncludingTheEmbeddedParameters() {
    final MzatlasSelection databases = new MzatlasSelection(List.of("nist26"), false, true);
    final MZTolerance custom = new MZTolerance(0.005, 10);
    final MZTolerance merge = new MZTolerance(0.002, 5);
    final UnifiedSpectralLibrarySearchParameters parameters = UnifiedSpectralLibrarySearchParameters.create(
        new FeatureListsSelection(FeatureListsSelectionType.BATCH_LAST_FEATURELISTS), databases,
        new SpectralLibrarySelection(), MzatlasMatchingAlgorithm.AUTO_IDENTITY,
        MzatlasAutoIdentityParameters.create(5, MzatlasCosineParameters.minSimilarity.manual(0.65),
            MZToleranceOrAuto.custom(custom)), SpectraMergeSelectPresets.SINGLE_MERGED_SCAN, merge,
        UnifiedSpectralLibrarySearchAdvancedParameters.create(
            RetentionIndexCheckParameters.create(RIColumn.NONPOLAR, true, 0.03, 30d, false, true),
            RetentionTimeCheckParameters.create("rtm-test",
                new RTTolerance(0.2f, RTTolerance.Unit.MINUTES), true), 0.04));

    Assertions.assertEquals(FeatureListsSelectionType.BATCH_LAST_FEATURELISTS,
        parameters.getValue(UnifiedSpectralLibrarySearchParameters.featureLists)
            .getSelectionType());
    Assertions.assertTrue(parameters.getValue(UnifiedSpectralLibrarySearchParameters.databases));
    Assertions.assertEquals(databases,
        parameters.getEmbeddedParameterValue(UnifiedSpectralLibrarySearchParameters.databases));
    Assertions.assertEquals(SpectralLibrarySelectionType.ALL_IMPORTED,
        parameters.getValue(UnifiedSpectralLibrarySearchParameters.libraries).getSelectionType());

    final MzatlasMatchingAlgorithm algorithm = parameters.getValue(
        UnifiedSpectralLibrarySearchParameters.algorithm);
    final ParameterSet algorithmParameters = parameters.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchParameters.algorithm);
    Assertions.assertEquals(MzatlasMatchingAlgorithm.AUTO_IDENTITY, algorithm);
    Assertions.assertEquals(new MzatlasMatchThreshold(5, 0.65),
        MzatlasMatchingAlgorithm.matchThreshold(algorithmParameters));
    Assertions.assertEquals(custom, algorithm.mzTolerance(algorithmParameters));

    final ParameterSet mergeParameters = parameters.getParameter(
        UnifiedSpectralLibrarySearchParameters.spectraMergeSelect).getEmbeddedParameters();
    Assertions.assertEquals(SpectraMergeSelectPresets.SINGLE_MERGED_SCAN,
        mergeParameters.getValue(PresetSimpleSpectraMergeSelectParameters.preset));
    Assertions.assertEquals(merge,
        mergeParameters.getValue(PresetSimpleSpectraMergeSelectParameters.mergeMzTolerance));

    Assertions.assertTrue(parameters.getValue(UnifiedSpectralLibrarySearchParameters.advanced));
    Assertions.assertEquals(new MzatlasRiSettings(RIColumn.NONPOLAR, 0.03, 30, false, true),
        MzatlasRiSettings.fromParameters(parameters));
    final ParameterSet rt = parameters.getEmbeddedParameterValue(
            UnifiedSpectralLibrarySearchParameters.advanced)
        .getEmbeddedParameterValue(UnifiedSpectralLibrarySearchAdvancedParameters.retentionTime);
    Assertions.assertEquals("rtm-test", rt.getValue(RetentionTimeCheckParameters.methodId));
    final RTTolerance rtTolerance = LegacyLibrarySearch.requiredRtTolerance(parameters);
    Assertions.assertNotNull(rtTolerance);
    Assertions.assertEquals(0.2f, rtTolerance.getTolerance(), 1e-6);
    Assertions.assertEquals(0.04, LegacyLibrarySearch.ccsTolerance(parameters), 1e-12);
  }

  @Test
  void createWithoutOptionsTurnsThemOffAndKeepsTheDefaults() {
    final UnifiedSpectralLibrarySearchParameters parameters = UnifiedSpectralLibrarySearchParameters.create(
        new FeatureListsSelection(FeatureListsSelectionType.BATCH_LAST_FEATURELISTS), null,
        new SpectralLibrarySelection(), MzatlasMatchingAlgorithm.AUTO_IDENTITY,
        MzatlasAutoIdentityParameters.createDefault(),
        SpectraMergeSelectPresets.REPRESENTATIVE_SCANS, new MZTolerance(0.01, 20), null);

    Assertions.assertFalse(parameters.getValue(UnifiedSpectralLibrarySearchParameters.databases));
    Assertions.assertEquals(MzatlasSelection.of(null),
        parameters.getEmbeddedParameterValue(UnifiedSpectralLibrarySearchParameters.databases));
    Assertions.assertTrue(ParameterUtils.equalValues(
        MzatlasMatchingAlgorithm.AUTO_IDENTITY.getModuleParameters(),
        parameters.getEmbeddedParameterValue(UnifiedSpectralLibrarySearchParameters.algorithm)));
    Assertions.assertFalse(parameters.getValue(UnifiedSpectralLibrarySearchParameters.advanced));
    Assertions.assertEquals(MzatlasRiSettings.DEFAULT, MzatlasRiSettings.fromParameters(parameters));

    // the default advanced parameters rank by RI like the search without them, and check no RT
    // or CCS
    parameters.setParameter(UnifiedSpectralLibrarySearchParameters.advanced, true);
    Assertions.assertEquals(MzatlasRiSettings.DEFAULT, MzatlasRiSettings.fromParameters(parameters));
    Assertions.assertNull(LegacyLibrarySearch.requiredRtTolerance(parameters));
    Assertions.assertNull(LegacyLibrarySearch.ccsTolerance(parameters));
  }
}
