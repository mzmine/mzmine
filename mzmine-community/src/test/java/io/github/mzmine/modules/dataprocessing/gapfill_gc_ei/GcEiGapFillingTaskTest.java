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

package io.github.mzmine.modules.dataprocessing.gapfill_gc_ei;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.FeatureStatus;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.PseudoSpectrumType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.featuredata.impl.SimpleIonTimeSeries;
import io.github.mzmine.datamodel.features.Feature;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularFeature;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.datamodel.features.SimpleFeatureListAppliedMethod;
import io.github.mzmine.datamodel.features.compoundlist.CompoundFeatureMember;
import io.github.mzmine.datamodel.features.compoundlist.CompoundList;
import io.github.mzmine.datamodel.features.compoundlist.CompoundMemberRole;
import io.github.mzmine.datamodel.features.compoundlist.ModularCompoundRow;
import io.github.mzmine.datamodel.impl.SimplePseudoSpectrum;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.datamodel.impl.masslist.ScanPointerMassList;
import io.github.mzmine.modules.dataprocessing.featdet_adapchromatogrambuilder.ADAPChromatogramBuilderParameters;
import io.github.mzmine.modules.dataprocessing.featdet_adapchromatogrambuilder.ModularADAPChromatogramBuilderModule;
import io.github.mzmine.modules.dataprocessing.featdet_chromatogramdeconvolution.ResolvingDimension;
import io.github.mzmine.modules.dataprocessing.featdet_chromatogramdeconvolution.minimumsearch.MinimumSearchFeatureResolverModule;
import io.github.mzmine.modules.dataprocessing.featdet_chromatogramdeconvolution.minimumsearch.MinimumSearchFeatureResolverParameters;
import io.github.mzmine.modules.dataprocessing.featdet_smoothing.FeatureSmoothingOptions;
import io.github.mzmine.modules.dataprocessing.featdet_smoothing.SmoothingModule;
import io.github.mzmine.modules.dataprocessing.featdet_smoothing.SmoothingParameters;
import io.github.mzmine.modules.dataprocessing.featdet_smoothing.savitzkygolay.SavitzkyGolayParameters;
import io.github.mzmine.modules.dataprocessing.filter_groupms2.GroupMS2SubParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.OriginalFeatureListHandlingParameter.OriginalFeatureListOption;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelection;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelectionType;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance.Unit;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.DataTypeUtils;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntToDoubleFunction;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import testutils.MZmineTestUtil;

/**
 * Tests the GC-EI gap filling on synthetic GC-EI data. One compound with the fragments
 * {@link #QUANTIFIER_MZ}, {@link #SECOND_MZ}, and {@link #THIRD_MZ} is detected in the reference
 * file and needs to be re-detected in the other files.
 */
@TestInstance(Lifecycle.PER_CLASS)
class GcEiGapFillingTaskTest {

  private static final double QUANTIFIER_MZ = 100.05;
  private static final double SECOND_MZ = 150.07;
  private static final double THIRD_MZ = 200.09;
  // small fragment that is not part of the top 3 signals
  private static final double MINOR_MZ = 250.11;

  private static final float ROW_RT = 1.0f;
  private static final int NUM_SCANS = 200;
  private static final float SCAN_INTERVAL = 0.01f;
  private static final double PEAK_SIGMA = 0.02;
  private static final double HEIGHT = 1E5;

  private static final MZTolerance MZ_TOLERANCE = new MZTolerance(0.005, 10);

  private MZmineProjectImpl project;
  private RawDataFile reference;

  @BeforeAll
  void startCore() {
    MZmineTestUtil.startMzmineCore();
  }

  @BeforeEach
  void initProject() {
    project = new MZmineProjectImpl();
    reference = createFile("reference", Map.of(QUANTIFIER_MZ, ROW_RT, SECOND_MZ, ROW_RT, THIRD_MZ,
        ROW_RT, MINOR_MZ, ROW_RT));
  }

  @Test
  void fillsGapIfAllTopSignalsCoelute() {
    final RawDataFile sample = createFile("sample",
        Map.of(QUANTIFIER_MZ, ROW_RT + 0.01f, SECOND_MZ, ROW_RT + 0.01f, THIRD_MZ,
            ROW_RT + 0.01f));
    final ModularFeatureList flist = createAlignedList(false, reference, sample);

    runGapFilling(flist, OriginalFeatureListOption.PROCESS_IN_PLACE);

    final FeatureListRow row = flist.getRow(0);
    final Feature filled = row.getFeature(sample);
    Assertions.assertNotNull(filled, "the gap should be filled");
    Assertions.assertEquals(FeatureStatus.ESTIMATED, filled.getFeatureStatus());
    Assertions.assertEquals(QUANTIFIER_MZ, filled.getMZ(), 0.001, "the quantifier feature should be added");
    Assertions.assertEquals(ROW_RT + 0.01f, filled.getRT(), SCAN_INTERVAL);
    Assertions.assertEquals(HEIGHT, filled.getHeight(), HEIGHT * 0.01);
    Assertions.assertEquals(FeatureStatus.DETECTED, row.getFeature(reference).getFeatureStatus());
  }

  @Test
  void doesNotFillGapIfTopSignalIsMissing() {
    final RawDataFile sample = createFile("sample",
        Map.of(QUANTIFIER_MZ, ROW_RT, SECOND_MZ, ROW_RT, MINOR_MZ, ROW_RT));
    final ModularFeatureList flist = createAlignedList(false, reference, sample);

    runGapFilling(flist, OriginalFeatureListOption.PROCESS_IN_PLACE);

    Assertions.assertNull(flist.getRow(0).getFeature(sample), "third most intense signal is missing");
  }

  @Test
  void doesNotFillGapOutsideRtTolerance() {
    final RawDataFile sample = createFile("sample",
        Map.of(QUANTIFIER_MZ, ROW_RT + 0.5f, SECOND_MZ, ROW_RT + 0.5f, THIRD_MZ, ROW_RT + 0.5f));
    final ModularFeatureList flist = createAlignedList(false, reference, sample);

    runGapFilling(flist, OriginalFeatureListOption.PROCESS_IN_PLACE);

    Assertions.assertNull(flist.getRow(0).getFeature(sample), "compound elutes outside of RT tolerance");
  }

  @Test
  void doesNotFillGapIfTopSignalsDoNotCoelute() {
    // second signal is within the RT tolerance of the row but not co-eluting with the quantifier
    final RawDataFile sample = createFile("sample",
        Map.of(QUANTIFIER_MZ, ROW_RT, SECOND_MZ, ROW_RT + 0.08f, THIRD_MZ, ROW_RT));
    final ModularFeatureList flist = createAlignedList(false, reference, sample);

    runGapFilling(flist, OriginalFeatureListOption.PROCESS_IN_PLACE);

    Assertions.assertNull(flist.getRow(0).getFeature(sample), "second signal does not co-elute");
  }

  @Test
  void fillsGapWithPeakNearestToRowRtInsteadOfHigherIsomer() {
    // a three times higher isomer with the same fragments elutes within the RT tolerance of the row
    final float isomerRt = ROW_RT - 0.07f;
    final Map<Double, IntToDoubleFunction> isomer = Map.of(QUANTIFIER_MZ,
        scan -> 3 * gaussian(scan * SCAN_INTERVAL, isomerRt), SECOND_MZ,
        scan -> 2.4 * gaussian(scan * SCAN_INTERVAL, isomerRt), THIRD_MZ,
        scan -> 1.8 * gaussian(scan * SCAN_INTERVAL, isomerRt));
    final RawDataFile sample = createFile("sample",
        Map.of(QUANTIFIER_MZ, ROW_RT + 0.01f, SECOND_MZ, ROW_RT + 0.01f, THIRD_MZ, ROW_RT + 0.01f),
        1d, isomer);
    final ModularFeatureList flist = createAlignedList(false, reference, sample);

    runGapFilling(flist, OriginalFeatureListOption.PROCESS_IN_PLACE);

    final Feature filled = flist.getRow(0).getFeature(sample);
    Assertions.assertNotNull(filled, "the gap should be filled");
    Assertions.assertEquals(ROW_RT + 0.01f, filled.getRT(), SCAN_INTERVAL,
        "the peak of the compound should be filled, not the higher isomer");
    Assertions.assertEquals(HEIGHT, filled.getHeight(), HEIGHT * 0.01);
  }

  @Test
  void doesNotFillGapIfTopSignalIsOnlyNoiseOnRisingBackground() {
    // the third signal has no peak, only a rising background with a spike on every second scan.
    // each spike is higher than its direct neighbours, but lower than the scans 2 to the right
    final IntToDoubleFunction risingSawtooth = scan -> 1E3 + 100 * scan + (scan % 2 == 0 ? 150 : 0);
    final RawDataFile sample = createFile("sample",
        Map.of(QUANTIFIER_MZ, ROW_RT, SECOND_MZ, ROW_RT), 1d, Map.of(THIRD_MZ, risingSawtooth));
    final ModularFeatureList flist = createAlignedList(false, reference, sample);

    runGapFilling(flist, OriginalFeatureListOption.PROCESS_IN_PLACE);

    Assertions.assertNull(flist.getRow(0).getFeature(sample),
        "noise spikes must not confirm the third signal");
  }

  @Test
  void fillsOnlyRepresentativeRowsOfCompounds() {
    final RawDataFile sample = createFile("sample",
        Map.of(QUANTIFIER_MZ, ROW_RT, SECOND_MZ, ROW_RT, THIRD_MZ, ROW_RT));
    final ModularFeatureList flist = createAlignedList(false, reference, sample);
    final FeatureListRow representative = flist.getRow(0);
    // a compound member with the same signals and even a pseudo spectrum would be gap-filled
    // without the compound list
    final ModularFeatureListRow member = new ModularFeatureListRow(flist, 2,
        new ModularFeature(flist, representative.getFeature(reference)));
    flist.addRow(member);
    // after adding rows, otherwise the compound list is stale
    final CompoundList compoundList = new CompoundList(flist, null, 1);
    compoundList.setRows(List.of(new ModularCompoundRow(compoundList, 1, representative,
        List.of(new CompoundFeatureMember(representative, CompoundMemberRole.REPRESENTATIVE, 1f),
            new CompoundFeatureMember(member, CompoundMemberRole.CORRELATED, 1f)), 1f, null)));
    flist.setCompoundList(compoundList);

    runGapFilling(flist, OriginalFeatureListOption.KEEP);

    final ModularFeatureList gapFilled = project.getCurrentFeatureLists().stream()
        .map(ModularFeatureList.class::cast).filter(f -> f != flist).findFirst().orElseThrow();
    Assertions.assertNotNull(gapFilled.findRowByID(1).getFeature(sample),
        "the representative row is gap-filled");
    Assertions.assertNull(gapFilled.findRowByID(2).getFeature(sample),
        "other compound members are not gap-filled");

    Assertions.assertTrue(gapFilled.hasCompoundList(), "the compound list is copied");
    final List<ModularCompoundRow> compounds = gapFilled.getCompoundList().getRows();
    Assertions.assertEquals(1, compounds.size());
    Assertions.assertSame(gapFilled.findRowByID(1),
        compounds.getFirst().getMemberRowsByRole(CompoundMemberRole.REPRESENTATIVE).getFirst(),
        "the compound references the rows of the new feature list");
    Assertions.assertEquals(2, compounds.getFirst().compoundSize());
  }

  @Test
  void fillsGapOfCompoundBelowDetectionThresholds() {
    // apex of 2E3 is below the minimum heights of the chromatogram builder and resolver (5E3)
    final RawDataFile sample = createFile("sample",
        Map.of(QUANTIFIER_MZ, ROW_RT, SECOND_MZ, ROW_RT, THIRD_MZ, ROW_RT), 0.02);
    final ModularFeatureList flist = createAlignedList(false, reference, sample);

    runGapFilling(flist, OriginalFeatureListOption.PROCESS_IN_PLACE);

    final Feature filled = flist.getRow(0).getFeature(sample);
    Assertions.assertNotNull(filled, "gap filling must not depend on the detection thresholds");
    Assertions.assertEquals(HEIGHT * 0.02, filled.getHeight(), HEIGHT * 0.001);
  }

  @Test
  void fillsGapsWithSmoothingInNewFeatureList() {
    final RawDataFile filledSample = createFile("filled",
        Map.of(QUANTIFIER_MZ, ROW_RT, SECOND_MZ, ROW_RT, THIRD_MZ, ROW_RT));
    final RawDataFile emptySample = createFile("empty", Map.of());
    final ModularFeatureList flist = createAlignedList(true, reference, filledSample,
        emptySample);

    runGapFilling(flist, OriginalFeatureListOption.KEEP);

    Assertions.assertNull(flist.getRow(0).getFeature(filledSample), "the original list stays unchanged");
    final ModularFeatureList gapFilled = project.getCurrentFeatureLists().stream()
        .map(ModularFeatureList.class::cast).filter(f -> f != flist).findFirst().orElseThrow();
    final FeatureListRow row = gapFilled.getRow(0);
    Assertions.assertNotNull(row.getFeature(filledSample));
    Assertions.assertNull(row.getFeature(emptySample));
    // smoothing lowers the apex of the synthetic gaussian peak slightly
    final float height = row.getFeature(filledSample).getHeight();
    Assertions.assertTrue(height < HEIGHT && height > HEIGHT * 0.9, "unexpected height " + height);
    Assertions.assertEquals(2, row.getNumberOfFeatures());
  }

  @Test
  void fillsGapWithoutChromatogramBuilderInHistory() {
    final RawDataFile sample = createFile("sample",
        Map.of(QUANTIFIER_MZ, ROW_RT, SECOND_MZ, ROW_RT, THIRD_MZ, ROW_RT));
    final ModularFeatureList flist = createAlignedList(false, reference, sample);
    // other chromatogram builders may create the features
    flist.getAppliedMethods().clear();

    runGapFilling(flist, OriginalFeatureListOption.PROCESS_IN_PLACE);

    Assertions.assertNotNull(flist.getRow(0).getFeature(sample));
  }

  @Test
  void settingsUseParametersAndLatestSmoothing() {
    final ParameterSet params = createParameters(OriginalFeatureListOption.KEEP);

    final ModularFeatureList unsmoothed = new ModularFeatureList("unsmoothed", null, reference);
    addFeatureFindingHistory(unsmoothed, false);
    final GcEiFeatureFindingSettings settings = GcEiFeatureFindingSettings.of(params,
        unsmoothed.getAppliedMethods());
    Assertions.assertEquals(MZ_TOLERANCE, settings.mzTolerance());
    Assertions.assertEquals(4, settings.minConsecutiveScans());
    Assertions.assertNull(settings.smoothingParameters());

    final ModularFeatureList smoothed = new ModularFeatureList("smoothed", null, reference);
    addFeatureFindingHistory(smoothed, true);
    Assertions.assertNotNull(
        GcEiFeatureFindingSettings.of(params, smoothed.getAppliedMethods()).smoothingParameters());
  }

  private void runGapFilling(@NotNull final ModularFeatureList flist,
      @NotNull final OriginalFeatureListOption handleOriginal) {
    project.addFeatureList(flist);
    final ParameterSet params = createParameters(handleOriginal);
    final GcEiGapFillingTask task = new GcEiGapFillingTask(project, flist, null, Instant.now(),
        params, GcEiGapFillingModule.class);
    task.run();
    Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
  }

  /**
   * @param handleOriginal handling of the original feature list
   * @return gap filling parameters like in the GC-EI wizard
   */
  private static @NotNull ParameterSet createParameters(
      @NotNull final OriginalFeatureListOption handleOriginal) {
    return GcEiGapFillingParameters.create(
        new FeatureListsSelection(FeatureListsSelectionType.ALL_FEATURELISTS), MZ_TOLERANCE, 3, 2,
        new RTTolerance(0.1f, Unit.MINUTES), new RTTolerance(0.04f, Unit.MINUTES), 4, "gaps",
        handleOriginal);
  }

  /**
   * An aligned feature list with one row that is only detected in the first file. The row carries
   * the GC-EI pseudo spectrum of the compound.
   */
  private @NotNull ModularFeatureList createAlignedList(final boolean withSmoothing,
      @NotNull final RawDataFile... files) {
    final ModularFeatureList flist = new ModularFeatureList("aligned", null, files);
    DataTypeUtils.addDefaultChromatographicTypeColumns(flist);
    for (final RawDataFile file : files) {
      flist.setSelectedScans(file, file.getScans());
    }
    addFeatureFindingHistory(flist, withSmoothing);

    // the detected feature only spans the scans with signal
    final RawDataFile detectedIn = files[0];
    final List<Scan> scans = detectedIn.getScans().stream()
        .filter(scan -> gaussian(scan.getRetentionTime(), ROW_RT) > 10).toList();
    final double[] mzs = new double[scans.size()];
    final double[] intensities = new double[scans.size()];
    for (int i = 0; i < scans.size(); i++) {
      mzs[i] = QUANTIFIER_MZ;
      intensities[i] = gaussian(scans.get(i).getRetentionTime(), ROW_RT);
    }
    final ModularFeature feature = new ModularFeature(flist, detectedIn,
        new SimpleIonTimeSeries(null, mzs, intensities, scans), FeatureStatus.DETECTED);
    feature.setAllMS2FragmentScans(List.of(
        new SimplePseudoSpectrum(detectedIn, 1, ROW_RT, null,
            new double[]{QUANTIFIER_MZ, SECOND_MZ, THIRD_MZ, MINOR_MZ},
            new double[]{HEIGHT, HEIGHT * 0.8, HEIGHT * 0.6, HEIGHT * 0.1}, PolarityType.POSITIVE,
            "Pseudo spectrum", PseudoSpectrumType.GC_EI)));
    flist.addRow(new ModularFeatureListRow(flist, 1, feature));
    return flist;
  }

  private void addFeatureFindingHistory(@NotNull final ModularFeatureList flist,
      final boolean withSmoothing) {
    flist.addDescriptionOfAppliedTask(
        new SimpleFeatureListAppliedMethod(ModularADAPChromatogramBuilderModule.class,
            createChromatogramParameters(), Instant.now()));
    if (withSmoothing) {
      flist.addDescriptionOfAppliedTask(
          new SimpleFeatureListAppliedMethod(SmoothingModule.class, createSmoothingParameters(),
              Instant.now()));
    }
    final MinimumSearchFeatureResolverParameters resolverParameters = MinimumSearchFeatureResolverParameters.create(
        new FeatureListsSelection(FeatureListsSelectionType.BATCH_LAST_FEATURELISTS), "r",
        OriginalFeatureListOption.KEEP, false, GroupMS2SubParameters.createDefault(),
        ResolvingDimension.RETENTION_TIME, 0.85, 0.05, 0d, 5E3, 1.7, Range.closed(0d, 1d), 4);
    flist.addDescriptionOfAppliedTask(
        new SimpleFeatureListAppliedMethod(MinimumSearchFeatureResolverModule.class,
            resolverParameters, Instant.now()));
  }

  /**
   * Retention time smoothing like in the processing wizard
   */
  private static @NotNull ParameterSet createSmoothingParameters() {
    final ParameterSet params = new SmoothingParameters().cloneParameterSet();
    params.getParameter(SmoothingParameters.smoothingAlgorithm)
        .setValue(FeatureSmoothingOptions.SAVITZKY_GOLAY);
    final ParameterSet sgParams = params.getEmbeddedParameterValue(
        SmoothingParameters.smoothingAlgorithm);
    sgParams.setParameter(SavitzkyGolayParameters.rtSmoothing, true);
    sgParams.getParameter(SavitzkyGolayParameters.rtSmoothing).getEmbeddedParameter().setValue(5);
    sgParams.setParameter(SavitzkyGolayParameters.mobilitySmoothing, false);
    return params;
  }

  private static @NotNull ParameterSet createChromatogramParameters() {
    return ADAPChromatogramBuilderParameters.create(
        new RawDataFilesSelection(RawDataFilesSelectionType.BATCH_LAST_FILES), new ScanSelection(1),
        4, MZ_TOLERANCE, "chromatograms", 1E3, 5E3, false);
  }

  /**
   * @param apexRtPerMz the apex retention time of each signal. Signals are scaled like in the
   *                    pseudo spectrum of the compound.
   */
  private static @NotNull RawDataFile createFile(@NotNull final String name,
      @NotNull final Map<Double, Float> apexRtPerMz) {
    return createFile(name, apexRtPerMz, 1d);
  }

  /**
   * @param scale factor for all intensities
   */
  private static @NotNull RawDataFile createFile(@NotNull final String name,
      @NotNull final Map<Double, Float> apexRtPerMz, final double scale) {
    return createFile(name, apexRtPerMz, scale, Map.of());
  }

  /**
   * @param scale           factor for all peak intensities
   * @param backgroundPerMz background intensity per scan index, added to the peaks of the m/z
   */
  private static @NotNull RawDataFile createFile(@NotNull final String name,
      @NotNull final Map<Double, Float> apexRtPerMz, final double scale,
      @NotNull final Map<Double, IntToDoubleFunction> backgroundPerMz) {
    final Map<Double, Double> relativeHeights = Map.of(QUANTIFIER_MZ, 1d, SECOND_MZ, 0.8d, THIRD_MZ,
        0.6d, MINOR_MZ, 0.1d);
    final RawDataFile file = new RawDataFileImpl(name, null, null);
    for (int i = 0; i < NUM_SCANS; i++) {
      final float rt = i * SCAN_INTERVAL;
      // sorted by m/z
      final TreeMap<Double, Double> signals = new TreeMap<>();
      for (final Map.Entry<Double, Float> entry : apexRtPerMz.entrySet()) {
        final double intensity =
            gaussian(rt, entry.getValue()) * relativeHeights.get(entry.getKey()) * scale;
        if (intensity > 10) {
          signals.put(entry.getKey(), intensity);
        }
      }
      for (final Map.Entry<Double, IntToDoubleFunction> entry : backgroundPerMz.entrySet()) {
        signals.merge(entry.getKey(), entry.getValue().applyAsDouble(i), Double::sum);
      }
      final SimpleScan scan = new SimpleScan(file, i, 1, rt, null,
          signals.keySet().stream().mapToDouble(Double::doubleValue).toArray(),
          signals.values().stream().mapToDouble(Double::doubleValue).toArray(),
          MassSpectrumType.CENTROIDED, PolarityType.POSITIVE, "", Range.closed(50d, 300d));
      scan.addMassList(new ScanPointerMassList(scan));
      file.addScan(scan);
    }
    return file;
  }

  private static double gaussian(final float rt, final @Nullable Float apexRt) {
    if (apexRt == null) {
      return 0d;
    }
    final double delta = rt - apexRt;
    return HEIGHT * Math.exp(-delta * delta / (2 * PEAK_SIGMA * PEAK_SIGMA));
  }
}
