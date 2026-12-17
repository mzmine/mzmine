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

import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrParameters;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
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
   * @param pregrouping          the RT pre-grouping parameters of the sliding m/z module
   * @param minFragmentIntensity {@link ZtScanDiaParameters#minFragmentIntensity}
   * @return RT correlation parameters to create the pre-grouping task from
   */
  public static @NotNull DiaMs2RtCorrParameters createRtCorrParameters(
      @NotNull final ParameterSet pregrouping, final double minFragmentIntensity) {
    final var adv = pregrouping.getParameter(advanced);
    return DiaMs2RtCorrParameters.create(pregrouping.getValue(minMs1Intensity),
        minFragmentIntensity, pregrouping.getValue(numCorrPoints), pregrouping.getValue(minPearson),
        pregrouping.getValue(ms2ScanToScanAccuracy), adv.getValue()
            ? (io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrAdvancedParameters) adv.getEmbeddedParameters()
            .cloneParameterSet() : null);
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
