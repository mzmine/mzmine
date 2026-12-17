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

package io.github.mzmine.modules.dataprocessing.filter_diams2.auto;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.AcquisitionMode;
import io.github.mzmine.datamodel.Frame;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.rawfiletypes.InstrumentModelType;
import io.github.mzmine.datamodel.msms.DDAMsMsInfo;
import io.github.mzmine.datamodel.msms.IonMobilityMsMsInfo;
import io.github.mzmine.datamodel.msms.MsMsInfo;
import io.github.mzmine.parameters.parametertypes.combowithinput.MsLevelFilter;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import io.github.mzmine.util.MathUtils;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Logger;
import org.apache.commons.math3.stat.regression.SimpleRegression;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Classifies the MS2 acquisition mode of a raw data file in one pass over its MS2 isolation
 * windows. DIA acquires every window once per MS1 cycle, DDA isolates changing precursors. Windows
 * that repeat in at least half of the MS1 cycles are DIA windows; rare windows, e.g., of a DDA
 * segment in a diaPASEF file, are ignored.
 */
public final class AcquisitionModeClassifier {

  private static final Logger logger = Logger.getLogger(
      AcquisitionModeClassifier.class.getName());

  /**
   * A window repeats if it is acquired in at least this share of the MS1 cycles
   */
  private static final double MIN_REPEATING_CYCLES = 0.5;
  /**
   * DIA if at least this share of all acquisitions are of repeating windows. DIA files measured ≥
   * 0.97, DDA files ≤ 0.05.
   */
  private static final double MIN_DIA_SHARE = 0.5;

  // assumption: same limits as DiaMs2RtCorrTask.isSlidingQuadWindow, applied to the repeating windows
  private static final int MIN_SLIDING_WINDOWS = 30;
  private static final double MAX_SLIDING_MEDIAN_GAP = 0.5;
  private static final double MAX_SLIDING_STEP = 15;
  private static final double MIN_SLIDING_R2 = 0.9;
  /**
   * DIA files with only repeating windows narrower than this are PRM, in 1/100 m/z = 5 Da.
   */
  private static final long MAX_PRM_WIDTH = 500;
  /**
   * Files with only isolation windows at least this wide are DIA even if the windows do not repeat,
   * in 1/100 m/z. Agilent All Ions files converted by msconvert report the observed m/z range of
   * each scan as isolation window. assumption: no DDA or PRM isolates 100 Da.
   */
  private static final long MIN_ALL_IONS_WIDTH = 10_000;

  private static final List<String> SCIEX_MODEL_KEYWORDS = List.of("sciex", "zenotof",
      "tripletof");

  private AcquisitionModeClassifier() {
  }

  /**
   * @param file             the raw data file
   * @param ms2ScanSelection the MS2 scans, null for all MS2 scans
   * @return the acquisition mode of the file. Sliding windows are {@link AcquisitionMode#ZTSCAN}
   * for SCIEX files, otherwise {@link AcquisitionMode#NARROW_WINDOW_DIA}.
   */
  public static @NotNull AcquisitionMode classify(@NotNull final RawDataFile file,
      @Nullable final ScanSelection ms2ScanSelection) {
    final ScanSelection ms2Selection = Objects.requireNonNullElse(ms2ScanSelection,
        new ScanSelection(2));
    final int numMs1 = ms1CycleSelection(ms2Selection).getMatchingScanNumbers(file).length;
    final Map<WindowKey, Integer> counts = countWindows(file, ms2Selection);

    final double minCount = Math.max(2, numMs1 * MIN_REPEATING_CYCLES);
    long acquisitions = 0;
    long repeatingAcquisitions = 0;
    for (final int count : counts.values()) {
      acquisitions += count;
      if (count >= minCount) {
        repeatingAcquisitions += count;
      }
    }
    // ion mobility windows share m/z windows, the sliding and PRM checks only look at m/z
    final List<WindowKey> repeatingIsolations = counts.entrySet().stream()
        .filter(e -> e.getValue() >= minCount && e.getKey() != WindowKey.NONE)
        .map(e -> e.getKey().withoutMobility()).distinct()
        .sorted(Comparator.comparingLong(WindowKey::lower).thenComparingLong(WindowKey::upper))
        .toList();
    final List<WindowKey> repeatingMz = repeatingIsolations.stream().filter(WindowKey::hasMzWindow)
        .toList();

    final long totalAcquisitions = acquisitions;
    final double repeatingShare =
        acquisitions == 0 ? 0 : repeatingAcquisitions / (double) acquisitions;
    final AcquisitionMode mode;
    if (numMs1 == 0) {
      mode = AcquisitionMode.DDA_OR_MS1_ONLY;
    } else if (repeatingShare < MIN_DIA_SHARE) {
      mode = hasOnlyAllIonsWindows(counts.keySet()) ? AcquisitionMode.DIA
          : AcquisitionMode.DDA_OR_MS1_ONLY;
    } else if (hasSlidingWindows(repeatingMz)) {
      mode = isSciex(file) ? AcquisitionMode.ZTSCAN : AcquisitionMode.NARROW_WINDOW_DIA;
    } else if (isPrm(repeatingIsolations)) {
      mode = AcquisitionMode.PRM;
    } else {
      mode = AcquisitionMode.DIA;
    }
    logger.fine(() -> "%s: %s, %.1f %% of %d MS2 acquisitions of windows repeating in %d MS1 cycles, %d repeating m/z windows".formatted(
        file.getName(), mode, repeatingShare * 100, totalAcquisitions, numMs1,
        repeatingMz.size()));
    return mode;
  }

  /**
   * @param file the raw data file
   * @return true for SCIEX wiff and wiff2 files and files with a SCIEX instrument model
   */
  static boolean isSciex(@NotNull final RawDataFile file) {
    return isSciex(file.getAbsoluteFilePath().getName(),
        file.getFileMetadata().get(InstrumentModelType.class));
  }

  /**
   * @param fileName        the file name with extension
   * @param instrumentModel the instrument model from the file metadata, e.g., from mzML
   * @return true for wiff and wiff2 files and SCIEX instrument models
   */
  static boolean isSciex(@NotNull final String fileName, @Nullable final String instrumentModel) {
    final String name = fileName.toLowerCase(Locale.ROOT);
    if (name.endsWith(".wiff") || name.endsWith(".wiff2")) {
      return true;
    }
    if (instrumentModel == null) {
      return false;
    }
    final String model = instrumentModel.toLowerCase(Locale.ROOT);
    return SCIEX_MODEL_KEYWORDS.stream().anyMatch(model::contains);
  }

  /**
   * @param ms2Selection the MS2 scans
   * @return MS1 scans in the same RT and scan number range and polarity as the MS2 selection, so
   * the cycle count matches the selected MS2 scans
   */
  static @NotNull ScanSelection ms1CycleSelection(@NotNull final ScanSelection ms2Selection) {
    // decision: no scan definition, spectrum type and every n-th scan filter, they describe MS2
    // scans and may exclude all MS1 scans
    return new ScanSelection(ms2Selection.getScanNumberRange(), null, ms2Selection.getScanRTRange(),
        null, ms2Selection.getPolarity(), MassSpectrumType.ANY, MsLevelFilter.of(1), null);
  }

  /**
   * @return number of acquisitions per isolation window, frames count once per window
   */
  private static @NotNull Map<WindowKey, Integer> countWindows(@NotNull final RawDataFile file,
      @NotNull final ScanSelection ms2Selection) {
    final Map<WindowKey, Integer> counts = new HashMap<>();
    for (final Scan scan : ms2Selection.getMatchingScans(file)) {
      if (scan instanceof Frame frame) {
        for (final IonMobilityMsMsInfo info : frame.getImsMsMsInfos()) {
          counts.merge(WindowKey.of(info), 1, Integer::sum);
        }
      } else {
        counts.merge(WindowKey.of(scan.getMsMsInfo()), 1, Integer::sum);
      }
    }
    return counts;
  }

  /**
   * @param windows all isolation windows of the MS2 scans
   * @return true if every MS2 scan has an isolation window of at least 100 Da, e.g., all ion
   * fragmentation with the observed m/z range as window
   */
  private static boolean hasOnlyAllIonsWindows(@NotNull final Collection<WindowKey> windows) {
    return !windows.isEmpty() && windows.stream()
        .allMatch(window -> window.upper() - window.lower() >= MIN_ALL_IONS_WIDTH);
  }

  /**
   * Checked after the sliding window check, many contiguous narrow windows are sliding DIA.
   *
   * @param repeatingIsolations distinct repeating m/z isolations, without all ion fragmentation
   * @return true if all repeating isolations are narrower than 5 Da, e.g., targeted precursors.
   * Isolations without a window count as narrow.
   */
  private static boolean isPrm(@NotNull final List<WindowKey> repeatingIsolations) {
    return !repeatingIsolations.isEmpty() && repeatingIsolations.stream()
        .allMatch(window -> window.upper() - window.lower() < MAX_PRM_WIDTH);
  }

  /**
   * @param repeatingMz distinct repeating m/z windows sorted by lower bound
   * @return true if many windows tile the m/z range in linear steps
   */
  private static boolean hasSlidingWindows(@NotNull final List<WindowKey> repeatingMz) {
    final int n = repeatingMz.size();
    if (n < MIN_SLIDING_WINDOWS) {
      return false;
    }
    final double[] gaps = new double[n - 1];
    final SimpleRegression centers = new SimpleRegression(true);
    for (int i = 0; i < n; i++) {
      final WindowKey window = repeatingMz.get(i);
      centers.addData(i, (window.lowerMz() + window.upperMz()) / 2);
      if (i < n - 1) {
        gaps[i] = repeatingMz.get(i + 1).lowerMz() - window.upperMz();
      }
    }
    return MathUtils.calcMedian(gaps) <= MAX_SLIDING_MEDIAN_GAP
        && Math.abs(centers.getSlope()) <= MAX_SLIDING_STEP
        && centers.getRSquare() >= MIN_SLIDING_R2;
  }

  /**
   * Isolation window rounded to 0.01 m/z to count acquisitions. decision: own key instead of
   * {@link io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.IsolationWindow} for
   * cheap hashing of rounded values and the mobility scan range of frames.
   *
   * @param lower         lower m/z bound in 1/100 m/z, the isolation m/z without a window
   * @param upper         upper m/z bound in 1/100 m/z, the isolation m/z without a window
   * @param firstMobility first mobility scan number of ion mobility windows, otherwise -1
   * @param lastMobility  last mobility scan number of ion mobility windows, otherwise -1
   */
  private record WindowKey(long lower, long upper, int firstMobility, int lastMobility) {

    /**
     * All ion fragmentation without isolation, e.g., MSe
     */
    private static final WindowKey NONE = new WindowKey(-1, -1, -1, -1);

    private static @NotNull WindowKey of(@Nullable final MsMsInfo info) {
      if (info == null) {
        return NONE;
      }
      final Range<Double> window = info.getIsolationWindow();
      if (window != null) {
        return new WindowKey(round(window.lowerEndpoint()), round(window.upperEndpoint()), -1, -1);
      }
      if (info instanceof DDAMsMsInfo dda) {
        final long mz = round(dda.getIsolationMz());
        return new WindowKey(mz, mz, -1, -1);
      }
      return NONE;
    }

    private static @NotNull WindowKey of(@NotNull final IonMobilityMsMsInfo info) {
      final WindowKey mz = of((MsMsInfo) info);
      final Range<Integer> mobility = info.getSpectrumNumberRange();
      if (mobility == null) {
        return mz;
      }
      return new WindowKey(mz.lower, mz.upper, mobility.lowerEndpoint(),
          mobility.upperEndpoint());
    }

    private boolean hasMzWindow() {
      return upper > lower;
    }

    private @NotNull WindowKey withoutMobility() {
      return new WindowKey(lower, upper, -1, -1);
    }

    private double lowerMz() {
      return lower / 100d;
    }

    private double upperMz() {
      return upper / 100d;
    }

    private static long round(final double mz) {
      return Math.round(mz * 100);
    }
  }
}
