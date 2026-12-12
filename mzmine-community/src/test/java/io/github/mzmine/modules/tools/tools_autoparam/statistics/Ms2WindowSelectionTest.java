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
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.datamodel.msms.ActivationMethod;
import io.github.mzmine.datamodel.msms.DIAMsMsInfoImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.paint.Color;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class Ms2WindowSelectionTest {

  private static @NotNull Scan ms2(@NotNull RawDataFile file, int scanNumber, double lower,
      double upper, double intensity) {
    return new SimpleScan(file, scanNumber, 2, scanNumber * 0.01f,
        new DIAMsMsInfoImpl(30f, null, 2, ActivationMethod.CID, Range.closed(lower, upper)),
        new double[]{(lower + upper) / 2}, new double[]{intensity}, MassSpectrumType.CENTROIDED,
        PolarityType.POSITIVE, "", Range.closed(50d, 1000d));
  }

  private static boolean isWindow(@NotNull List<Scan> scans, double lower, double upper) {
    return scans.stream().allMatch(
        scan -> scan.getMsMsInfo().getIsolationWindow().equals(Range.closed(lower, upper)));
  }

  @Test
  void selectsTheWindowsWithTheHighestTotalTic() throws Exception {
    final RawDataFile file = new RawDataFileImpl("dia", null, null, Color.BLACK);
    final List<Scan> scans = new ArrayList<>();
    for (int cycle = 0; cycle < 10; cycle++) {
      // the single most intense spectrum is in window 1, but window 2 has the highest TIC
      scans.add(ms2(file, cycle * 4, 100, 125, cycle == 5 ? 1E7 : 10));
      scans.add(ms2(file, cycle * 4 + 1, 125, 150, 2E6));
      scans.add(ms2(file, cycle * 4 + 2, 150, 175, 1E3));
      scans.add(ms2(file, cycle * 4 + 3, 175, 200, 1E5));
    }

    final List<List<Scan>> selected = Ms2WindowSelection.select(scans, 3);

    Assertions.assertEquals(3, selected.size());
    Assertions.assertTrue(isWindow(selected.get(0), 125, 150));
    Assertions.assertTrue(isWindow(selected.get(1), 100, 125));
    Assertions.assertTrue(isWindow(selected.get(2), 175, 200));
    for (final List<Scan> window : selected) {
      Assertions.assertEquals(10, window.size());
      // acquisition order is kept for the chromatograms
      for (int i = 1; i < window.size(); i++) {
        Assertions.assertTrue(
            window.get(i).getRetentionTime() > window.get(i - 1).getRetentionTime());
      }
    }
  }

  @Test
  void fewerWindowsThanRequestedSelectAll() throws Exception {
    final RawDataFile file = new RawDataFileImpl("dia", null, null, Color.BLACK);
    final List<Scan> scans = List.of(ms2(file, 0, 100, 125, 10), ms2(file, 1, 125, 150, 20));
    Assertions.assertEquals(2, Ms2WindowSelection.select(scans, 3).size());
  }

  @Test
  void noMs2ScansSelectNothing() {
    Assertions.assertTrue(Ms2WindowSelection.select(List.of(), 3).isEmpty());
  }
}
