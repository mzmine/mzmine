package io.github.mzmine.modules.tools.tools_autoparam.estimation;

import io.github.mzmine.datamodel.AcquisitionMode;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class NoiseEstimationEvidenceTest {

  private static @NotNull ParameterEstimationEvidence noiseEvidence(
      final @NotNull ParameterEstimationContext context) {
    final PreparedParameter<?> noise = new PreparedParameter<>(
        OptimizationParameterRegistry.MS1_NOISE, ParameterEstimators.ms1Noise(context));
    return ParameterEstimationEvidence.describe(context, noise);
  }

  @Test
  void measuredZtScanMs2NoiseIsNotDescribedAsDerivedFromMs1() {
    final ParameterEstimationContext context = ParameterEstimationTestData.context(
        ParameterEstimationTestData.sequence()).withMs2EdgeIntensities(
        new double[]{1234.567, 1234.567, 1301.23, 1456.78, 1789.01}, AcquisitionMode.ZTSCAN);
    final ParameterEstimationEvidence evidence = noiseEvidence(context);
    Assertions.assertFalse(evidence.measurements().containsKey("ms2_to_ms1_divisor"));
    Assertions.assertEquals(5d, evidence.measurements().get("ms2_edge_intensity_count"));
    Assertions.assertTrue(evidence.explanation().contains("isolation windows"));
    // the acquisition mode is only shared through the metadata review of the MCP
    Assertions.assertFalse(evidence.toString().contains("ZT Scan"));
  }

  @Test
  void unmeasuredMs2NoiseIsDerivedFromMs1() {
    final ParameterEstimationEvidence evidence = noiseEvidence(
        ParameterEstimationTestData.context(ParameterEstimationTestData.sequence()));
    Assertions.assertTrue(evidence.measurements().containsKey("ms2_to_ms1_divisor"));
    Assertions.assertFalse(evidence.measurements().containsKey("ms2_edge_intensity_count"));
  }
}
