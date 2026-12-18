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

package io.github.mzmine.modules.dataprocessing.filter_diams2;

import com.google.common.collect.Range;
import io.github.mzmine.modules.dataprocessing.filter_diams2.auto.DiaAutoParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrAdvancedParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.FragmentRescue;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.FragmentRescueMode;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.RescueQ1Shape;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.RescueRtFloor;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.ZtScanDiaParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.ZtScanDiaRtPregroupingParameters;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.parametertypes.AdvancedParametersParameter;
import io.github.mzmine.parameters.parametertypes.combowithinput.DefaultOffCustomOption;
import io.github.mzmine.parameters.parametertypes.combowithinput.DefaultOffCustomValue;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnumComboParameter;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * The factories of the DIA parameter sets must set every parameter. All test values differ from
 * the defaults, so a parameter that a factory does not set fails
 * {@link #assertNoDefaultValues(ParameterSet, ParameterSet)}.
 */
class DiaParameterFactoriesTest {

  private static final double MIN_MS1 = 1234d;
  private static final double MIN_MS2 = 321d;
  private static final int CORR_POINTS = 7;
  private static final double MIN_PEARSON = 0.85;
  private static final MZTolerance MZ_TOLERANCE = new MZTolerance(0.0123, 7);
  private static final double CORR_THRESHOLD = 0.05;
  private static final DefaultOffCustomValue<Integer> POINTS_PER_EDGE = new DefaultOffCustomValue<>(
      DefaultOffCustomOption.CUSTOM, 4);
  private static final FragmentRescue RESCUE = new FragmentRescue(FragmentRescueMode.CUSTOM,
      RescueQ1Shape.STRICT, RescueRtFloor.MILD);
  private static final ScanSelection MS2_SCANS = new ScanSelection(2, Range.closed(1f, 10f));

  /**
   * @return RT correlation parameters with non default values
   */
  private static @NotNull DiaMs2RtCorrParameters createRt() {
    return DiaMs2RtCorrParameters.create(MIN_MS1, MIN_MS2, CORR_POINTS, MIN_PEARSON, MZ_TOLERANCE,
        DiaMs2RtCorrAdvancedParameters.create(CORR_THRESHOLD, POINTS_PER_EDGE));
  }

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
   * Asserts that every parameter, also in embedded parameter sets, differs from the default. The
   * option of a {@link ModuleOptionsEnumComboParameter} may equal the default, its parameters are
   * checked.
   *
   * @param created  parameters created by a factory
   * @param defaults default parameters of the same class
   */
  @SuppressWarnings({"rawtypes", "unchecked"})
  private static void assertNoDefaultValues(@NotNull final ParameterSet created,
      @NotNull final ParameterSet defaults) {
    Assertions.assertEquals(defaults.getClass(), created.getClass());
    for (final Parameter<?> parameter : created.getParameters()) {
      final Parameter<?> defaultParameter = defaults.getParameter(parameter);
      if (parameter instanceof ModuleOptionsEnumComboParameter combo) {
        final ModuleOptionsEnumComboParameter defaultCombo = (ModuleOptionsEnumComboParameter) defaultParameter;
        assertNoDefaultValues(combo.getEmbeddedParameters(),
            defaultCombo.getEmbeddedParameters((Enum) combo.getValue()));
        continue;
      }
      Assertions.assertFalse(parameter.valueEquals(defaultParameter),
          () -> "Factory keeps the default of " + parameter.getName() + " in "
              + created.getClass().getSimpleName());
      // advanced parameters are set by the factories, other embedded sets like scan selections are values
      if (parameter instanceof AdvancedParametersParameter<?> embedded
          && defaultParameter instanceof AdvancedParametersParameter<?> defaultEmbedded) {
        assertNoDefaultValues(embedded.getEmbeddedParameters(),
            defaultEmbedded.getEmbeddedParameters());
      }
    }
  }

  @Test
  void rtCorrelationSetsAllParameters() {
    final DiaMs2RtCorrParameters rt = createRt();
    assertNoDefaultValues(rt, new DiaMs2RtCorrParameters().cloneParameterSet());

    Assertions.assertEquals(MIN_MS1, rt.getValue(DiaMs2RtCorrParameters.minMs1Intensity));
    Assertions.assertEquals(MIN_MS2, rt.getValue(DiaMs2RtCorrParameters.minMs2Intensity));
    Assertions.assertEquals(CORR_POINTS, rt.getValue(DiaMs2RtCorrParameters.numCorrPoints));
    Assertions.assertEquals(MIN_PEARSON, rt.getValue(DiaMs2RtCorrParameters.minPearson));
    Assertions.assertEquals(MZ_TOLERANCE,
        rt.getValue(DiaMs2RtCorrParameters.ms2ScanToScanAccuracy));
    final var advanced = rt.getParameter(DiaMs2RtCorrParameters.advanced);
    Assertions.assertTrue(advanced.getValue());
    Assertions.assertEquals(CORR_THRESHOLD,
        advanced.getValueOrDefault(DiaMs2RtCorrAdvancedParameters.correlationThreshold,
            DiaMs2RtCorrAdvancedParameters.DEFAULT_CORR_THRESHOLD));
    Assertions.assertEquals(POINTS_PER_EDGE,
        advanced.getEmbeddedParameters().getValue(DiaMs2RtCorrAdvancedParameters.pointsPerEdge));
  }

  @Test
  void autoSetsAllParameters() {
    final DiaAutoParameters auto = DiaAutoParameters.create(MIN_MS1, MIN_MS2, MZ_TOLERANCE);
    assertNoDefaultValues(auto, new DiaAutoParameters().cloneParameterSet());

    Assertions.assertEquals(MIN_MS1, auto.getValue(DiaAutoParameters.minMs1Intensity));
    Assertions.assertEquals(MIN_MS2, auto.getValue(DiaAutoParameters.minMs2Intensity));
    Assertions.assertEquals(MZ_TOLERANCE, auto.getValue(DiaAutoParameters.ms2ScanToScanAccuracy));
  }

  @Test
  void rtCorrelationWithoutAdvancedDisablesThem() {
    final DiaMs2RtCorrParameters rt = DiaMs2RtCorrParameters.create(MIN_MS1, MIN_MS2, CORR_POINTS,
        MIN_PEARSON, MZ_TOLERANCE, null);
    Assertions.assertFalse(rt.getValue(DiaMs2RtCorrParameters.advanced));
  }

  @Test
  void slidingPregroupingSetsAllParameters() {
    final DiaMs2RtCorrParameters rt = createRt();
    final ZtScanDiaRtPregroupingParameters pregrouping = ZtScanDiaRtPregroupingParameters.create(rt,
        RESCUE);
    assertNoDefaultValues(pregrouping, new ZtScanDiaRtPregroupingParameters().cloneParameterSet());

    Assertions.assertEquals(RESCUE,
        pregrouping.getValue(ZtScanDiaRtPregroupingParameters.fragmentRescue));
    // all RT values but the fragment intensity are copied and restored for the pre-grouping task
    Assertions.assertTrue(ParameterUtils.equalValues(rt,
        ZtScanDiaRtPregroupingParameters.createRtCorrParameters(pregrouping, MIN_MS2), false,
        false));
  }

  @Test
  void slidingMzSetsAllParameters() {
    final ZtScanDiaRtPregroupingParameters pregrouping = ZtScanDiaRtPregroupingParameters.create(
        createRt(), RESCUE);
    final ZtScanDiaParameters sliding = ZtScanDiaParameters.create(MIN_MS2, pregrouping);
    assertNoDefaultValues(sliding, new ZtScanDiaParameters().cloneParameterSet());
    Assertions.assertEquals(MIN_MS2, sliding.getValue(ZtScanDiaParameters.minFragmentIntensity));

    final var pregroupingParameter = sliding.getParameter(ZtScanDiaParameters.pregrouping);
    Assertions.assertEquals(DiaCorrelationOptions.RT_CORRELATION, pregroupingParameter.getValue());
    Assertions.assertInstanceOf(ZtScanDiaRtPregroupingParameters.class,
        pregroupingParameter.getEmbeddedParameters());
    Assertions.assertTrue(
        ParameterUtils.equalValues(pregrouping, pregroupingParameter.getEmbeddedParameters(), false, false));
  }

  @Test
  void builderSetsAllParameters() {
    final ZtScanDiaParameters sliding = ZtScanDiaParameters.create(MIN_MS2,
        ZtScanDiaRtPregroupingParameters.create(createRt(), RESCUE));
    final FeatureListsSelection flists = createFlists();
    final DiaMs2CorrParameters params = DiaMs2CorrParameters.create(flists, MS2_SCANS,
        DiaCorrelationOptions.SLIDING_MZ, sliding);
    assertNoDefaultValues(params, new DiaMs2CorrParameters().cloneParameterSet());

    Assertions.assertEquals(flists, params.getValue(DiaMs2CorrParameters.flists));
    Assertions.assertNotSame(flists, params.getValue(DiaMs2CorrParameters.flists));
    // the parameter rebuilds the scan selection, compare after the same round trip
    final var expectedScans = DiaMs2CorrParameters.ms2ScanSelection.cloneParameter();
    expectedScans.setValue(MS2_SCANS);
    Assertions.assertTrue(
        expectedScans.valueEquals(params.getParameter(DiaMs2CorrParameters.ms2ScanSelection)));
    final var algorithm = params.getParameter(DiaMs2CorrParameters.algorithm);
    Assertions.assertEquals(DiaCorrelationOptions.SLIDING_MZ, algorithm.getValue());
    Assertions.assertTrue(
        ParameterUtils.equalValues(sliding, algorithm.getEmbeddedParameters(), false, false));
  }
}
