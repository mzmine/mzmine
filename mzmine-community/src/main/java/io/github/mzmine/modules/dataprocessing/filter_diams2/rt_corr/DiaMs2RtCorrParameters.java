/*
 * Copyright (c) 2004-2025 The mzmine Development Team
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

import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.impl.IonMobilitySupport;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.AdvancedParametersParameter;
import io.github.mzmine.parameters.parametertypes.DoubleParameter;
import io.github.mzmine.parameters.parametertypes.IntegerParameter;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.MZToleranceParameter;
import io.github.mzmine.parameters.parametertypes.tolerances.ToleranceType;
import java.text.DecimalFormat;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class DiaMs2RtCorrParameters extends SimpleParameterSet {

  public static final DoubleParameter minMs1Intensity = new DoubleParameter(
      "Minimum feature intensity",
      "The minimum MS1 intensity of a feature to be considered to build a pseudo MS2 spectrum.",
      MZmineCore.getConfiguration().getIntensityFormat(), 5E3);

  public static final DoubleParameter minMs2Intensity = new DoubleParameter(
      "Minimum fragment intensity", "Minimum intensity of fragment ions to be considered.",
      MZmineCore.getConfiguration().getIntensityFormat(), 1E3);

  public static final IntegerParameter numCorrPoints = new IntegerParameter(
      "Number of correlated points",
      "The number of points to be correlated in MS1 and MS2 features.\n"
          + "Depends on cycle time and chromatographic resolution.", 5);

  public static final DoubleParameter minPearson = new DoubleParameter(
      "Minimum pearson correlation",
      "The minimum pearson correlation (R\\u00B2) between the MS1 and MS2 ion shapes.",
      new DecimalFormat("0.00"), 0.80, 0d, 1d);

  public static final MZToleranceParameter ms2ScanToScanAccuracy = new MZToleranceParameter(
      ToleranceType.SCAN_TO_SCAN, 0.005, 15);

  public static final AdvancedParametersParameter<DiaMs2RtCorrAdvancedParameters> advanced = new AdvancedParametersParameter<>(
      new DiaMs2RtCorrAdvancedParameters(), false);

  public DiaMs2RtCorrParameters() {
    super(minMs1Intensity, minMs2Intensity, numCorrPoints, minPearson, ms2ScanToScanAccuracy,
        advanced);
  }

  /**
   * Sets every parameter, add new parameters here so all callers set them.
   *
   * @param minMs1Intensity       minimum MS1 feature intensity
   * @param minMs2Intensity       minimum fragment intensity
   * @param numCorrPoints         number of correlated points
   * @param minPearson            minimum pearson correlation
   * @param ms2ScanToScanAccuracy scan to scan m/z tolerance
   * @param advancedParameters    the advanced parameters, null to disable them
   * @return parameters with all values set
   */
  public static @NotNull DiaMs2RtCorrParameters create(final double minMs1Intensity,
      final double minMs2Intensity, final int numCorrPoints, final double minPearson,
      @NotNull final MZTolerance ms2ScanToScanAccuracy,
      @Nullable final DiaMs2RtCorrAdvancedParameters advancedParameters) {
    final DiaMs2RtCorrParameters params = (DiaMs2RtCorrParameters) new DiaMs2RtCorrParameters().cloneParameterSet();
    params.setParameter(DiaMs2RtCorrParameters.minMs1Intensity, minMs1Intensity);
    params.setParameter(DiaMs2RtCorrParameters.minMs2Intensity, minMs2Intensity);
    params.setParameter(DiaMs2RtCorrParameters.numCorrPoints, numCorrPoints);
    params.setParameter(DiaMs2RtCorrParameters.minPearson, minPearson);
    params.setParameter(DiaMs2RtCorrParameters.ms2ScanToScanAccuracy, ms2ScanToScanAccuracy);
    params.setParameter(DiaMs2RtCorrParameters.advanced, advancedParameters != null);
    if (advancedParameters != null) {
      params.getParameter(DiaMs2RtCorrParameters.advanced)
          .setEmbeddedParameters(advancedParameters);
    }
    return params;
  }

  @Override
  public @NotNull IonMobilitySupport getIonMobilitySupport() {
    return IonMobilitySupport.SUPPORTED;
  }

  @Override
  public Map<String, Parameter<?>> getNameParameterMap() {
    // parameters were renamed but stayed the same type
    var nameParameterMap = super.getNameParameterMap();
    // we use the same parameters here so no need to increment the version. Loading will work fine
    nameParameterMap.put("m/z tolerance", getParameter(ms2ScanToScanAccuracy));
    return nameParameterMap;
  }

  @Override
  public void handleLoadedParameters(Map<String, Parameter<?>> loadedParams, int loadedVersion) {
    super.handleLoadedParameters(loadedParams, loadedVersion);

    if (!loadedParams.containsKey(advanced.getName())) {
      setParameter(advanced, false);
    }
  }
}
