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
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.jetbrains.annotations.NotNull;

/**
 * Index of all windows because mzml files from msconvert dont have an ms2 for all zt scan scans. In
 * the ZT scan workflow we first correlate the MS2 fragment ion shape with the MS1 shape. Since the
 * effective isolation window is quite wide, we merge multiple q1 windows along the RT axis to get
 * more stable MS2 eics. The method {@link #getMs2sAroundIsolation(IsolationWindow)} gives us the
 * scan pairings for that. {@link WindowScans#window()} describes the center window and
 * {@link WindowScans#scans()} is an rt-sorted list of scans to be merged. The inner list are the
 * scans from within one cycle.
 */
public class SlidingCycleGroups {

  /**
   * MS2 cycles in between two MS1 scans, ordered by retention time. Each cycle maps the MS2 scans
   * by their quadrupole isolation window.
   */
  private final List<TreeMap<IsolationWindow, Scan>> cycles = new ArrayList<>();

  /**
   * We need an index of all windows because mzml files from msconvert dont have an ms2 for all zt
   * scan scans.
   */
  private final TreeSet<IsolationWindow> windowsIndex = new TreeSet<>(
      Comparator.comparingDouble(w -> w.mzIsolation().lowerEndpoint()));

  /**
   * Controls how many cycles are merged during the RT correlation for sliding mz scan data.
   * <br>
   * n * 2 + 1
   */
  private final int additionalWindowsPerSide = 2;

  /**
   * @param file                   source of the MS1 cycle boundaries
   * @param isolationWindowScanMap scans per window, ordered by retention time
   */
  public SlidingCycleGroups(final @NotNull RawDataFile file,
      final @NotNull Map<IsolationWindow, List<Scan>> isolationWindowScanMap) {
    final List<Scan> ms1s = file.getScanNumbers(1);

    final Map<IsolationWindow, Integer> cursors = new HashMap<>();
    for (int i = 0; i < ms1s.size() - 1; i++) {
      final TreeMap<IsolationWindow, Scan> isolationToMs2Map = new TreeMap<>(
          Comparator.comparingDouble(iw -> iw.mzIsolation().lowerEndpoint()));
      final Range<Float> cycleRtRange = Range.closed(ms1s.get(i).getRetentionTime(),
          ms1s.get(i + 1).getRetentionTime());
      // decision: skip zero-width cycles between MS1 scans with equal RT, as the previous range
      // map did when the following cycle overwrote them.
      if (cycleRtRange.upperEndpoint() > cycleRtRange.lowerEndpoint()) {
        cycles.add(isolationToMs2Map);
      }

      for (final var entry : isolationWindowScanMap.entrySet()) {
        final IsolationWindow window = entry.getKey();
        final List<Scan> scans = entry.getValue();
        int index = cursors.getOrDefault(window, 0);
        // Keep a scan exactly on the shared boundary eligible for both closed cycles.
        while (index < scans.size()
            && scans.get(index).getRetentionTime() < cycleRtRange.lowerEndpoint()) {
          index++;
        }
        cursors.put(window, index);
        if (index < scans.size() && cycleRtRange.contains(scans.get(index).getRetentionTime())) {
          isolationToMs2Map.put(window, scans.get(index));
        }
        windowsIndex.add(window);
      }
    }
  }

  /**
   * Collects the MS2 scans of the center window and of up to {@link #additionalWindowsPerSide}
   * neighbouring isolation windows on each side, so that the scans can be merged into more stable
   * MS2 EICs. Fewer neighbours are included at the edges of the isolation range.
   *
   * @param centerWindow isolation window to collect the neighbouring windows for
   * @return the center window and, for every MS2 cycle in RT order, the scans of the included
   * windows ordered by isolation m/z. A cycle without scans for these windows yields an empty list.
   * The scan list is empty if the center window is not part of the index.
   */
  public @NotNull WindowScans getMs2sAroundIsolation(final @NotNull IsolationWindow centerWindow) {
    List<List<Scan>> result = new ArrayList<>();

    final TreeSet<IsolationWindow> includedWindows = new TreeSet<>(
        Comparator.comparingDouble(w -> w.mzIsolation().lowerEndpoint()));

    if (!windowsIndex.contains(centerWindow)) {
      return new WindowScans(centerWindow, List.of());
    }

    IsolationWindow mergedWindow = centerWindow;
    int extra = 0;
    includedWindows.add(centerWindow);
    var current = centerWindow;
    while (extra < additionalWindowsPerSide) {
      var lower = windowsIndex.lower(current);
      if (lower == null) {
        break;
      }
      includedWindows.add(lower);
      current = lower;
      extra++;
      mergedWindow = mergedWindow.merge(current);
    }
    extra = 0;
    current = centerWindow;
    while (extra < additionalWindowsPerSide) {
      var higher = windowsIndex.higher(current);
      if (higher == null) {
        break;
      }
      includedWindows.add(higher);
      current = higher;
      extra++;
      mergedWindow = mergedWindow.merge(current);
    }

    for (TreeMap<IsolationWindow, Scan> isolationToMs2Map : cycles) {
      List<Scan> pack = new ArrayList<>(includedWindows.size());

      for (IsolationWindow window : includedWindows) {
        Scan scan = isolationToMs2Map.get(window);
        if (scan != null) {
          pack.add(scan);
        }
      }
      result.add(pack);
    }
    return new WindowScans(centerWindow, result);
  }

  public Set<IsolationWindow> getWindowsIndex() {
    return Set.copyOf(windowsIndex);
  }

  public record WindowScans(IsolationWindow window, List<List<Scan>> scans) {

  }
}
