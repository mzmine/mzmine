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

package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

import com.google.common.collect.Range;
import com.google.common.collect.RangeMap;
import com.google.common.collect.TreeRangeMap;
import io.github.mzmine.datamodel.FeatureStatus;
import io.github.mzmine.datamodel.MergedMassSpectrum.MergingType;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.SimpleRange.SimpleDoubleRange;
import io.github.mzmine.datamodel.data_access.EfficientDataAccess.ScanDataType;
import io.github.mzmine.datamodel.featuredata.FeatureDataUtils;
import io.github.mzmine.datamodel.featuredata.impl.BuildingIonSeries;
import io.github.mzmine.datamodel.features.ModularFeature;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.types.FeatureDataType;
import io.github.mzmine.datamodel.impl.SimpleMergedMsMsSpectrum;
import io.github.mzmine.datamodel.msms.MsMsInfo;
import io.github.mzmine.modules.dataprocessing.featdet_extract_mz_ranges.ExtractMzRangesIonSeriesFunction;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.taskcontrol.threadpools.WorkSharing;
import io.github.mzmine.util.MathUtils;
import io.github.mzmine.util.MemoryMapStorage;
import io.github.mzmine.util.RangeUtils;
import io.github.mzmine.util.collections.BinarySearch;
import io.github.mzmine.util.collections.BinarySearch.DefaultTo;
import io.github.mzmine.util.collections.IndexRange;
import io.github.mzmine.util.scans.ScanUtils;
import io.github.mzmine.util.scans.SpectraMerging;
import io.github.mzmine.util.scans.SpectraMerging.IntensityMergingType;
import it.unimi.dsi.fastutil.doubles.Double2ObjectArrayMap;
import it.unimi.dsi.fastutil.doubles.Double2ObjectMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Represents a single MS2 cycle and its cached fragment ion traces.
 *
 * @param isolationRanges The <b>actual</b> isolation ranges (reported range multiplied by 5
 *                        ({{@link #isolationWidthFactor}})
 * @param storage         destination for the extracted massograms, or null to keep them in memory
 */
public record CycleMassograms(@NotNull List<Scan> ms2Scans, @NotNull Range<Float> rtRange,
                              @NotNull RangeMap<Double, @NotNull ModularFeature> massograms,
                              double @NotNull [] isolationCenters,
                              @NotNull List<@NotNull SimpleDoubleRange> isolationRanges,
                              ModularFeatureList dummyFlist, @Nullable MemoryMapStorage storage) {

  /**
   * Sciex underreports the width of the isolation window by a factor of 5-10. This is the factor
   * for the "narrow" window we use for apex searches. The precusor/its fragments can be seen in
   * double this factor. E.g. if a window size of 1 is reported, the precursor and fragments start
   * rising at -10 Da and fall of at +10 Da.
   */
  public static final double isolationWidthFactor = 5;

  /**
   * @param ms2Scans   merged MS2 scans of one cycle, one per isolation window
   * @param dummyFlist feature list holding the massogram features
   * @param storage    destination for the extracted massograms, or null to keep them in memory
   */
  public CycleMassograms(@NotNull List<Scan> ms2Scans, ModularFeatureList dummyFlist,
      @Nullable MemoryMapStorage storage) {
    // after mzml conversion some isolation windows seem to be off. observed one 3 cycles where one cycle
    // had 53 and two had 54 as isolation. afterwards all were the same. This algorithm needs data
    // to be sorted in RT + isolation window
    final int medianSourceSpectra = Math.toIntExact(Math.round(MathUtils.calcMedian(
        ms2Scans.stream().filter(SimpleMergedMsMsSpectrum.class::isInstance)
            .map(SimpleMergedMsMsSpectrum.class::cast).mapToDouble(s -> s.getSourceSpectra().size())
            .toArray())));
    // it should be safe to sort + drop since the cycles are not correlated to one another. each one is self-sufficient.
    ms2Scans = new ArrayList<>(ms2Scans.stream().sorted(
            Comparator.comparingDouble(s -> s.getMsMsInfo().getIsolationWindow().lowerEndpoint()))
        .filter(s -> {
          if (s instanceof SimpleMergedMsMsSpectrum merged) {
            return merged.getSourceSpectra().size() == medianSourceSpectra;
          } else {
            return true;
          }
        }).toList());
    for (int i = 0; i < ms2Scans.size() - 1; i++) {
      // the scans are now sorted by isolation window. it can happen, e.g., after mzml conversion of
      // .wiff (not wiff2), that an isolation window is only present at specific RTs. then the sorting
      // by the isolation mz would place them at the wrong RT. -> drop false RT scans. Could also
      // impute at other points, but since this seems to only happen for mzml wiffs, this is the
      // simpler route.
      if (ms2Scans.get(i).getRetentionTime() > ms2Scans.get(i + 1).getRetentionTime()) {
        ms2Scans.remove(i);
        i--;
      }
    }

    final List<SimpleDoubleRange> isolationRanges = new ArrayList<>();
    final double[] isolationCenters = new double[ms2Scans.size()];

    for (int i = 0; i < ms2Scans.size(); i++) {
      Scan scan = ms2Scans.get(i);
      final MsMsInfo msMsInfo = scan.getMsMsInfo();
      if (msMsInfo == null) {
        throw new IllegalStateException(
            "No msms info for scan %s".formatted(ScanUtils.scanToString(scan)));
      }

      final Range<Double> reportedIsolation = msMsInfo.getIsolationWindow();
      final double center = RangeUtils.rangeCenter(reportedIsolation);
      final double halfLength =
          RangeUtils.rangeLength(reportedIsolation) * isolationWidthFactor * 0.5;

      isolationRanges.add(new SimpleDoubleRange(center - halfLength, center + halfLength));
      isolationCenters[i] = center;
    }

    this(ms2Scans,
        Range.closed(ms2Scans.getFirst().getRetentionTime(), ms2Scans.getLast().getRetentionTime()),
        TreeRangeMap.create(), isolationCenters, isolationRanges, dummyFlist, storage);
  }

  /**
   * @param rt       precursor retention time
   * @param ms1Scans selected precursor scans in acquisition order
   * @param ms2Scans selected fragment scans in acquisition order
   * @return merged isolation windows around the precursor scan
   */
  public static @NotNull List<Scan> getMs2CycleForRt(final float rt,
      final @NotNull List<? extends Scan> ms1Scans, final @NotNull List<Scan> ms2Scans) {
    return getMs2CycleForRt(rt, ms1Scans, ms2Scans, 1);
  }

  /**
   * Merges each isolation window over the three MS2 cycles around the closest precursor scan.
   *
   * @param rt       precursor retention time
   * @param ms1Scans selected precursor scans in acquisition order
   * @param ms2Scans selected fragment scans in acquisition order
   * @param workers  maximum workers available for this sample
   * @return merged isolation windows in retention-time order
   */
  public static @NotNull List<Scan> getMs2CycleForRt(final float rt,
      final @NotNull List<? extends Scan> ms1Scans, final @NotNull List<Scan> ms2Scans,
      final int workers) {
    final int bestMs1Index = BinarySearch.binarySearch(rt, DefaultTo.CLOSEST_VALUE, ms1Scans.size(),
        i -> ms1Scans.get(i).getRetentionTime());

    final int startIndex = Math.max(bestMs1Index - 1, 0);
    final int endIndex = Math.min(bestMs1Index + 2, ms1Scans.size() - 1);

    final double ms2RtRangeStart = ms1Scans.get(startIndex).getRetentionTime();
    final double ms2RtRangeEnd = ms1Scans.get(endIndex).getRetentionTime();

    final IndexRange ms2CycleIndices = BinarySearch.indexRange(ms2RtRangeStart, ms2RtRangeEnd,
        ms2Scans, Scan::getRetentionTime);
    final var threeMs2Cycles = ms2CycleIndices.sublist(ms2Scans);

    if (threeMs2Cycles.size() < 50 * 3) {
      throw new RuntimeException(
          "Sliding mz window DIA selected, but less than 50 scans in a cycle. Are you sure this is the correct DIA mode?");
    }

    final Map<@Nullable Range<Double>, List<Scan>> groupedByWindow = threeMs2Cycles.stream()
        .filter(s -> s.getMsMsInfo() != null && s.getMsMsInfo().getIsolationWindow() != null)
        .collect(Collectors.groupingBy(s -> s.getMsMsInfo().getIsolationWindow()));

    final var groups = List.copyOf(groupedByWindow.values());
    final Scan[] merged = new Scan[groups.size()];
    WorkSharing.forEach(groups.size(), workers, i -> {
      merged[i] = SpectraMerging.mergeSpectra(groups.get(i), SpectraMerging.defaultMs2MergeTol,
          IntensityMergingType.SUMMED, MergingType.ALL_ENERGIES, null, null, 2,
          SpectraMerging.DEFAULT_CENTER_FUNCTION, null);
    });
    return Arrays.stream(merged).sorted(Comparator.comparing(Scan::getRetentionTime)).toList();
  }

  /**
   * @param relevantMzs requested fragment masses
   * @param tolerance   mass tolerance for uncached traces
   * @return the massogram for each requested fragment mass
   */
  public @NotNull Double2ObjectMap<ModularFeature> getTraces(final double @NotNull [] relevantMzs,
      final @NotNull MZTolerance tolerance) {

    prefetch(List.of(relevantMzs), tolerance);
    final Double2ObjectMap<ModularFeature> result = new Double2ObjectArrayMap<>(relevantMzs.length);
    for (final double mzs : relevantMzs) {
      final ModularFeature series = massograms.get(mzs);
      result.put(mzs, series);
    }

    return result;
  }

  /**
   * @param requests  masses in feature order, ordinary candidates before rescue candidates
   * @param tolerance tolerance used to reserve non-overlapping massogram ranges
   */
  public void prefetch(final @NotNull List<double[]> requests,
      final @NotNull MZTolerance tolerance) {
    final List<Range<Double>> toExtract = new ArrayList<>();
    for (final double[] masses : requests) {
      for (final double mz : masses) {
        if (massograms.get(mz) == null) {
          final Range<Double> range = SpectraMerging.createNewNonOverlappingRange(massograms,
              tolerance.getToleranceRange(mz));
          massograms.put(range, new ModularFeature(dummyFlist, ms2Scans.getFirst().getDataFile(),
              FeatureStatus.DETECTED));
          toExtract.add(range);
        }
      }
    }
    if (toExtract.isEmpty()) {
      return;
    }
    // Reserve in request order, then extract in ascending m/z for the scan's forward-only cursor.
    toExtract.sort(Comparator.comparingDouble(Range::lowerEndpoint));
    final var extract = new ExtractMzRangesIonSeriesFunction(ms2Scans.getFirst().getDataFile(),
        ms2Scans, toExtract, ScanDataType.MASS_LIST, null);
    final BuildingIonSeries[] series = extract.get();
    for (int i = 0; i < series.length; i++) {
      final ModularFeature massogram = massograms.get(RangeUtils.rangeCenter(toExtract.get(i)));
      // Shape decisions use indices into the complete scan cycle, including zero intensities.
      massogram.set(FeatureDataType.class, series[i].toFullIonTimeSeries(storage, ms2Scans));
      FeatureDataUtils.recalculateIonSeriesDependingTypes(massogram,
          FeatureDataUtils.DEFAULT_CENTER_FUNCTION, false);
    }
  }

  public @NotNull SimpleDoubleRange isolationRange(int i) {
    return isolationRanges.get(i);
  }

  public double isolationCenter(int i) {
    return isolationCenters[i];
  }
}
