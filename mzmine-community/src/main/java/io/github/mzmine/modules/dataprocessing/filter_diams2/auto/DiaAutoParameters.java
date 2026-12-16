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

import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrParameters;
import io.github.mzmine.parameters.impl.IonMobilitySupport;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.DoubleParameter;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.MZToleranceParameter;
import org.jetbrains.annotations.NotNull;

/**
 * Parameters of the auto option. The correlation parameters are set per selected algorithm, see
 * {@link DiaAutoModule}. The parameters are the same as in {@link DiaMs2RtCorrParameters}.
 */
public class DiaAutoParameters extends SimpleParameterSet {

  public static final DoubleParameter minMs1Intensity = DiaMs2RtCorrParameters.minMs1Intensity.cloneParameter();
  public static final DoubleParameter minMs2Intensity = DiaMs2RtCorrParameters.minMs2Intensity.cloneParameter();
  public static final MZToleranceParameter ms2ScanToScanAccuracy = DiaMs2RtCorrParameters.ms2ScanToScanAccuracy.cloneParameter();

  public DiaAutoParameters() {
    super(minMs1Intensity, minMs2Intensity, ms2ScanToScanAccuracy);
  }

  /**
   * Sets every parameter, add new parameters here so all callers set them.
   *
   * @param minMs1Intensity       minimum MS1 feature intensity
   * @param minMs2Intensity       minimum fragment intensity
   * @param ms2ScanToScanAccuracy scan to scan m/z tolerance
   * @return parameters with all values set
   */
  public static @NotNull DiaAutoParameters create(final double minMs1Intensity,
      final double minMs2Intensity, @NotNull final MZTolerance ms2ScanToScanAccuracy) {
    final DiaAutoParameters params = (DiaAutoParameters) new DiaAutoParameters().cloneParameterSet();
    params.setParameter(DiaAutoParameters.minMs1Intensity, minMs1Intensity);
    params.setParameter(DiaAutoParameters.minMs2Intensity, minMs2Intensity);
    params.setParameter(DiaAutoParameters.ms2ScanToScanAccuracy, ms2ScanToScanAccuracy);
    return params;
  }

  @Override
  public @NotNull IonMobilitySupport getIonMobilitySupport() {
    return IonMobilitySupport.SUPPORTED;
  }
}
