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
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaCorrelationOptions;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrAdvancedParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.DiaSlidingMzParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.SlidingRtPregroupingParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.parametertypes.combowithinput.DefaultOffCustomOption;
import io.github.mzmine.parameters.parametertypes.combowithinput.DefaultOffCustomValue;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class DiaAutoModuleTest {

  // user values, all differ from the defaults
  private static final double MIN_MS1 = 1234d;
  private static final double MIN_MS2 = 321d;
  private static final MZTolerance MZ_TOLERANCE = new MZTolerance(0.0123, 7);
  private static final ScanSelection MS2_SCANS = new ScanSelection(2, Range.closed(1f, 10f));

  /**
   * @return feature list selection that differs from the default
   */
  private static @NotNull FeatureListsSelection createFlists() {
    final FeatureListsSelection flists = new FeatureListsSelection(
        FeatureListsSelectionType.NAME_PATTERN);
    flists.setNamePattern("*dia*");
    return flists;
  }

  /**
   * Sets the user values of the auto option without the factories. The RT correlation parameters
   * share these parameters.
   *
   * @param params auto or RT correlation parameters to fill
   */
  private static void setUserValues(@NotNull final ParameterSet params) {
    params.setParameter(DiaAutoParameters.minMs1Intensity, MIN_MS1);
    params.setParameter(DiaAutoParameters.minMs2Intensity, MIN_MS2);
    params.setParameter(DiaAutoParameters.ms2ScanToScanAccuracy, MZ_TOLERANCE);
  }

  /**
   * @param option the algorithm
   * @return builder parameters with the user values but without the algorithm parameters
   */
  private static @NotNull DiaMs2CorrParameters createBuilder(
      @NotNull final DiaCorrelationOptions option) {
    final DiaMs2CorrParameters parameters = (DiaMs2CorrParameters) new DiaMs2CorrParameters().cloneParameterSet();
    parameters.setParameter(DiaMs2CorrParameters.flists, createFlists());
    parameters.setParameter(DiaMs2CorrParameters.ms2ScanSelection, MS2_SCANS);
    parameters.getParameter(DiaMs2CorrParameters.algorithm).setValue(option);
    return parameters;
  }

  /**
   * @return builder parameters with auto selected and user values in all parameters
   */
  private static @NotNull DiaMs2CorrParameters createAutoParameters() {
    final DiaMs2CorrParameters parameters = createBuilder(DiaCorrelationOptions.AUTO);
    final ParameterSet auto = parameters.getParameter(DiaMs2CorrParameters.algorithm)
        .getEmbeddedParameters();
    Assertions.assertInstanceOf(DiaAutoParameters.class, auto);
    setUserValues(auto);
    return parameters;
  }

  /**
   * @param auto the auto parameters
   * @param sliding true for the sliding route
   * @return the resolved parameters
   */
  private static @NotNull DiaMs2CorrParameters resolve(@NotNull final DiaMs2CorrParameters auto,
      final boolean sliding) {
    return DiaAutoModule.createResolvedParameters(auto,
        auto.getParameter(DiaMs2CorrParameters.algorithm).getEmbeddedParameters(), sliding);
  }

  @Test
  void detectsSciexByFileTypeOrInstrumentModel() {
    Assertions.assertTrue(AcquisitionModeClassifier.isSciex("sample.wiff", null));
    Assertions.assertTrue(AcquisitionModeClassifier.isSciex("sample.WIFF2", "Orbitrap Exploris 480"));
    Assertions.assertTrue(AcquisitionModeClassifier.isSciex("sample.mzML", "ZenoTOF 7600"));
    Assertions.assertTrue(AcquisitionModeClassifier.isSciex("sample.mzML", "TripleTOF 6600"));
    Assertions.assertTrue(AcquisitionModeClassifier.isSciex("sample.mzML", "SCIEX instrument model"));
    Assertions.assertFalse(AcquisitionModeClassifier.isSciex("sample.mzML", "Orbitrap Exploris 480"));
    Assertions.assertFalse(AcquisitionModeClassifier.isSciex("sample.mzML", null));
  }

  @Test
  void fallbackUsesRtDefaultsWithUserValues() {
    final DiaMs2CorrParameters auto = createAutoParameters();
    final DiaMs2CorrParameters resolved = resolve(auto, false);

    // expected built without the factories
    final DiaMs2CorrParameters expected = createBuilder(DiaCorrelationOptions.RT_CORRELATION);
    final ParameterSet expectedRt = expected.getParameter(DiaMs2CorrParameters.algorithm)
        .getEmbeddedParameters();
    setUserValues(expectedRt);
    // RT correlation defaults
    expectedRt.setParameter(DiaMs2RtCorrParameters.numCorrPoints, 5);
    expectedRt.setParameter(DiaMs2RtCorrParameters.minPearson, 0.8);
    expectedRt.setParameter(DiaMs2RtCorrParameters.advanced, false);
    Assertions.assertTrue(ParameterUtils.equalValues(expected, resolved, false, false));

    final var algorithm = resolved.getParameter(DiaMs2CorrParameters.algorithm);
    Assertions.assertEquals(DiaCorrelationOptions.RT_CORRELATION, algorithm.getValue());
    Assertions.assertInstanceOf(DiaMs2RtCorrParameters.class, algorithm.getEmbeddedParameters());

    // input stays untouched and changes to it do not reach the resolved parameters
    Assertions.assertEquals(DiaCorrelationOptions.AUTO,
        auto.getParameter(DiaMs2CorrParameters.algorithm).getValue());
    auto.getParameter(DiaMs2CorrParameters.algorithm).getEmbeddedParameters()
        .setParameter(DiaAutoParameters.minMs1Intensity, 1d);
    auto.getValue(DiaMs2CorrParameters.flists).setNamePattern("changed");
    Assertions.assertTrue(ParameterUtils.equalValues(expected, resolved, false, false));
  }

  @Test
  void slidingUsesFixedPregroupingParameters() {
    final DiaMs2CorrParameters auto = createAutoParameters();
    final DiaMs2CorrParameters resolved = resolve(auto, true);

    // expected built without the factories
    final DiaMs2CorrParameters expected = createBuilder(DiaCorrelationOptions.SLIDING_MZ);
    final ParameterSet expectedPregrouping = expected.getParameter(DiaMs2CorrParameters.algorithm)
        .getEmbeddedParameters().getParameter(DiaSlidingMzParameters.pregrouping)
        .setOptionGetParameters(DiaCorrelationOptions.RT_CORRELATION);
    expectedPregrouping.setParameter(DiaMs2RtCorrParameters.minMs1Intensity, MIN_MS1);
    expected.getParameter(DiaMs2CorrParameters.algorithm).getEmbeddedParameters()
        .setParameter(DiaSlidingMzParameters.minFragmentIntensity, MIN_MS2);
    expectedPregrouping.setParameter(DiaMs2RtCorrParameters.ms2ScanToScanAccuracy, MZ_TOLERANCE);
    // decision: the agreed fixed values as literals, rescue is meant to change with the constant
    expectedPregrouping.setParameter(DiaMs2RtCorrParameters.numCorrPoints, 3);
    expectedPregrouping.setParameter(DiaMs2RtCorrParameters.minPearson, 0.6);
    expectedPregrouping.setParameter(DiaMs2RtCorrParameters.advanced, true);
    final ParameterSet expectedAdvanced = expectedPregrouping.getParameter(
        DiaMs2RtCorrParameters.advanced).getEmbeddedParameters();
    expectedAdvanced.setParameter(DiaMs2RtCorrAdvancedParameters.correlationThreshold, true,
        0.0001);
    expectedAdvanced.setParameter(DiaMs2RtCorrAdvancedParameters.pointsPerEdge,
        new DefaultOffCustomValue<>(DefaultOffCustomOption.CUSTOM, 1));
    expectedPregrouping.setParameter(SlidingRtPregroupingParameters.fragmentRescue,
        DiaAutoModule.SLIDING_FRAGMENT_RESCUE);

    Assertions.assertTrue(ParameterUtils.equalValues(expected, resolved, false, false));

    final var algorithm = resolved.getParameter(DiaMs2CorrParameters.algorithm);
    Assertions.assertEquals(DiaCorrelationOptions.SLIDING_MZ, algorithm.getValue());
    final var pregroupingParam = algorithm.getEmbeddedParameters()
        .getParameter(DiaSlidingMzParameters.pregrouping);
    Assertions.assertEquals(DiaCorrelationOptions.RT_CORRELATION, pregroupingParam.getValue());
    Assertions.assertInstanceOf(SlidingRtPregroupingParameters.class,
        pregroupingParam.getEmbeddedParameters());
    Assertions.assertEquals(createFlists(), resolved.getValue(DiaMs2CorrParameters.flists));
  }
}
