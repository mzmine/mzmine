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
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class Ms2NoiseLevelTest {

  private static double[] oneTo(int n) {
    final double[] values = new double[n];
    for (int i = 0; i < n; i++) {
      values[i] = i + 1;
    }
    return values;
  }

  @Test
  void ztScanRepeatedLowValuesUseTheThirdLowestUniqueValue() {
    // the 10th percentile is 10, but only the third unique value is robust
    final double[] edges = {10, 10, 10, 10, 10, 10, 10, 20, 30, 40};
    Assertions.assertEquals(30d,
        RawDataParameterEstimation.estimateAbsoluteMs2NoiseLevel(edges, AcquisitionMode.ZTSCAN));
  }

  @Test
  void ztScanSpreadValuesUseTheTenthPercentile() {
    final double level = RawDataParameterEstimation.estimateAbsoluteMs2NoiseLevel(oneTo(100),
        AcquisitionMode.ZTSCAN);
    Assertions.assertTrue(level > 9d && level < 12d, () -> "expected ~10, was " + level);
  }

  @Test
  void ztScanFewerUniqueValuesUseTheHighest() {
    Assertions.assertEquals(20d,
        RawDataParameterEstimation.estimateAbsoluteMs2NoiseLevel(new double[]{10, 10, 20},
            AcquisitionMode.ZTSCAN));
  }

  @Test
  void narrowWindowDiaUsesTheZtScanEstimate() {
    final double[] edges = {10, 10, 10, 10, 10, 10, 10, 20, 30, 40};
    Assertions.assertEquals(30d, RawDataParameterEstimation.estimateAbsoluteMs2NoiseLevel(edges,
        AcquisitionMode.NARROW_WINDOW_DIA));
  }

  @Test
  void noEdgesWideWindowDiaOrDdaNoEstimate() {
    Assertions.assertNull(RawDataParameterEstimation.estimateAbsoluteMs2NoiseLevel(new double[0],
        AcquisitionMode.ZTSCAN));
    Assertions.assertNull(
        RawDataParameterEstimation.estimateAbsoluteMs2NoiseLevel(oneTo(10), AcquisitionMode.DIA));
    Assertions.assertNull(RawDataParameterEstimation.estimateAbsoluteMs2NoiseLevel(oneTo(10),
        AcquisitionMode.DDA_OR_MS1_ONLY));
  }
}
