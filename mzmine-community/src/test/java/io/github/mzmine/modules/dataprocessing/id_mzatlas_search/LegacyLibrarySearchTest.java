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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.PseudoSpectrumType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.Feature;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.impl.SimplePseudoSpectrum;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.datamodel.impl.masslist.ScanPointerMassList;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralSignalFilter;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.AdvancedSpectralLibrarySearchParameters;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.RowsSpectralMatchTask;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.SpectralLibrarySearchParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.combowithinput.MsLevelFilter;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RITolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.util.RIColumn;
import io.github.mzmine.util.exceptions.MissingMassListException;
import io.github.mzmine.util.scans.ScanUtils;
import io.github.mzmine.util.scans.similarity.SpectralSimilarityFunctions;
import io.github.mzmine.util.scans.similarity.Weights;
import io.github.mzmine.util.scans.similarity.impl.cosine.WeightedCosineSpectralSimilarityParameters;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.GcEiMassResolution;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.MzatlasGcEiSpectralSimilarityParameters;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.LegacyLibrarySearch.Group;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.LegacyLibrarySearch.Search;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasMatchingAlgorithm.DataKind;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import javafx.scene.paint.Color;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class LegacyLibrarySearchTest {

  @Test
  void gcEiUsesTheMzatlasGcEiIdentityAtTheMatchFactor() {
    final ParameterSet unified = searchParameters();
    final ParameterSet gc = algorithm(unified, MzatlasMatchingAlgorithm.GC_EI_COSINE_IDENTITY);
    final MzatlasThresholdParameter minSimilarity = gc.getParameter(
        MzatlasCosineParameters.minSimilarity);
    minSimilarity.setValue(minSimilarity.manual(0.8));
    gc.setParameter(MzatlasCosineParameters.minMatchedSignals, 5);

    final ParameterSet legacy = LegacyLibrarySearch.parameters(unified,
        new Group(DataKind.GC_EI, false, false),
        LegacyLibrarySearch.MS2_PRECURSOR_TOLERANCE, LegacyLibrarySearch.GC_EI_NOMINAL_TOLERANCE,
        GcEiMassResolution.NOMINAL);
    assertEquals(MsLevelFilter.of(1), legacy.getValue(SpectralLibrarySearchParameters.msLevelFilter));
    assertFalse(legacy.getValue(SpectralLibrarySearchParameters.removePrecursor));
    assertEquals(5, legacy.getValue(SpectralLibrarySearchParameters.minMatch));
    assertEquals(LegacyLibrarySearch.GC_EI_NOMINAL_TOLERANCE,
        legacy.getValue(SpectralLibrarySearchParameters.mzTolerance));
    assertEquals(SpectralSimilarityFunctions.MZATLAS_GC_EI_IDENTITY,
        legacy.getValue(SpectralLibrarySearchParameters.similarityFunction));
    final ParameterSet identity = legacy.getEmbeddedParameterValue(
        SpectralLibrarySearchParameters.similarityFunction);
    assertEquals(GcEiMassResolution.NOMINAL,
        identity.getValue(MzatlasGcEiSpectralSimilarityParameters.resolution));
    assertEquals(0.8, identity.getValue(MzatlasGcEiSpectralSimilarityParameters.minSimilarity),
        1e-9);
    assertFalse(legacy.getValue(SpectralLibrarySearchParameters.advanced), "no RT, RI or CCS");

    final ParameterSet highResolution = LegacyLibrarySearch.parameters(unified,
        new Group(DataKind.GC_EI, false, false),
        LegacyLibrarySearch.MS2_PRECURSOR_TOLERANCE,
        LegacyLibrarySearch.GC_EI_HIGH_RESOLUTION_TOLERANCE, GcEiMassResolution.HIGH_RESOLUTION);
    assertEquals(GcEiMassResolution.HIGH_RESOLUTION, highResolution.getEmbeddedParameterValue(
            SpectralLibrarySearchParameters.similarityFunction)
        .getValue(MzatlasGcEiSpectralSimilarityParameters.resolution));
  }

  @Test
  void ms2UsesTheWeightedCosineWithSquareRootWeights() {
    final ParameterSet unified = searchParameters();
    algorithm(unified, MzatlasMatchingAlgorithm.MS2_COSINE_IDENTITY);

    final ParameterSet legacy = LegacyLibrarySearch.parameters(unified,
        new Group(DataKind.MS2, false, false),
        LegacyLibrarySearch.MS2_PRECURSOR_TOLERANCE, LegacyLibrarySearch.MS2_FRAGMENT_TOLERANCE,
        GcEiMassResolution.NOMINAL);
    assertEquals(MsLevelFilter.of(2), legacy.getValue(SpectralLibrarySearchParameters.msLevelFilter));
    assertTrue(legacy.getValue(SpectralLibrarySearchParameters.removePrecursor));
    assertEquals(3, legacy.getValue(SpectralLibrarySearchParameters.minMatch));
    assertEquals(LegacyLibrarySearch.MS2_PRECURSOR_TOLERANCE,
        legacy.getValue(SpectralLibrarySearchParameters.mzTolerancePrecursor));
    assertEquals(SpectralSimilarityFunctions.WEIGHTED_COSINE,
        legacy.getValue(SpectralLibrarySearchParameters.similarityFunction));
    final ParameterSet cosine = legacy.getEmbeddedParameterValue(
        SpectralLibrarySearchParameters.similarityFunction);
    assertSame(Weights.SQRT, cosine.getValue(WeightedCosineSpectralSimilarityParameters.weight));
    assertEquals(0.7, cosine.getValue(WeightedCosineSpectralSimilarityParameters.minCosine), 1e-12);

    // a custom m/z tolerance is the precursor and the fragment tolerance
    final MZTolerance custom = new MZTolerance(0.003, 5);
    final ParameterSet customLegacy = LegacyLibrarySearch.parameters(unified,
        new Group(DataKind.MS2, false, false), custom, custom, GcEiMassResolution.NOMINAL);
    assertEquals(custom,
        customLegacy.getValue(SpectralLibrarySearchParameters.mzTolerancePrecursor));
    assertEquals(custom, customLegacy.getValue(SpectralLibrarySearchParameters.mzTolerance));
  }

  @Test
  void rtRiAndCcsFiltersApplyToTheirGroupsOnly() {
    final ParameterSet unified = searchParameters();
    algorithm(unified, MzatlasMatchingAlgorithm.AUTO_IDENTITY);
    unified.setParameter(UnifiedSpectralLibrarySearchParameters.advanced, true);
    final ParameterSet advanced = unified.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchParameters.advanced);
    final ParameterSet ri = advanced.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchAdvancedParameters.retentionIndex);
    ri.setParameter(RetentionIndexCheckParameters.column, RIColumn.POLAR);
    ri.setParameter(RetentionIndexCheckParameters.window, true, 50d);
    ri.setParameter(RetentionIndexCheckParameters.requireLibraryRi, true);
    advanced.setParameter(UnifiedSpectralLibrarySearchAdvancedParameters.ccsTolerance, true, 0.02);

    // the groups of rows with an RI and with a CCS
    final ParameterSet filtered = LegacyLibrarySearch.parameters(unified,
        new Group(DataKind.GC_EI, true, true),
        LegacyLibrarySearch.MS2_PRECURSOR_TOLERANCE, LegacyLibrarySearch.GC_EI_NOMINAL_TOLERANCE,
        GcEiMassResolution.NOMINAL);
    assertTrue(filtered.getValue(SpectralLibrarySearchParameters.advanced));
    final ParameterSet legacyAdvanced = filtered.getEmbeddedParameterValue(
        SpectralLibrarySearchParameters.advanced);
    final RITolerance riTolerance = legacyAdvanced.getEmbeddedParameterValueIfSelectedOrElse(
        AdvancedSpectralLibrarySearchParameters.riTolerance, null);
    assertEquals(50f, riTolerance.getTolerance(), 1e-6);
    assertEquals(RIColumn.POLAR, riTolerance.getRIType());
    assertFalse(riTolerance.isMatchOnNull(), "a library RI is required");
    assertEquals(0.02, legacyAdvanced.getEmbeddedParameterValueIfSelectedOrElse(
        AdvancedSpectralLibrarySearchParameters.ccsTolerance, null), 1e-12);
    assertNull(legacyAdvanced.getEmbeddedParameterValueIfSelectedOrElse(
        AdvancedSpectralLibrarySearchParameters.rtTolerance, null), "no RT match required");

    // rows without an RI or a CCS are searched without those filters
    final ParameterSet unfiltered = LegacyLibrarySearch.parameters(unified,
        new Group(DataKind.GC_EI, false, false),
        LegacyLibrarySearch.MS2_PRECURSOR_TOLERANCE, LegacyLibrarySearch.GC_EI_NOMINAL_TOLERANCE,
        GcEiMassResolution.NOMINAL);
    assertFalse(unfiltered.getValue(SpectralLibrarySearchParameters.advanced));

    // a required RT match filters every group
    advanced.setParameter(UnifiedSpectralLibrarySearchAdvancedParameters.retentionTime, true);
    final ParameterSet rt = advanced.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchAdvancedParameters.retentionTime);
    rt.setParameter(RetentionTimeCheckParameters.rtTolerance,
        new RTTolerance(0.2f, RTTolerance.Unit.MINUTES));
    assertNull(LegacyLibrarySearch.requiredRtTolerance(unified), "ranking only");
    rt.setParameter(RetentionTimeCheckParameters.requireRtMatch, true);
    final ParameterSet withRt = LegacyLibrarySearch.parameters(unified,
        new Group(DataKind.MS2, false, false),
        LegacyLibrarySearch.MS2_PRECURSOR_TOLERANCE, LegacyLibrarySearch.MS2_FRAGMENT_TOLERANCE,
        GcEiMassResolution.NOMINAL);
    assertTrue(withRt.getValue(SpectralLibrarySearchParameters.advanced));
    final RTTolerance rtTolerance = withRt.getEmbeddedParameterValue(
            SpectralLibrarySearchParameters.advanced)
        .getEmbeddedParameterValueIfSelectedOrElse(
            AdvancedSpectralLibrarySearchParameters.rtTolerance, null);
    assertEquals(0.2f, rtTolerance.getTolerance(), 1e-6);
    assertEquals(RTTolerance.Unit.MINUTES, rtTolerance.getUnit());
  }

  @Test
  void riToleranceWithoutAWindowOnlyRequiresALibraryRi() {
    final RITolerance anyRi = LegacyLibrarySearch.riTolerance(
        new MzatlasRiSettings(RIColumn.SEMIPOLAR, 0.02, 0, true, true));
    assertEquals(Float.MAX_VALUE, anyRi.getTolerance());
    assertFalse(anyRi.isMatchOnNull());
    final RITolerance window = LegacyLibrarySearch.riTolerance(
        new MzatlasRiSettings(RIColumn.NONPOLAR, 0.02, 30, true, false));
    assertEquals(30f, window.getTolerance(), 1e-6);
    assertEquals(RIColumn.NONPOLAR, window.getRIType());
    assertTrue(window.isMatchOnNull(), "library spectra without an RI stay");
  }

  @Test
  void rowsWithoutRiShareTheGcEiSearchUnlessALibraryRiIsRequired() {
    final ParameterSet unified = searchParameters();
    algorithm(unified, MzatlasMatchingAlgorithm.GC_EI_COSINE_IDENTITY);
    unified.setParameter(UnifiedSpectralLibrarySearchParameters.advanced, true);
    final ParameterSet advanced = unified.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchParameters.advanced);
    advanced.setParameter(UnifiedSpectralLibrarySearchAdvancedParameters.retentionIndex, true);
    final ParameterSet ri = advanced.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchAdvancedParameters.retentionIndex);
    ri.setParameter(RetentionIndexCheckParameters.window, true, 50d);
    ri.setParameter(RetentionIndexCheckParameters.requireLibraryRi, false);
    final RawDataFile file = new RawDataFileImpl("legacy-ri", null, null, Color.BLACK);
    final List<FeatureListRow> rows = List.of(row(scan(file, 1, 1), 1200f),
        row(scan(file, 2, 1), null));

    // rows without RI pass the RI window, so all rows share one search and one library index
    assertEquals(List.of(new Group(DataKind.GC_EI, true, false)),
        LegacyLibrarySearch.plan(unified, rows, List.of()).stream().map(Search::group).toList());

    // a required library RI would remove all matches of rows without RI
    ri.setParameter(RetentionIndexCheckParameters.requireLibraryRi, true);
    assertEquals(List.of(new Group(DataKind.GC_EI, true, false),
            new Group(DataKind.GC_EI, false, false)),
        LegacyLibrarySearch.plan(unified, rows, List.of()).stream().map(Search::group).toList());
  }

  @Test
  void rowsAreGcEiIfAnyScanIsSearchedAsGcEi() {
    final RawDataFile file = new RawDataFileImpl("legacy-kind", null, null, Color.BLACK);
    final Scan ms1 = scan(file, 1, 1);
    final Scan ms2 = scan(file, 2, 2);
    final MzatlasMatchingAlgorithm auto = MzatlasMatchingAlgorithm.AUTO_IDENTITY;
    assertEquals(DataKind.MS2, LegacyLibrarySearch.dataKind(auto, List.of(ms2)));
    assertEquals(DataKind.GC_EI, LegacyLibrarySearch.dataKind(auto, List.of(ms2, ms1)));
    assertEquals(DataKind.MS2,
        LegacyLibrarySearch.dataKind(MzatlasMatchingAlgorithm.MS2_COSINE_IDENTITY, List.of(ms1)));
    assertEquals(DataKind.GC_EI,
        LegacyLibrarySearch.dataKind(MzatlasMatchingAlgorithm.GC_EI_COSINE_IDENTITY,
            List.of(ms2)));
  }

  @Test
  void gcEiRowsOfSeveralSamplesSearchTheirMergedPseudoSpectra() throws Exception {
    final RawDataFile fileA = new RawDataFileImpl("legacy-pseudo-a", null, null, Color.BLACK);
    final RawDataFile fileB = new RawDataFileImpl("legacy-pseudo-b", null, null, Color.BLACK);
    final Scan ms1 = scan(fileA, 1, 1);
    ms1.addMassList(new ScanPointerMassList(ms1));
    final Feature feature = Mockito.mock(Feature.class);
    Mockito.when(feature.getRepresentativeScan()).thenReturn(ms1);
    final FeatureListRow row = Mockito.mock(FeatureListRow.class);
    Mockito.when(row.getAllFragmentScans())
        .thenReturn(List.of(gcEiPseudoSpectrum(fileA), gcEiPseudoSpectrum(fileB)));
    Mockito.when(row.getBestFeature()).thenReturn(feature);

    final List<Search> searches = LegacyLibrarySearch.plan(searchParameters(), List.of(row),
        List.of());
    assertEquals(1, searches.size());
    final Search gcEi = searches.getFirst();
    assertEquals(DataKind.GC_EI, gcEi.group().kind());

    // the default spectra merge selection merges the pseudo spectra of the samples into one
    final List<Scan> queries = new RowsSpectralMatchTask(new MZmineProjectImpl(), gcEi.parameters(),
        gcEi.rows(),
        Instant.now(), gcEi.signalFilter()).getScans(row);
    assertFalse(queries.isEmpty());
    assertFalse(queries.contains(ms1), "the raw MS1 scan is not searched");
    assertTrue(queries.stream().allMatch(ScanUtils::isGcEiScan));
  }

  @Test
  void gcEiIsMatchedAtHighResolutionOnlyForHighResolutionData() {
    assertEquals(GcEiMassResolution.HIGH_RESOLUTION,
        LegacyLibrarySearch.gcEiResolution(GcEiMassResolution.HIGH_RESOLUTION, List.of(),
            List.of()));
    assertEquals(GcEiMassResolution.NOMINAL,
        LegacyLibrarySearch.gcEiResolution(GcEiMassResolution.NOMINAL, List.of(), List.of()));
    assertEquals(GcEiMassResolution.NOMINAL,
        LegacyLibrarySearch.gcEiResolution(GcEiMassResolution.AUTO, List.of(), List.of()),
        "no data reads as nominal");

    assertEquals(LegacyLibrarySearch.GC_EI_HIGH_RESOLUTION_TOLERANCE,
        LegacyLibrarySearch.fragmentTolerance(DataKind.GC_EI, GcEiMassResolution.HIGH_RESOLUTION));
    assertEquals(LegacyLibrarySearch.GC_EI_NOMINAL_TOLERANCE,
        LegacyLibrarySearch.fragmentTolerance(DataKind.GC_EI, GcEiMassResolution.NOMINAL));
    assertEquals(LegacyLibrarySearch.MS2_FRAGMENT_TOLERANCE,
        LegacyLibrarySearch.fragmentTolerance(DataKind.MS2, GcEiMassResolution.HIGH_RESOLUTION));
  }

  @Test
  void theSignalFilterBoundsTheQuerySignals() throws Exception {
    final RawDataFile file = new RawDataFileImpl("legacy-signals", null, null, Color.BLACK);
    final Scan scan = new SimpleScan(file, 1, 2, 1f, null, new double[]{50, 60, 70, 80, 195},
        new double[]{10, 50, 40, 30, 100}, MassSpectrumType.CENTROIDED, PolarityType.POSITIVE, "",
        null);
    scan.addMassList(new ScanPointerMassList(scan));
    // more than 3 signals keep the 3 most intense, ±10 around a precursor removed
    final SpectralSignalFilter top3 = new SpectralSignalFilter(true, 10d, 3, 3, 1d);
    final ParameterSet unified = searchParameters();

    algorithm(unified, MzatlasMatchingAlgorithm.MS2_COSINE_IDENTITY);
    final ParameterSet ms2 = LegacyLibrarySearch.parameters(unified,
        new Group(DataKind.MS2, false, false),
        LegacyLibrarySearch.MS2_PRECURSOR_TOLERANCE, LegacyLibrarySearch.MS2_FRAGMENT_TOLERANCE,
        GcEiMassResolution.NOMINAL);
    assertArrayEquals(new double[]{60, 70, 80}, mzs(new QuerySignals(ms2, top3).of(scan, 200d)));
    // other entry points match the whole mass list, less the precursor ±4
    assertArrayEquals(new double[]{50, 60, 70, 80, 195},
        mzs(new QuerySignals(ms2, null).of(scan, 200d)));

    // GC-EI spectra have no precursor: the filter keeps the base peak
    algorithm(unified, MzatlasMatchingAlgorithm.GC_EI_COSINE_IDENTITY);
    final ParameterSet gcEi = LegacyLibrarySearch.parameters(unified,
        new Group(DataKind.GC_EI, false, false),
        LegacyLibrarySearch.MS2_PRECURSOR_TOLERANCE, LegacyLibrarySearch.GC_EI_NOMINAL_TOLERANCE,
        GcEiMassResolution.NOMINAL);
    assertArrayEquals(new double[]{60, 70, 195},
        mzs(new QuerySignals(gcEi, top3).of(scan, 200d)));
  }

  /**
   * The query signals mzmine's library matching compares, as its task reads them.
   */
  private static final class QuerySignals extends RowsSpectralMatchTask {

    QuerySignals(@NotNull ParameterSet parameters, @Nullable SpectralSignalFilter filter) {
      super(ProjectService.getProject(), parameters, List.of(), Instant.now(), filter);
    }

    DataPoint[] of(@NotNull Scan scan, @Nullable Double precursorMz)
        throws MissingMassListException {
      return getDataPoints(scan, precursorMz);
    }
  }

  private static double[] mzs(@NotNull DataPoint[] signals) {
    return Arrays.stream(signals).mapToDouble(DataPoint::getMZ).toArray();
  }

  private static @NotNull ParameterSet searchParameters() {
    return new UnifiedSpectralLibrarySearchParameters().cloneParameterSet();
  }

  private static @NotNull ParameterSet algorithm(@NotNull ParameterSet parameters,
      @NotNull MzatlasMatchingAlgorithm algorithm) {
    return parameters.getParameter(UnifiedSpectralLibrarySearchParameters.algorithm)
        .setOptionGetParameters(algorithm);
  }

  private static @NotNull FeatureListRow row(@NotNull Scan scan, @Nullable Float ri) {
    final FeatureListRow row = Mockito.mock(FeatureListRow.class);
    Mockito.when(row.getAllFragmentScans()).thenReturn(List.of(scan));
    Mockito.when(row.getAverageRI()).thenReturn(ri);
    return row;
  }

  private static @NotNull Scan scan(@NotNull RawDataFile file, int number, int msLevel) {
    return new SimpleScan(file, number, msLevel, number, null, new double[]{91.05, 92.06},
        new double[]{100, 50}, MassSpectrumType.CENTROIDED, PolarityType.POSITIVE, "", null);
  }

  private static @NotNull Scan gcEiPseudoSpectrum(@NotNull RawDataFile file) {
    return new SimplePseudoSpectrum(file, 1, 1f, null, new double[]{57.07, 71.09, 91.05},
        new double[]{100, 60, 30}, PolarityType.POSITIVE, "pseudo", PseudoSpectrumType.GC_EI);
  }
}
