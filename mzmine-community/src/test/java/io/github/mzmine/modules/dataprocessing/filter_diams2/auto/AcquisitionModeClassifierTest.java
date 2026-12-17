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
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.impl.DDAMsMsInfoImpl;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.datamodel.msms.ActivationMethod;
import io.github.mzmine.project.impl.RawDataFileImpl;
import java.util.List;
import javafx.scene.paint.Color;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Classification of synthetic files with isolation windows repeating every cycle.
 */
class AcquisitionModeClassifierTest {

  private static final int CYCLES = 10;

  /**
   * @param windows isolation windows acquired once per cycle, lower and upper m/z. Equal bounds
   *                create an isolation m/z without a window.
   * @return a file with one MS1 scan and one MS2 scan per window in each cycle
   */
  private static @NotNull RawDataFile createFile(@NotNull final List<double[]> windows) {
    return createFile(windows, 0);
  }

  /**
   * @param windows isolation windows acquired once per cycle, lower and upper m/z. Equal bounds
   *                create an isolation m/z without a window.
   * @param shift   m/z shift of the windows per cycle, so they do not repeat
   * @return a file with one MS1 scan and one MS2 scan per window in each cycle
   */
  private static @NotNull RawDataFile createFile(@NotNull final List<double[]> windows,
      final double shift) {
    final RawDataFile file = new RawDataFileImpl("synthetic", null, null, Color.BLACK);
    int scanNumber = 1;
    for (int cycle = 0; cycle < CYCLES; cycle++) {
      file.addScan(createScan(file, scanNumber++, 1, cycle, null));
      for (final double[] window : windows) {
        final double lower = window[0] + cycle * shift;
        final double upper = window[1] + cycle * shift;
        final double center = (lower + upper) / 2;
        final Range<Double> isolation = lower == upper ? null : Range.closed(lower, upper);
        file.addScan(createScan(file, scanNumber++, 2, cycle,
            new DDAMsMsInfoImpl(center, null, null, null, null, 2, ActivationMethod.CID,
                isolation)));
      }
    }
    return file;
  }

  private static @NotNull SimpleScan createScan(@NotNull final RawDataFile file,
      final int scanNumber, final int msLevel, final int cycle,
      @Nullable final DDAMsMsInfoImpl info) {
    return new SimpleScan(file, scanNumber, msLevel, cycle * 0.1f + scanNumber * 0.001f, info,
        new double[0], new double[0], MassSpectrumType.CENTROIDED, PolarityType.POSITIVE, "",
        Range.closed(50d, 1500d));
  }

  @Test
  void narrowWindowsArePrm() {
    final RawDataFile file = createFile(
        List.of(new double[]{299.5, 300.5}, new double[]{399.5, 400.5}, new double[]{498, 502.9}));
    Assertions.assertEquals(AcquisitionMode.PRM, AcquisitionModeClassifier.classify(file, null));
  }

  @Test
  void isolationMzWithoutWindowIsPrm() {
    final RawDataFile file = createFile(List.of(new double[]{300, 300}, new double[]{400, 400}));
    Assertions.assertEquals(AcquisitionMode.PRM, AcquisitionModeClassifier.classify(file, null));
  }

  /**
   * msconvert reports the observed m/z range of Agilent All Ions scans as isolation window, it
   * differs in each scan.
   */
  @Test
  void nonRepeatingAllIonsWindowsAreDia() {
    final RawDataFile file = createFile(
        List.of(new double[]{23.6, 1698.4}, new double[]{20.2, 1698.9}), 0.37);
    Assertions.assertEquals(AcquisitionMode.DIA, AcquisitionModeClassifier.classify(file, null));
  }

  @Test
  void nonRepeatingNarrowWindowsAreDda() {
    final RawDataFile file = createFile(
        List.of(new double[]{299.5, 300.5}, new double[]{399.5, 400.5}), 3.1);
    Assertions.assertEquals(AcquisitionMode.DDA_OR_MS1_ONLY,
        AcquisitionModeClassifier.classify(file, null));
  }

  @Test
  void wideWindowsAreDia() {
    final RawDataFile file = createFile(
        List.of(new double[]{400, 425}, new double[]{425, 450}, new double[]{450, 475}));
    Assertions.assertEquals(AcquisitionMode.DIA, AcquisitionModeClassifier.classify(file, null));
  }
}
