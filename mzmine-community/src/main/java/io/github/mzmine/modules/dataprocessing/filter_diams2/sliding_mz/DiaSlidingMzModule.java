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
import io.github.mzmine.datamodel.MergedMassSpectrum.MergingType;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.impl.SimpleMergedMassSpectrum;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaCorrelationModule;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrTask;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.taskcontrol.operations.AbstractTaskSubProcessor;
import io.github.mzmine.taskcontrol.operations.TaskSubProcessor;
import io.github.mzmine.taskcontrol.threadpools.WorkSharing;
import io.github.mzmine.util.MathUtils;
import io.github.mzmine.util.collections.BinarySearch;
import io.github.mzmine.util.collections.BinarySearch.DefaultTo;
import io.github.mzmine.util.collections.IndexRange;
import io.github.mzmine.util.scans.SpectraMerging;
import io.github.mzmine.util.scans.SpectraMerging.IntensityMergingType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Sliding m/z isolation option of the DIA pseudo MS2 builder. The deconvolution is provided by
 * mzmine pro through {@link #registerLogic(SlidingMzLogicFactory)}.
 */
public class DiaSlidingMzModule implements DiaCorrelationModule {

  static final String PRO_REQUIRED = "Sliding m/z window DIA deconvolution requires mzmine pro.";
  private static final AtomicReference<@Nullable SlidingMzLogicFactory> LOGIC = new AtomicReference<>();

  /**
   * Registers the deconvolution, replacing a previous one.
   *
   * @param factory the logic or null to remove it
   */
  public static void registerLogic(final @Nullable SlidingMzLogicFactory factory) {
    LOGIC.set(factory);
  }

  /**
   * @return whether a deconvolution was registered
   */
  public static boolean isLogicAvailable() {
    return LOGIC.get() != null;
  }

  @Override
  public TaskSubProcessor createLogicTask(@NotNull ModularFeatureList flist,
      @NotNull DiaMs2CorrParameters mainParam, @NotNull ParameterSet moduleParam,
      @NotNull DiaMs2CorrTask mainTask) {
    final SlidingMzLogicFactory factory = LOGIC.get();
    if (factory != null) {
      return factory.create(flist, mainParam, moduleParam, mainTask);
    }
    // the parameter check reports this earlier, this covers batches that skip the check
    return new AbstractTaskSubProcessor(mainTask) {
      @Override
      public void process() {
        mainTask.error(PRO_REQUIRED);
      }

      @Override
      public @NotNull String getTaskDescription() {
        return PRO_REQUIRED;
      }

      @Override
      public double getFinishedPercentage() {
        return 0;
      }
    };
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
   * @return merged isolation windows in isolation window and retention-time order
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

    final List<List<Scan>> groups = cleanWindowGroups(groupedByWindow.values());
    final Scan[] merged = new Scan[groups.size()];
    WorkSharing.forEach(groups.size(), workers, i -> {
      merged[i] = SpectraMerging.mergeSpectra(groups.get(i), SpectraMerging.defaultMs2MergeTol,
          IntensityMergingType.SUMMED, MergingType.ALL_ENERGIES, null, null, 2,
          SpectraMerging.DEFAULT_CENTER_FUNCTION, null);
    });
    return List.of(merged);
  }

  /**
   * Drops incomplete windows and orders the rest by isolation window, before they are merged.
   *
   * @param windows scans of each isolation window
   * @return windows in isolation window order, each in RT order of its merged spectrum
   */
  static @NotNull List<List<Scan>> cleanWindowGroups(
      final @NotNull Collection<List<Scan>> windows) {
    // after mzml conversion some isolation windows are missing in single cycles, e.g. 53 instead
    // of 54 windows. keep only windows that were acquired as often as most windows.
    final int medianScans = Math.toIntExact(
        Math.round(MathUtils.calcMedian(windows.stream().mapToDouble(List::size).toArray())));
    final List<List<Scan>> groups = new ArrayList<>(
        windows.stream().filter(w -> w.size() == medianScans)
            .sorted(Comparator.comparingDouble(DiaSlidingMzModule::meanRt)).sorted(
                Comparator.comparingDouble(
                    w -> w.getFirst().getMsMsInfo().getIsolationWindow().lowerEndpoint())).toList());
    for (int i = 0; i < groups.size() - 1; i++) {
      // e.g. after mzml conversion of .wiff (not wiff2), a window may only be acquired at specific
      // RTs, sorting by isolation then places it at the wrong RT. drop it instead of imputing.
      if (meanRt(groups.get(i)) > meanRt(groups.get(i + 1))) {
        groups.remove(i);
        i--;
      }
    }
    return groups;
  }

  /**
   * @param scans scans of one isolation window
   * @return the RT of the merged spectrum, computed like {@link SimpleMergedMassSpectrum}
   */
  private static float meanRt(final @NotNull List<Scan> scans) {
    float sum = 0f;
    for (final Scan scan : scans) {
      sum += scan.getRetentionTime();
    }
    return sum / scans.size();
  }

  @Override
  public @NotNull String getName() {
    return "Sliding m/z isolation";
  }

  @Override
  public @Nullable Class<? extends ParameterSet> getParameterSetClass() {
    return DiaSlidingMzParameters.class;
  }
}
