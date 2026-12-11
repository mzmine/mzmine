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
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.msms.MsMsInfo;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class DiaSlidingMzModuleTest {

  @Test
  void dropsIncompleteAndOutOfRtWindowsAndSortsByIsolation() {
    // isolation lower bound, then RTs of the window in three cycles
    final List<Scan> w100 = window(100, 1.0f, 2.0f, 3.0f);
    final List<Scan> w101 = window(101, 1.1f, 2.1f, 3.1f);
    final List<Scan> w102 = window(102, 1.2f, 2.2f); // missing in one cycle
    // only acquired at later RTs, isolation order places it before w104
    final List<Scan> w103 = window(103, 2.5f, 3.5f, 4.5f);
    final List<Scan> w104 = window(104, 1.4f, 2.4f, 3.4f);

    final var groups = DiaSlidingMzModule.cleanWindowGroups(List.of(w104, w102, w100, w103, w101));

    Assertions.assertEquals(List.of(w100, w101, w104), groups);
  }

  /**
   * @param lowerMz isolation window lower bound
   * @param rts     retention times of the window's scans
   * @return the scans of one isolation window
   */
  private static @NotNull List<Scan> window(final double lowerMz, final float... rts) {
    final MsMsInfo info = Mockito.mock(MsMsInfo.class);
    Mockito.when(info.getIsolationWindow()).thenReturn(Range.closed(lowerMz, lowerMz + 1));
    final Scan[] scans = new Scan[rts.length];
    for (int i = 0; i < rts.length; i++) {
      scans[i] = Mockito.mock(Scan.class);
      Mockito.when(scans[i].getRetentionTime()).thenReturn(rts[i]);
      Mockito.when(scans[i].getMsMsInfo()).thenReturn(info);
    }
    return List.of(scans);
  }
}
