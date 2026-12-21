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

import io.github.mzmine.modules.dataprocessing.filter_diams2.auto.DiaAutoModule;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrAdvancedParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrParameters;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.parametertypes.combowithinput.DefaultOffCustomOption;
import io.github.mzmine.parameters.parametertypes.combowithinput.DefaultOffCustomValue;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import java.util.Map;
import org.apache.commons.lang3.ArrayUtils;
import org.jetbrains.annotations.NotNull;

/**
 * RT pre-grouping for sliding Q1 has an additional fragment rescue option.
 */
public final class ZtScanDiaRtPregroupingParameters extends DiaMs2RtCorrParameters {

  public static final FragmentRescueParameter fragmentRescue = new FragmentRescueParameter();

  public ZtScanDiaRtPregroupingParameters() {
    // decision: the minimum fragment intensity is set in DiaSlidingMzParameters
    parameters = ArrayUtils.add(ArrayUtils.removeElement(parameters, minMs2Intensity),
        fragmentRescue);
  }

  /**
   * @param rtPregroupingParameters the RT pre-grouping parameters of the sliding m/z module
   * @param minFragmentIntensity    {@link ZtScanDiaParameters#minFragmentIntensity}
   * @return RT correlation parameters to create the pre-grouping task from
   */
  public static @NotNull DiaMs2RtCorrParameters createRtCorrParameters(
      @NotNull final ParameterSet rtPregroupingParameters, final double minFragmentIntensity) {
    final var adv = rtPregroupingParameters.getParameter(advanced);

    return DiaMs2RtCorrParameters.create(rtPregroupingParameters.getValue(minMs1Intensity),
        minFragmentIntensity, rtPregroupingParameters.getValue(numCorrPoints),
        rtPregroupingParameters.getValue(minPearson),
        rtPregroupingParameters.getValue(ms2ScanToScanAccuracy), adv.getValue()
            ? (io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrAdvancedParameters) adv.getEmbeddedParameters()
            .cloneParameterSet() : null);
  }

  /**
   * Creates the RT pre-grouping with the fixed correlation settings for ZT Scan DIA data, also used
   * by the auto option. Independent of the saved RT correlation settings.
   *
   * @param minMs1Intensity       minimum MS1 feature intensity
   * @param minFragmentIntensity  minimum fragment intensity
   * @param ms2ScanToScanAccuracy scan to scan m/z tolerance
   * @return parameters with all values set
   */
  public static @NotNull ZtScanDiaRtPregroupingParameters createZtScanRtPregroupingDefaults(
      final double minMs1Intensity, final double minFragmentIntensity,
      @NotNull final MZTolerance ms2ScanToScanAccuracy) {

    final DiaMs2RtCorrAdvancedParameters advancedPregrouping = DiaMs2RtCorrAdvancedParameters.create(
        DiaAutoModule.SLIDING_CORRELATION_THRESHOLD,
        new DefaultOffCustomValue<>(DefaultOffCustomOption.CUSTOM,
            DiaAutoModule.SLIDING_POINTS_PER_EDGE));

    final DiaMs2RtCorrParameters rt = DiaMs2RtCorrParameters.create(minMs1Intensity,
        minFragmentIntensity, DiaAutoModule.SLIDING_CORRELATED_POINTS,
        DiaAutoModule.SLIDING_MIN_PEARSON, ms2ScanToScanAccuracy, advancedPregrouping);

    return create(rt, DiaAutoModule.SLIDING_FRAGMENT_RESCUE);
  }

  /**
   * Sets every parameter, add new parameters here so all callers set them.
   *
   * @param rtParameters   the RT correlation parameters, create them with
   *                       {@link DiaMs2RtCorrParameters#create}
   * @param fragmentRescue the fragment rescue of sliding windows
   * @return parameters with all values set
   */
  public static @NotNull ZtScanDiaRtPregroupingParameters create(
      @NotNull final DiaMs2RtCorrParameters rtParameters,
      @NotNull final FragmentRescue fragmentRescue) {
    final ZtScanDiaRtPregroupingParameters params = (ZtScanDiaRtPregroupingParameters) new ZtScanDiaRtPregroupingParameters().cloneParameterSet();
    ParameterUtils.copyParameters(rtParameters, params);
    params.setParameter(ZtScanDiaRtPregroupingParameters.fragmentRescue, fragmentRescue);
    return params;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public void handleLoadedParameters(final @NotNull Map<String, Parameter<?>> loaded,
      final int version) {
    super.handleLoadedParameters(loaded, version);
    if (!loaded.containsKey(fragmentRescue.getName())) {
      setParameter(fragmentRescue, FragmentRescue.OFF);
    }
  }
}
