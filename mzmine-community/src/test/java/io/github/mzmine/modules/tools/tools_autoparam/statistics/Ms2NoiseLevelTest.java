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

import io.github.mzmine.datamodel.AcquisitionMode;
import io.github.mzmine.modules.tools.batchwizard.subparameters.MassDetectorWizardOptions;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class Ms2NoiseLevelTest {

  private static final double MS1_NOISE = 1000d;
  private static final double DERIVED =
      MS1_NOISE / RawDataParameterEstimation.MS1_TO_MS2_NOISE_DIVISOR;

  private static double[] oneTo(int n) {
    final double[] values = new double[n];
    for (int i = 0; i < n; i++) {
      values[i] = i + 1;
    }
    return values;
  }

  private static double absolute(double @NotNull [] edges, @NotNull AcquisitionMode mode) {
    return RawDataParameterEstimation.estimateMs2NoiseLevel(MS1_NOISE,
        MassDetectorWizardOptions.ABSOLUTE_NOISE_LEVEL, edges, mode);
  }

  @Test
  void ztScanRepeatedLowValuesUseTheThirdLowestUniqueValue() {
    // the 10th percentile is 10, but only the third unique value is robust
    final double[] edges = {10, 10, 10, 10, 10, 10, 10, 20, 30, 40};
    Assertions.assertEquals(30d, absolute(edges, AcquisitionMode.ZTSCAN));
  }

  @Test
  void ztScanSpreadValuesUseTheTenthPercentile() {
    final double level = absolute(oneTo(100), AcquisitionMode.ZTSCAN);
    Assertions.assertTrue(level > 9d && level < 12d, () -> "expected ~10, was " + level);
  }

  @Test
  void ztScanFewerUniqueValuesUseTheHighest() {
    Assertions.assertEquals(20d, absolute(new double[]{10, 10, 20}, AcquisitionMode.ZTSCAN));
  }

  @Test
  void narrowWindowDiaUsesTheZtScanEstimate() {
    final double[] edges = {10, 10, 10, 10, 10, 10, 10, 20, 30, 40};
    Assertions.assertEquals(30d, absolute(edges, AcquisitionMode.NARROW_WINDOW_DIA));
  }

  @Test
  void noEdgesWideWindowDiaOrDdaDeriveFromMs1() {
    Assertions.assertEquals(DERIVED, absolute(new double[0], AcquisitionMode.ZTSCAN));
    Assertions.assertEquals(DERIVED, absolute(oneTo(10), AcquisitionMode.DIA));
    Assertions.assertEquals(DERIVED, absolute(oneTo(10), AcquisitionMode.DDA_OR_MS1_ONLY));
  }

  @Test
  void factorDetectorDerivesFromTheMs1Factor() {
    // measured MS2 edges are absolute intensities and never apply to a factor
    Assertions.assertEquals(2d, RawDataParameterEstimation.estimateMs2NoiseLevel(5d,
        MassDetectorWizardOptions.FACTOR_OF_LOWEST_SIGNAL, oneTo(100), AcquisitionMode.ZTSCAN));
  }
}
