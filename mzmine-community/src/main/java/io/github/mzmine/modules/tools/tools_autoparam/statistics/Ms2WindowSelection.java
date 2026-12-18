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

package io.github.mzmine.modules.tools.tools_autoparam.statistics;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.msms.MsMsInfo;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Selects the MS2 scans of the DIA isolation windows with the highest total ion current. A DIA
 * window is acquired once per cycle, so its scans form a series like the MS1 scans, and the MS2
 * statistics, e.g., the noise level, can be computed from it like from the MS1 scans.
 * <p>
 * decision: the summed TIC of a window instead of comparing base peaks or saturation, a single pass
 * over the scan headers, also for thousands of ZT Scan windows.
 */
public final class Ms2WindowSelection {

  /**
   * Number of windows per file. decision: more than one window, so a single window with few
   * fragment isotopes does not decide the MS2 estimate
   */
  public static final int NUM_WINDOWS = 3;

  private Ms2WindowSelection() {
  }

  /**
   * @param file     a non-ion mobility DIA file
   * @param polarity only MS2 scans of this polarity, {@link PolarityType#ANY} for all
   * @return the MS2 scans of the {@link #NUM_WINDOWS} windows with the highest summed TIC, one list
   * in acquisition order per window, highest TIC first. Empty if there are no MS2 scans
   */
  public static @NotNull List<List<Scan>> select(@NotNull final RawDataFile file,
      @NotNull final PolarityType polarity) {
    return select(new ScanSelection(2, polarity).getMatchingScans(file.getScans()), NUM_WINDOWS);
  }

  /**
   * @param ms2Scans   the MS2 scans in acquisition order
   * @param numWindows the maximum number of windows
   * @return the scans of the windows with the highest summed TIC, one list in acquisition order per
   * window, highest TIC first
   */
  static @NotNull List<List<Scan>> select(@NotNull final List<? extends Scan> ms2Scans,
      final int numWindows) {
    final Map<WindowKey, List<Scan>> windows = new HashMap<>();
    final Map<WindowKey, Double> tics = new HashMap<>();
    for (final Scan scan : ms2Scans) {
      final WindowKey key = WindowKey.of(scan.getMsMsInfo());
      windows.computeIfAbsent(key, _ -> new ArrayList<>()).add(scan);
      tics.merge(key, scan.getTIC(), Double::sum);
    }
    return tics.entrySet().stream()
        .sorted(Map.Entry.<WindowKey, Double>comparingByValue().reversed()).limit(numWindows)
        .map(entry -> windows.get(entry.getKey())).toList();
  }

  /**
   * Isolation window rounded to 0.01 m/z, the same rounding as the acquisition mode classifier.
   * Scans without an isolation window, e.g., all ion fragmentation, share one key.
   *
   * @param lower lower bound in 1/100 m/z
   * @param upper upper bound in 1/100 m/z
   */
  private record WindowKey(long lower, long upper) {

    private static final WindowKey NONE = new WindowKey(-1, -1);

    private static @NotNull WindowKey of(@Nullable final MsMsInfo info) {
      if (info == null) {
        return NONE;
      }
      final Range<Double> window = info.getIsolationWindow();
      if (window == null) {
        return NONE;
      }
      return new WindowKey(Math.round(window.lowerEndpoint() * 100),
          Math.round(window.upperEndpoint() * 100));
    }
  }
}
