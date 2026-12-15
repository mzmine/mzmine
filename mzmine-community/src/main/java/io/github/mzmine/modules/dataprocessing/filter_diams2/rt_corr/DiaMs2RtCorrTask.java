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

package io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr;

import com.google.common.collect.Range;
import com.google.common.collect.RangeMap;
import io.github.mzmine.datamodel.FeatureStatus;
import io.github.mzmine.datamodel.Frame;
import io.github.mzmine.datamodel.IMSRawDataFile;
import io.github.mzmine.datamodel.MassSpectrum;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.MergedMassSpectrum;
import io.github.mzmine.datamodel.MergedMassSpectrum.MergingType;
import io.github.mzmine.datamodel.MobilityScan;
import io.github.mzmine.datamodel.PseudoSpectrum;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.SimpleRange.SimpleDoubleRange;
import io.github.mzmine.datamodel.featuredata.FeatureDataUtils;
import io.github.mzmine.datamodel.featuredata.IonMobilogramTimeSeries;
import io.github.mzmine.datamodel.featuredata.IonTimeSeries;
import io.github.mzmine.datamodel.features.Feature;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.correlation.CorrelationData;
import io.github.mzmine.datamodel.features.types.numbers.MobilityType;
import io.github.mzmine.datamodel.impl.SimpleFrame;
import io.github.mzmine.datamodel.impl.SimplePseudoSpectrum;
import io.github.mzmine.modules.io.import_rawdata_all.spectral_processor.SimpleSpectralArrays;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.datamodel.impl.masslist.ScanPointerMassList;
import io.github.mzmine.datamodel.msms.ActivationMethod;
import io.github.mzmine.datamodel.msms.DIAMsMsInfoImpl;
import io.github.mzmine.datamodel.msms.IonMobilityMsMsInfo;
import io.github.mzmine.datamodel.msms.MsMsInfo;
import io.github.mzmine.modules.dataprocessing.featdet_adapchromatogrambuilder.ADAPChromatogramBuilderParameters;
import io.github.mzmine.modules.dataprocessing.featdet_adapchromatogrambuilder.ModularADAPChromatogramBuilderTask;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrTask;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.SlidingCycleGroups.WindowScans;
import io.github.mzmine.modules.dataprocessing.group_metacorrelate.correlation.FeatureCorrelationUtil.DIA;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelection;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.project.impl.IMSRawDataFileImpl;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.taskcontrol.operations.AbstractTaskSubProcessor;
import io.github.mzmine.taskcontrol.threadpools.WorkSharing;
import io.github.mzmine.util.IonMobilityUtils;
import io.github.mzmine.util.MathUtils;
import io.github.mzmine.util.RangeUtils;
import io.github.mzmine.util.SimpleDoubleRangeMap;
import io.github.mzmine.util.collections.BinarySearch;
import io.github.mzmine.util.collections.BinarySearch.DefaultTo;
import io.github.mzmine.util.collections.IndexRange;
import io.github.mzmine.util.scans.ScanUtils;
import io.github.mzmine.util.scans.SpectraMerging;
import io.github.mzmine.util.scans.SpectraMerging.IntensityMergingType;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import java.lang.foreign.ValueLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.apache.commons.math3.stat.regression.SimpleRegression;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class DiaMs2RtCorrTask extends AbstractTaskSubProcessor {

  private static final Logger logger = Logger.getLogger(DiaMs2RtCorrTask.class.getName());

  private final ModularFeatureList flist;
  private final ScanSelection ms2ScanSelection;
  private final double minMs1Intensity;
  private final double minMs2Intensity;
  private final int minCorrPoints;
  private final MZTolerance mzTolerance;
  private final double minPearson;
  private final double correlationThreshold;
  private final ParameterSet parameters;
  private final ParameterSet adapParameters;
  private final int numRows;
  @NotNull
  private final DiaMs2CorrTask mainTask;
  private final Integer minPointsPerEdge;
  private final AtomicInteger completedMergeSteps = new AtomicInteger();
  private final AtomicInteger completedAdapWindows = new AtomicInteger();
  private double rescueMinPearson;
  private @Nullable BiConsumer<Feature, double[]> rescueConsumer;
  private int currentRow = 0;
  private String description = "";
  private volatile int totalMergeSteps;
  private volatile int totalAdapWindows;
  private boolean discriminateByCE;

  protected DiaMs2RtCorrTask(ModularFeatureList flist, DiaMs2CorrParameters mainParam,
      ParameterSet parameters, @NotNull DiaMs2CorrTask mainTask) {
    super(mainTask);

    this.flist = flist;
    this.parameters = parameters;
    ms2ScanSelection = mainParam.getValue(DiaMs2CorrParameters.ms2ScanSelection);
    minMs1Intensity = parameters.getValue(DiaMs2RtCorrParameters.minMs1Intensity);
    minMs2Intensity = parameters.getValue(DiaMs2RtCorrParameters.minMs2Intensity);
    minCorrPoints = parameters.getValue(DiaMs2RtCorrParameters.numCorrPoints);
    mzTolerance = parameters.getValue(DiaMs2RtCorrParameters.ms2ScanToScanAccuracy);
    minPearson = parameters.getValue(DiaMs2RtCorrParameters.minPearson);
    correlationThreshold = parameters.getParameter(DiaMs2RtCorrParameters.advanced)
        .getValueOrDefault(DiaMs2RtCorrAdvancedParameters.correlationThreshold,
            DiaMs2RtCorrAdvancedParameters.DEFAULT_CORR_THRESHOLD);
    minPointsPerEdge =
        parameters.getValue(DiaMs2RtCorrParameters.advanced) ? parameters.getParameter(
                DiaMs2RtCorrParameters.advanced).getEmbeddedParameters()
            .getParameter(DiaMs2RtCorrAdvancedParameters.pointsPerEdge).resolveValue() : 2;
    numRows = flist.getNumberOfRows();
    this.mainTask = mainTask;

    final RawDataFilesSelection adapFiles = new RawDataFilesSelection(
        flist.getRawDataFiles().toArray(new RawDataFile[0]));
    adapParameters = ADAPChromatogramBuilderParameters.create(adapFiles, ms2ScanSelection,
        minCorrPoints, mzTolerance, "chroms", minMs2Intensity / 10, minMs2Intensity, false);
  }

  /**
   * @param mzTolerance If the feauture's raw data point mz range is smaller than this range, the
   *                    range specified by the mz tolerance will be used.
   */
  private static @NotNull Map<IsolationWindow, SimpleDoubleRangeMap<IonTimeSeries<?>>> mapIsoWindowToEics(
      Map<IsolationWindow, FeatureList> ms2Flists, @NotNull MZTolerance mzTolerance) {
    final Map<IsolationWindow, SimpleDoubleRangeMap<IonTimeSeries<?>>> isoWindowEicsMap = new HashMap<>();

    for (Entry<IsolationWindow, FeatureList> entry : ms2Flists.entrySet()) {
      final RawDataFile file = entry.getValue().getRawDataFile(0);
      // store feature data in TreeRangeMap, to query by m/z in ms2 spectra
      var ms2Flist = entry.getValue();
      if (ms2Flist.isEmpty()) {
        continue;
      }
      final SimpleDoubleRangeMap<IonTimeSeries<?>> ms2Eics = new SimpleDoubleRangeMap<>();
      ms2Flist.getRows().stream().map(row -> row.getFeature(file)).filter(Objects::nonNull)
          .sorted(Comparator.comparingDouble(Feature::getHeight).reversed()).forEach(feature -> {
            final SimpleDoubleRange rawRange = SimpleDoubleRange.of(
                feature.getRawDataPointsMZRange());
            // the weighted feature m/z may round outside the raw range, e.g., if all points share
            // the same m/z
            final double anchor = Math.clamp(feature.getMZ(), rawRange.lower(), rawRange.upper());
            ms2Eics.put(ms2Eics.createNonOverlappingRange(anchor, rawRange),
                feature.getFeatureData());
          });
      isoWindowEicsMap.put(entry.getKey(), ms2Eics);
    }
    return isoWindowEicsMap;
  }

  /**
   * Agilent AllIons files converted by msconvert report the observed ion mz values as isolation
   * windows. We need to merge those together to a single isolation window.
   *
   */
  private static @NotNull Map<IsolationWindow, List<Scan>> mergeAllIonsIsolationWindows(
      @NotNull RawDataFile file, Map<IsolationWindow, List<Scan>> windowScanMap) {
    final List<Entry<IsolationWindow, List<Scan>>> sortedWindowEntries = new ArrayList<>(
        windowScanMap.entrySet().stream().sorted(Comparator.comparingDouble(
            iw -> Objects.requireNonNullElse(iw.getKey().mzIsolation(), Range.singleton(0d))
                .lowerEndpoint())).toList());
    final List<MergingIsolationWindow> mergingWindows = new ArrayList<>();
    for (Entry<IsolationWindow, List<Scan>> entry : sortedWindowEntries) {
      final IsolationWindow window = entry.getKey();
      final Optional<MergingIsolationWindow> bestWindow = mergingWindows.stream()
          .max(Comparator.comparingDouble(mw -> mw.window().overlap(window)));

      if (bestWindow.isEmpty()) {
        mergingWindows.add(new MergingIsolationWindow(window, entry.getValue()));
        continue;
      }
      final MergingIsolationWindow best = bestWindow.get();
      final double overlap = best.window().overlap(window);
      if (overlap > 0.95) {
        best.setWindow(best.window().merge(window));
        best.scans().addAll(entry.getValue());
      } else {
        mergingWindows.add(new MergingIsolationWindow(window, entry.getValue()));
      }
    }

    return mergingWindows.stream().collect(Collectors.toMap(mw -> mw.window(),
        mw -> mw.scans().stream().sorted(Comparator.comparingDouble(Scan::getRetentionTime))
            .toList()));
  }

  public static boolean isSlidingQuadWindow(@NotNull final RawDataFile file,
      @Nullable ScanSelection ms2ScanSelection) {
    ms2ScanSelection = Objects.requireNonNullElse(ms2ScanSelection, new ScanSelection(2));
    Range<Float> dataRTRange = file.getDataRTRange(1);
    if (dataRTRange.isEmpty()) {
      return false;
    }
    final float center = RangeUtils.rangeCenter(dataRTRange);
    final List<Scan> ms1Scans = new ScanSelection(1).getMatchingScans(file.getScans());
    final int startIndex = BinarySearch.binarySearch(center, DefaultTo.CLOSEST_VALUE,
        ms1Scans.size(), i -> ms1Scans.get(i).getRetentionTime());
    final int endIndex = startIndex + 1;
    final List<Scan> ms2Scans = ms2ScanSelection.getMatchingScans(file.getScans());
    final IndexRange ms2CycleRange = BinarySearch.indexRange(
        ms1Scans.get(startIndex).getRetentionTime(), ms1Scans.get(endIndex).getRetentionTime(),
        ms2Scans, Scan::getRetentionTime);
    final List<Scan> ms2Cycle = ms2CycleRange.sublist(ms2Scans);

    if (ms2Cycle.size() < 30) {
      return false;
    }

    final DoubleArrayList gaps = new DoubleArrayList();
    final SimpleRegression centers = new SimpleRegression(true);
    for (int i = 0; i < ms2Cycle.size() - 1; i++) {
      final Scan thisScan = ms2Cycle.get(i);
      final Scan nextScan = ms2Cycle.get(i + 1);

      final MsMsInfo thisInfo = thisScan.getMsMsInfo();
      final MsMsInfo nextInfo = nextScan.getMsMsInfo();

      if (thisInfo == null || nextInfo == null) {
        continue;
      }

      Range<Double> thisWindow = thisInfo.getIsolationWindow();
      Range<Double> nextWindow = nextInfo.getIsolationWindow();
      if (nextWindow == null || thisWindow == null) {
        continue;
      }
      gaps.add(nextWindow.lowerEndpoint() - thisWindow.upperEndpoint());
      centers.addData(i, RangeUtils.rangeCenter(thisWindow));
    }

    if (gaps.size() < 30) {
      return false;
    }
    double gapMedian = MathUtils.calcMedian(gaps.toDoubleArray());
    if (gapMedian > 0.5) {
      return false;
    }
    if (Math.abs(centers.getSlope()) > 15 || centers.getRSquare() < 0.9) {
      // since we plotted against index we can use this to look at the average change between two scans
      return false;
    }

    return true;
  }

  /**
   * @param minPearson additional Pearson cutoff for Q1 rescue candidates
   * @param consumer   receives the m/z of floor-qualified fragments after the usual
   *                   isolation-window refinement
   */
  public void collectRescueCandidates(final double minPearson,
      final @NotNull BiConsumer<Feature, double[]> consumer) {
    if (minPearson < this.minPearson) {
      rescueMinPearson = minPearson;
      rescueConsumer = consumer;
    }
  }

  @Override
  public String getTaskDescription() {
    return "DIA MS2 for feature list: " + flist.getName() + " - " + description;
  }

  @Override
  public double getFinishedPercentage() {
    final double adapProgress = completedAdapWindows.get() / (double) Math.max(1, totalAdapWindows);
    final double mergeProgress = completedMergeSteps.get() / (double) Math.max(1, totalMergeSteps);
    return mergeProgress * 0.25 + adapProgress * 0.25 + (currentRow / (double) numRows) * 0.5d;
  }

  @Override
  public void process() {

    if (flist.getNumberOfRawDataFiles() != 1) {
      getParentTask().error(
          "Cannot build DIA MS2 for feature lists with more than one raw data file. Run DIA pseudo MS2 builder before alignment.");
      return;
    }

    final RawDataFile file = flist.getRawDataFile(0);
    description = "Extracting isolation windows.";
    final Map<IsolationWindow, List<Scan>> isolationWindowScanMap = extractIsolationWindows(file);
    description = "Building isolation window files.";
    final Map<IsolationWindow, RawDataFile> isolationWindowFileMap = buildIsolationWindowFiles(
        isolationWindowScanMap);
    if (isCanceled()) {
      return;
    }
    description = "Building isolation window chromatograms.";
    final Map<IsolationWindow, FeatureList> ms2Flists = buildChromatograms(isolationWindowFileMap);
    if (!isCanceled()) {
      assignChromatograms(ms2Flists, isolationWindowScanMap, discriminateByCE);
    }
  }

  /**
   * @param ms2Flists              chromatogram builder outputs per isolation window
   * @param isolationWindowScanMap ordered MS2 scans used for apex-scan eligibility
   * @param separateEnergies       whether to retain spectra separately by collision energy
   */
  public void assignChromatograms(final @NotNull Map<IsolationWindow, FeatureList> ms2Flists,
      final @NotNull Map<IsolationWindow, List<Scan>> isolationWindowScanMap,
      final boolean separateEnergies) {
    final RawDataFile file = flist.getRawDataFile(0);
    final Map<IsolationWindow, SimpleDoubleRangeMap<IonTimeSeries<?>>> isoWindowEicsMap = mapIsoWindowToEics(
        ms2Flists, mzTolerance);
    final Set<IsolationWindow> isolationWindows = isoWindowEicsMap.keySet();

    description = "Finding correlated MS2 chromatograms.";
    for (FeatureListRow row : flist.getRows()) {
      currentRow++;
      if (isCanceled()) {
        return;
      }

      final Feature feature = row.getFeature(file);
      if (feature == null || feature.getFeatureStatus() != FeatureStatus.DETECTED
          || feature.getHeight() < minMs1Intensity) {
        continue;
      }

      final List<IsolationWindow> matchingWindows = getIsolationWindows(feature, isolationWindows);
      final List<MassSpectrum> rescueWindows = rescueConsumer == null ? null : new ArrayList<>();
      final List<@NotNull PseudoSpectrum> correlatedMs2s = processIsolationWindows(feature,
          matchingWindows, isoWindowEicsMap, isolationWindowScanMap, rescueWindows);

      feature.setAllMS2FragmentScans(finalizeWindows(correlatedMs2s, separateEnergies));
      if (rescueWindows != null) {
        rescueConsumer.accept(feature, finalizeRescueWindows(rescueWindows, separateEnergies));
      }
    }

  }

  /**
   * @param windows          spectra built with the same RT cutoff
   * @param separateEnergies whether spectra from different collision energies must stay separate
   * @return candidate spectra after isolation-window refinement
   */
  private @NotNull List<Scan> finalizeWindows(final @NotNull List<PseudoSpectrum> windows,
      final boolean separateEnergies) {
    if (separateEnergies) {
      return List.copyOf(windows);
    }
    final PseudoSpectrum refined = refineMs2s(windows);
    return refined == null ? List.of() : List.of(refined);
  }

  /**
   * Same refinement as {@link #finalizeWindows(List, boolean)}, but only the m/z are needed.
   *
   * @param windows          rescue candidates of each isolation window
   * @param separateEnergies whether windows from different collision energies stay separate
   * @return m/z of the rescue candidates after isolation-window refinement
   */
  private double @NotNull [] finalizeRescueWindows(final @NotNull List<MassSpectrum> windows,
      final boolean separateEnergies) {
    if (windows.isEmpty()) {
      return new double[0];
    }
    if (separateEnergies || windows.size() == 1) {
      // separate windows are not refined, all their fragments are candidates
      return windows.stream().flatMapToDouble(
          w -> Arrays.stream(w.getMzValues(new double[w.getNumberOfDataPoints()]))).toArray();
    }
    return recurringIons(windows, mostIntense(windows)).mzs();
  }

  /**
   * @param correlatedMs2s A list of all correlated ms2 spectra.
   * @return A new PseudoSpectrum, which only containsMobility ions that appear in every individual
   * pseudo spectrum. Null if no ions were found or the list was empty.
   */
  private @Nullable PseudoSpectrum refineMs2s(
      @NotNull List<@NotNull PseudoSpectrum> correlatedMs2s) {
    if (correlatedMs2s.isEmpty()) {
      return null;
    }
    if (correlatedMs2s.size() == 1) {
      return correlatedMs2s.getFirst();
    }

    final PseudoSpectrum mostIntense = mostIntense(correlatedMs2s);
    final SimpleSpectralArrays ions = recurringIons(correlatedMs2s, mostIntense);
    if (ions.getNumberOfDataPoints() == 0) {
      return null;
    }

    final MsMsInfo msMsInfo = correlatedMs2s.stream().map(PseudoSpectrum::getMsMsInfo)
        .filter(Objects::nonNull).map(MsMsInfo::createCopy).findFirst().orElse(null);

    return new SimplePseudoSpectrum(mostIntense.getDataFile(), mostIntense.getMSLevel(),
        mostIntense.getRetentionTime(), msMsInfo, ions.mzs(), ions.intensities(),
        mostIntense.getPolarity(), mostIntense.getScanDefinition(),
        mostIntense.getPseudoSpectrumType());
  }

  /**
   * @param spectra a non-empty list of spectra
   * @return the spectrum with the highest TIC
   */
  private static <T extends MassSpectrum> @NotNull T mostIntense(
      final @NotNull List<@NotNull T> spectra) {
    return spectra.stream().max(Comparator.comparingDouble(MassSpectrum::getTIC)).orElseThrow();
  }

  /**
   * @param spectra     correlated spectra of all isolation windows, sorted by m/z
   * @param mostIntense the spectrum with the highest TIC
   * @return the ions of the most intense spectrum that appear in every spectrum with at least 25%
   * of its TIC
   */
  private @NotNull SimpleSpectralArrays recurringIons(
      final @NotNull List<? extends @NotNull MassSpectrum> spectra,
      final @NotNull MassSpectrum mostIntense) {
    // only compare ions with other spectra that have at least 25% of the tic of the most intense
    final double minTic = mostIntense.getTIC() * 0.25;
    final List<? extends @NotNull MassSpectrum> minTicSpectra = spectra.stream()
        .filter(ms2 -> ms2.getTIC() >= minTic).toList();

    final DoubleArrayList mzs = new DoubleArrayList();
    final DoubleArrayList intensities = new DoubleArrayList();

    for (int i = 0; i < mostIntense.getNumberOfDataPoints(); i++) {
      final double mzInMostIntense = mostIntense.getMzValue(i);
      boolean foundInAll = true;

      for (final MassSpectrum ms2 : minTicSpectra) {
        if (ms2 == mostIntense) {
          continue;
        }
        final int closestIndex = ms2.binarySearch(mzInMostIntense, DefaultTo.CLOSEST_VALUE);
        if (!mzTolerance.checkWithinTolerance(mzInMostIntense, ms2.getMzValue(closestIndex))) {
          foundInAll = false;
          break;
        }
      }
      if (foundInAll) {
        mzs.add(mzInMostIntense);
        intensities.add(mostIntense.getIntensityValue(i));
      }
    }
    return new SimpleSpectralArrays(mzs.toDoubleArray(), intensities.toDoubleArray());
  }

  /**
   * @param feature           precursor whose chromatograms are being correlated
   * @param matchingWindows   isolation windows containing the precursor
   * @param isoWindowEicsMap  fragment chromatograms indexed by window and m/z
   * @param isoWindowScansMap scans available in each window
   * @param outRescueWindows     destination for in-heap candidates at the rescue floor, or null when
   *                          disabled
   * @return spectra at the normal RT cutoff
   */
  private @NotNull List<@NotNull PseudoSpectrum> processIsolationWindows(
      final @NotNull Feature feature, final @NotNull List<IsolationWindow> matchingWindows,
      final @NotNull Map<IsolationWindow, SimpleDoubleRangeMap<IonTimeSeries<?>>> isoWindowEicsMap,
      final @NotNull Map<IsolationWindow, List<Scan>> isoWindowScansMap,
      final @Nullable List<MassSpectrum> outRescueWindows) {
    final IonTimeSeries<? extends Scan> ms1Eic = feature.getFeatureData();
    final double[][] shape = extractPointsAroundMaximum(feature.getHeight() * correlationThreshold,
        ms1Eic, feature.getRepresentativeScan());
    if (shape == null || shape[0].length < minCorrPoints) {
      return List.of();
    }

    final double[] ms1Rts = shape[0];
    final double[] ms1Intensities = shape[1];
    final Range<Float> correlationRange = Range.closed((float) ms1Rts[0],
        (float) ms1Rts[ms1Rts.length - 1]);

    final List<PseudoSpectrum> correlatedMs2s = new ArrayList<>();

    for (IsolationWindow window : matchingWindows) {
      var ms2Scans = isoWindowScansMap.get(window);
      if (!checkMs2ScanRequirements(feature.getRT(), ms2Scans, correlationRange)) {
        continue;
      }

      final Scan closestMs2 = getClosestMs2(feature.getRT(), ms2Scans);
      if (closestMs2 == null) {
        continue;
      }
      final SimpleDoubleRangeMap<IonTimeSeries<?>> eics = isoWindowEicsMap.get(window);

      final List<IonTimeSeries<?>> eligibleEics = getEligibleEics(closestMs2, eics);
      if (eligibleEics.isEmpty()) {
        continue;
      }

      final PseudoSpectrum ms2 = extractCorrelatedMs2(feature,
          () -> !(closestMs2 instanceof Frame) ? null
              : extractMergedMobilityScan(feature, closestMs2,
                  ms2Scans.stream().filter(s -> correlationRange.contains(s.getRetentionTime()))
                      .toList()), correlationRange, eligibleEics, ms1Rts, ms1Intensities,
          outRescueWindows);

      if (ms2 != null) {
        correlatedMs2s.add(ms2);
      }
    }

    return correlatedMs2s;
  }

  /**
   * @param feature                   The feature to extract the ms2 for
   * @param extractMergedMobilityScan A supplier to get a merged mobility scan for this feature.
   *                                  Only called if necessary
   * @param correlationRange          The rt correlation range between the ms1 and ms2 traces.
   * @param eligibleEics              The MS2 EICs that appear during the elution of the MS1
   *                                  feature.
   * @param ms1Rts                    The rt values of the ms1 feature during the correlation range
   * @param ms1Intensities            The intensity values of the ms1 feature during the correlation
   *                                  range
   * @param outRescueWindows             destination for in-heap candidates at the rescue floor, or
   *                                  null when disabled
   * @return A {@link PseudoSpectrum} or null.
   */
  private @Nullable PseudoSpectrum extractCorrelatedMs2(final @NotNull Feature feature,
      final @NotNull Supplier<MergedMassSpectrum> extractMergedMobilityScan,
      final @NotNull Range<Float> correlationRange,
      final @NotNull List<IonTimeSeries<?>> eligibleEics, final double @NotNull [] ms1Rts,
      final double @NotNull [] ms1Intensities,
      final @Nullable List<MassSpectrum> outRescueWindows) {
    final CorrelatedFragments regular = new CorrelatedFragments();
    final CorrelatedFragments rescue = outRescueWindows == null ? null : new CorrelatedFragments();
    MergedMassSpectrum mergedMobilityScan = null; // lazy initialization
    ActivationMethod activationMethod = ActivationMethod.UNKNOWN;

    for (IonTimeSeries<?> ms2Eic : eligibleEics) {
      final IonTimeSeries<?> subSeries = ms2Eic.subSeries(mainTask.getMemoryMapStorage(),
          correlationRange.lowerEndpoint(), correlationRange.upperEndpoint());

      if (subSeries.getNumberOfValues() < minCorrPoints) {
        continue;
      }
      if (activationMethod == ActivationMethod.UNKNOWN) {
        activationMethod = ScanUtils.streamMsMsInfos(subSeries.getSpectra(), feature.getMZ())
            .map(MsMsInfo::getActivationMethod).findFirst().orElse(ActivationMethod.UNKNOWN);
      }
      final double[] rts = new double[subSeries.getNumberOfValues()];
      for (int i = 0; i < subSeries.getNumberOfValues(); i++) {
        rts[i] = subSeries.getRetentionTime(i);
      }
      final double[] ms2Intensity = subSeries.getIntensityValueBuffer()
          .toArray(ValueLayout.JAVA_DOUBLE);

      final CorrelationData correlationData = DIA.corrFeatureShape(ms1Rts, ms1Intensities, rts,
          ms2Intensity, minCorrPoints, minPointsPerEdge, minMs2Intensity / 5);
      if (correlationData == null || !correlationData.isValid()) {
        continue;
      }
      final double pearson = correlationData.getPearsonR();
      // Preserve the ordinary RT cutoff semantics, including previously accepted flat traces.
      final boolean ordinaryPass = pearson >= minPearson;
      final boolean rescuePass = rescue != null && pearson >= rescueMinPearson;
      if (!ordinaryPass && !rescuePass) {
        continue;
      }

      final IndexRange ms2CorrelatedIndexRange = BinarySearch.indexRange(
          correlationRange.lowerEndpoint(), correlationRange.upperEndpoint(),
          ms2Eic.getNumberOfValues(), ms2Eic::getRetentionTime);
      if (ms2CorrelatedIndexRange.equals(IndexRange.EMPTY) || ms2CorrelatedIndexRange.min() == -1) {
        continue;
      }

      double maxIntensity = Double.NEGATIVE_INFINITY;
      for (int j = ms2CorrelatedIndexRange.min(); j < ms2CorrelatedIndexRange.maxExclusive(); j++) {
        if (ms2Eic.getIntensity(j) > maxIntensity) {
          maxIntensity = ms2Eic.getIntensity(j);
        }
      }

      final double mz = FeatureDataUtils.calculateCenterMz(ms2Eic,
          FeatureDataUtils.DEFAULT_CENTER_FUNCTION, ms2CorrelatedIndexRange.min(),
          ms2CorrelatedIndexRange.maxInclusive());

      // lazy initialization, in case we never get here in the first place.
      mergedMobilityScan =
          mergedMobilityScan == null ? extractMergedMobilityScan.get() : mergedMobilityScan;

      // for IMS measurements, the ion must be present in the MS2 mobility scans in the during
      // the feature's rt window and within the mobility scans of the feature's mobility window.
      // we could also look at mobility shape and correlate that, but it would probably take a
      // lot of optimisation and/or too long to compute
      if (!checkIfMzAppearsInMergedMobilityScan(mergedMobilityScan, mz, mzTolerance)) {
        continue; // dont add this mz
      }

      final var energy = ScanUtils.streamMsMsInfos(subSeries.getSpectra(), feature.getMZ())
          .map(MsMsInfo::getActivationEnergy).filter(Objects::nonNull)
          .mapToDouble(Float::doubleValue).average();
      if (ordinaryPass) {
        regular.add(mz, maxIntensity, energy);
      }
      if (rescuePass) {
        rescue.add(mz, maxIntensity, energy);
      }
    }

    final int level = Objects.requireNonNullElse(
        ms2ScanSelection.msLevel().getSingleMsLevelOrNull(), 2);
    if (rescue != null) {
      final MassSpectrum candidates = rescue.candidates();
      if (candidates != null) {
        outRescueWindows.add(candidates);
      }
    }
    return regular.spectrum(feature, activationMethod, level, minPearson);
  }

  /**
   * @param mergedMobilityScan The merged mobility scan
   * @param mz                 The mz to search for
   * @param mzTolerance        The allowed tolerance.
   * @return true if the mz appears in the merged mobility scan within the given mzTolerance or if
   * the merged mobility scan is null (no ims data).
   */
  private boolean checkIfMzAppearsInMergedMobilityScan(
      @Nullable MergedMassSpectrum mergedMobilityScan, double mz, MZTolerance mzTolerance) {
    // no ims-ms data
    if (mergedMobilityScan == null) {
      return true;
    }

    final int closestIndex = mergedMobilityScan.binarySearch(mz, DefaultTo.CLOSEST_VALUE);
    if (closestIndex == -1 || !mzTolerance.checkWithinTolerance(mz,
        mergedMobilityScan.getMzValue(closestIndex))) {
      return false;
    }

    return true;
  }

  /**
   * @param feature       the feature
   * @param closestMs2    the closest ms2 scan
   * @param ms2sInRtRange A list of spectra to extract the {@link MobilityScan}s from. Ideally only
   *                      in the rt-correlation range of the feature.
   * @return A summed mobility scan across all {@code ms2sInRtRange} in the mobility fwhm of the
   * feature or null if the feature is not an IMS feature.
   */
  private MergedMassSpectrum extractMergedMobilityScan(Feature feature, Scan closestMs2,
      List<Scan> ms2sInRtRange) {
    if (!(closestMs2 instanceof Frame)
        || !(feature.getFeatureData() instanceof IonMobilogramTimeSeries imts)) {
      return null;
    }

    final MobilityScan bestMobilityScan = IonMobilityUtils.getBestMobilityScan(feature);
    if (bestMobilityScan == null) {
      return null;
    }

    // for ims data, later check if we can find the mz in the closest ms2 frame with the same mobility
    final Range<Float> mobilityRange = IonMobilityUtils.getMobilityFWHM(imts.getSummedMobilogram());
    if (mobilityRange == null) {
      return null;
    }

    final List<MobilityScan> mobilityScans = ms2sInRtRange.stream()
        .flatMap(s -> ((Frame) s).getMobilityScans().stream())
        .filter(m -> mobilityRange.contains((float) m.getMobility())).toList();
    if (mobilityScans.isEmpty()) {
      return null; // if we have ims data, and there are no mobility scans to be merged, something is fishy.
    }
    return SpectraMerging.mergeSpectra(mobilityScans, mzTolerance, MergingType.ALL_ENERGIES, null);
  }

  private List<IonTimeSeries<?>> getEligibleEics(Scan ms2,
      SimpleDoubleRangeMap<IonTimeSeries<?>> eics) {
    final List<IonTimeSeries<?>> result = new ArrayList<>();

    for (int i = 0; i < ms2.getNumberOfDataPoints(); i++) {
      if (ms2.getIntensityValue(i) < minMs2Intensity) {
        continue;
      }

      final double mz = ms2.getMzValue(i);
      final IonTimeSeries<?> eic = eics.get(mz);
      if (eic != null) {
        result.add(eic);
      }
    }

    return result.stream().distinct().toList();
  }

  /**
   * @param featureRt        precursor apex
   * @param ms2Scans         fragment scans in ascending RT order
   * @param correlationRange closed RT range of the precursor shape
   * @return whether enough scans in that range bracket the precursor apex
   */
  private boolean checkMs2ScanRequirements(final float featureRt,
      final @NotNull List<Scan> ms2Scans, final @NotNull Range<Float> correlationRange) {
    final List<Scan> ms2sInRtRange = BinarySearch.indexRange(correlationRange.lowerEndpoint(),
        correlationRange.upperEndpoint(), ms2Scans, Scan::getRetentionTime).sublist(ms2Scans);
    return !ms2sInRtRange.isEmpty() && ms2sInRtRange.size() >= minCorrPoints
        && featureRt >= ms2sInRtRange.getFirst().getRetentionTime()
        && featureRt <= ms2sInRtRange.getLast().getRetentionTime();
  }

  /**
   * @param isolationWindowScanMap scans per window, updated with synthetic scans for sliding DIA
   * @return one synthetic raw file per window
   */
  private @NotNull Map<IsolationWindow, RawDataFile> buildIsolationWindowFiles(
      final @NotNull Map<IsolationWindow, List<Scan>> isolationWindowScanMap) {

    final Map<IsolationWindow, RawDataFile> result = new HashMap<>();
    final RawDataFile file = flist.getRawDataFile(0);

    if (file instanceof IMSRawDataFile && flist.hasFeatureType(MobilityType.class)) {
      // merge to new frames
      logger.finest(() -> "Merging isolation windows of frames to new frame");
      final double numIsolationWindows = isolationWindowScanMap.size();
      double finishedIsolationWindows = 0;

      final long framesToMerge = isolationWindowScanMap.entrySet().stream()
          .mapToLong(e -> e.getValue().size()).sum();
      totalMergeSteps = Math.toIntExact(framesToMerge);

      for (Entry<IsolationWindow, List<Scan>> entry : isolationWindowScanMap.entrySet()) {
        final IsolationWindow isolationWindow = entry.getKey();
        if (entry.getValue().size() < minCorrPoints) {
          continue;
        }
        final IMSRawDataFileImpl windowFile = new IMSRawDataFileImpl(
            file.getName() + " %s".formatted(isolationWindow.toString()), null,
            mainTask.getMemoryMapStorage());

        for (Scan scan : entry.getValue()) {
          if (!(scan instanceof Frame frame)) {
            logger.warning(
                () -> "Data file %s is an ims file but also containsMobility scans without ims dimension %s.".formatted(
                    file.getName(), ScanUtils.scanToString(scan)));
            continue;
          }

          // merge scans from isolation window only
          final List<MobilityScan> mobilityScansInWindow = frame.getMobilityScans().stream()
              .filter(isolationWindow::containsMobility).toList();
          final double[][] mzIntensities = SpectraMerging.calculatedMergedMzsAndIntensities(
              mobilityScansInWindow.stream().map(MobilityScan::getMassList).toList(), mzTolerance,
              IntensityMergingType.SUMMED, SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null, 2);

          // all scans have the same msmsInfo - therefore ok to use just one of them
          final Optional<IonMobilityMsMsInfo> msMsInfo = mobilityScansInWindow.stream()
              .map(MobilityScan::getMsMsInfo).filter(IonMobilityMsMsInfo.class::isInstance)
              .map(IonMobilityMsMsInfo.class::cast).findFirst().map(
                  info -> (IonMobilityMsMsInfo) info.createCopy()); // copy to secure original from changes

          // also set the msmsinfo as the precursorInfos - will be just one representative
          final Set<IonMobilityMsMsInfo> precursorInfos = msMsInfo.map(Set::of).orElse(null);

          final SimpleFrame newFrame = new SimpleFrame(windowFile, scan.getScanNumber(),
              scan.getMSLevel(), scan.getRetentionTime(), mzIntensities[0], mzIntensities[1],
              scan.getSpectrumType(), scan.getPolarity(), scan.getScanDefinition(),
              scan.getScanningMZRange(), ((Frame) scan).getMobilityType(), precursorInfos,
              scan.getInjectionTime());
          //set to regular msmsinfo so we can extract for later CE setting
          newFrame.setMsMsInfo(msMsInfo.orElse(null));
          newFrame.addMassList(new ScanPointerMassList(newFrame));
          windowFile.addScan(newFrame);

          completedMergeSteps.incrementAndGet();
        }

        /*logger.finest(
            "File: %s - Finished merging isolation window %s (%.0f/%.0f)".formatted(file.getName(),
                isolationWindow.toString(), finishedIsolationWindows, numIsolationWindows));*/

        result.put(isolationWindow, windowFile);
      }

    } else {

      if (isSlidingQuadWindow(file, ms2ScanSelection)) {
        // depending on conversion, some windows have less scans.
        final SlidingCycleGroups cycleGroups = new SlidingCycleGroups(file, isolationWindowScanMap);
        final List<IsolationWindow> windows = List.copyOf(cycleGroups.getWindowsIndex());
        final RawDataFile[] files = new RawDataFile[windows.size()];
        totalMergeSteps = windows.size();
        WorkSharing.forEach(windows.size(), mainTask.getWorkers(), index -> {
          if (isCanceled()) {
            return;
          }
          files[index] = mergeWindow(file, cycleGroups.getMs2sAroundIsolation(windows.get(index)),
              index + 1);
          completedMergeSteps.incrementAndGet();
        });
        if (isCanceled()) {
          return result;
        }
        isolationWindowScanMap.clear();
        for (int i = 0; i < windows.size(); i++) {
          result.put(windows.get(i), files[i]);
          isolationWindowScanMap.put(windows.get(i), files[i].getScans());
        }
      } else {
        // just append to new file
        for (Entry<IsolationWindow, List<Scan>> entry : isolationWindowScanMap.entrySet()) {
          final RawDataFileImpl windowFile = new RawDataFileImpl(
              file.getName() + " %s".formatted(entry.getKey().toString()), null,
              mainTask.getMemoryMapStorage());
          entry.getValue().forEach(windowFile::addScan);
          result.put(entry.getKey(), windowFile);
        }
        // nothing to merge
        totalMergeSteps = 1;
        completedMergeSteps.set(1);
      }
    }
    return result;
  }

  /**
   * @param source     original sample
   * @param window     ordered scan packages belonging to this isolation window
   * @param scanNumber scan number used by this synthetic window file
   * @return the window file with its scans in acquisition order
   */
  private @NotNull RawDataFile mergeWindow(final @NotNull RawDataFile source,
      final @NotNull WindowScans window, final int scanNumber) {
    final IsolationWindow isolation = window.window();
    final var file = new RawDataFileImpl(source.getName() + " " + isolation, null,
        mainTask.getMemoryMapStorage());
    for (final List<Scan> scans : window.scans()) {
      if (isCanceled()) {
        break;
      }
      if (scans.isEmpty()) {
        continue;
      }
      final double[][] peaks = SpectraMerging.calculatedMergedMzsAndIntensities(
          scans.stream().map(Scan::getMassList).toList(), mzTolerance, IntensityMergingType.SUMMED,
          SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null, 1);
      final Scan first = scans.getFirst();
      final var info = new DIAMsMsInfoImpl(isolation.collisionEnergy(), null, 2,
          first.getMsMsInfo().getActivationMethod(), isolation.mzIsolation());
      final float rt = (float) scans.stream().mapToDouble(Scan::getRetentionTime).average()
          .orElseThrow();
      final var scan = new SimpleScan(file, scanNumber, 2, rt, info, peaks[0], peaks[1],
          MassSpectrumType.CENTROIDED, first.getPolarity(), null, null);
      scan.addMassList(new ScanPointerMassList(scan));
      file.addScan(scan);
    }
    return file;
  }

  private Scan getClosestMs2(float rt, List<Scan> ms2sInRtRange) {
    if (ms2sInRtRange.getFirst().getRetentionTime() > rt
        || ms2sInRtRange.getLast().getRetentionTime() < rt) {
      return null;
    }

    final int index = BinarySearch.binarySearch(rt, DefaultTo.CLOSEST_VALUE, ms2sInRtRange.size(),
        i -> ms2sInRtRange.get(i).getRetentionTime());
    return ms2sInRtRange.get(index);
  }

  /**
   * @param isolationWindowFilesMap synthetic files to process independently
   * @return fragment feature lists in the original window iteration order
   */
  private @NotNull Map<IsolationWindow, FeatureList> buildChromatograms(
      final @NotNull Map<IsolationWindow, RawDataFile> isolationWindowFilesMap) {
    final var entries = List.copyOf(isolationWindowFilesMap.entrySet());
    final FeatureList[] lists = new FeatureList[entries.size()];
    totalAdapWindows = entries.size();
    // decision: at most four simultaneous ADAP point arrays per sample to bound peak memory.
    WorkSharing.forEach(entries.size(), Math.min(4, mainTask.getWorkers()), index -> {
      if (isCanceled()) {
        return;
      }
      final RawDataFile file = entries.get(index).getValue();
      final var project = new MZmineProjectImpl();
      project.addFile(file);
      final var task = ModularADAPChromatogramBuilderTask.forChromatography(project, file,
          adapParameters.cloneParameterSet(), mainTask.getMemoryMapStorage(),
          mainTask.getModuleCallDate(), DiaMs2RtCorrModule.class);
      task.run();
      if (project.getCurrentFeatureLists().isEmpty()) {
        logger.warning("Cannot find ms2 feature list for file " + file);
      } else {
        lists[index] = project.getCurrentFeatureLists().getFirst();
      }
      completedAdapWindows.incrementAndGet();
    });
    final Map<IsolationWindow, FeatureList> result = new HashMap<>();
    for (int i = 0; i < lists.length; i++) {
      if (lists[i] != null) {
        result.put(entries.get(i).getKey(), lists[i]);
      }
    }
    return result;
  }

  /**
   * Extracts a given number of data points around a maximum. The number of detected points is
   * automatically limited to the bounds of the chromatogram.
   *
   * @param minCorrelationIntensity minimum intensity to extract
   * @param chromatogram            the chromatogram to extract the points from.
   * @param maximumScan             The maximum scan in the chromatogram.
   * @return a 2d array [0][] = rts, [1][] = intensities.
   */
  @Nullable
  private double[][] extractPointsAroundMaximum(final double minCorrelationIntensity,
      final IonTimeSeries<? extends Scan> chromatogram, @Nullable final Scan maximumScan) {
    if (maximumScan == null) {
      return null;
    }

    final List<? extends Scan> spectra = chromatogram.getSpectra();
    final int index = Math.abs(Collections.binarySearch(spectra, maximumScan));
    // final int index2 = spectra.indexOf(maximumScan);

    // take one point more each, because MS1 and MS2 are acquired in alternating fashion, so we
    // need one more ms1 point on each side for the rt range, so we can fit the determined number
    // of ms2 points
    // final int lower = Math.max(index - numPoints / 2 - 1, 0);
    // final int upper = Math.min(index + numPoints / 2 + 1, chromatogram.getNumberOfValues() - 1);

    int lower = 0;
    for (int i = index; i >= 0; i--) {
      if (chromatogram.getIntensity(i) < minCorrelationIntensity) {
        lower = i;
        break;
      }
    }
    int upper = chromatogram.getNumberOfValues() - 1;
    for (int i = index; i < chromatogram.getNumberOfValues(); i++) {
      if (chromatogram.getIntensity(i) < minCorrelationIntensity) {
        upper = i;
        break;
      }
    }

    final double[] rts = new double[upper - lower];
    final double[] intensities = new double[upper - lower];
    for (int i = lower; i < upper; i++) {
      rts[i - lower] = chromatogram.getRetentionTime(i);
      intensities[i - lower] = chromatogram.getIntensity(i);
    }

    return new double[][]{rts, intensities};
  }

  private Map<IsolationWindow, List<Scan>> extractIsolationWindows(
      @NotNull final RawDataFile file) {
    final long numberOfCEs = ScanUtils.streamMsMsInfos(file.getScans(), null)
        .filter(Objects::nonNull).map(MsMsInfo::getActivationEnergy).filter(Objects::nonNull)
        .distinct().count();
    if (numberOfCEs < 5 && !(file instanceof IMSRawDataFile)) {
      // if we can find multiple collision energies in a non ims file, the likelyhood is that there
      // were multiple CEs acquired and we must discriminate by CEs.
      // but if there are too many CEs, it is likely that they were ramped.
      discriminateByCE = true;
    } else {
      discriminateByCE = false;
    }

    Map<IsolationWindow, List<Scan>> windowScanMap = new HashMap<>();
    for (Scan scan : ms2ScanSelection.getMatchingScans(file)) {

      if (scan instanceof Frame frame) {
        final Set<IonMobilityMsMsInfo> imsMsMsInfos = frame.getImsMsMsInfos();
        for (IonMobilityMsMsInfo info : imsMsMsInfos) {
          // set CE of IsolationWindow to null to never discriminate by CE in IMS data. May be ramped along the mobility axis.
          IsolationWindow window = new IsolationWindow(info.getIsolationWindow(),
              info.getMobilityRange(), null);
          final List<Scan> scans = windowScanMap.computeIfAbsent(window, w -> new ArrayList<>());
          // have to extract some mocked frames later
          scans.add(scan);
        }
      } else {
        final MsMsInfo msMsInfo = scan.getMsMsInfo();
        if (msMsInfo == null) {
          continue;
        }

        final Range<Double> mzRange = msMsInfo.getIsolationWindow();
        IsolationWindow window = new IsolationWindow(mzRange, null,
            discriminateByCE ? msMsInfo.getActivationEnergy() : null);
        final List<Scan> scans = windowScanMap.computeIfAbsent(window, w -> new ArrayList<>());
        scans.add(scan);
      }
    }

    logger.finest(() -> "%s: Extracted %d raw isolation windows.".formatted(file.getName(),
        windowScanMap.size()));

    return mergeAllIonsIsolationWindows(file, windowScanMap);
  }

  private @Nullable List<IsolationWindow> getIsolationWindows(Feature feature,
      Collection<IsolationWindow> windows) {
    List<IsolationWindow> result = new ArrayList<>();
    for (IsolationWindow window : windows) {
      if (window.contains(feature)) {
        result.add(window);
      }
    }
    return result;
  }
}
