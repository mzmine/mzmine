package io.github.mzmine.modules.tools.tools_autoparam.optimizer.execution;

import io.github.mzmine.modules.tools.tools_autoparam.estimation.OptimizationParameterRegistry;
import io.github.mzmine.modules.tools.tools_autoparam.estimation.ParameterDefinition;
import io.github.mzmine.modules.tools.tools_autoparam.estimation.ParameterEstimate;
import io.github.mzmine.modules.tools.tools_autoparam.estimation.PreparedParameter;
import io.github.mzmine.modules.tools.tools_autoparam.estimation.ValueOrigin;
import io.github.mzmine.modules.tools.tools_autoparam.estimation.domain.DoubleSearchDomain;
import io.github.mzmine.modules.tools.tools_autoparam.estimation.domain.SearchScale;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.moeaframework.core.Solution;
import org.moeaframework.core.variable.RealVariable;

class IndexedParameterRoundingTest {

  @SuppressWarnings("unchecked")
  private static final ParameterDefinition<Double> HEIGHT_DEFINITION =
      (ParameterDefinition<Double>) OptimizationParameterRegistry.allSolutions()
      .stream().filter(definition -> definition.name().equals("Min height"))
      .findFirst().orElseThrow();

  private static final IndexedParameter<Double> HEIGHT = new IndexedParameter<>(
      new PreparedParameter<>(HEIGHT_DEFINITION,
          new ParameterEstimate<>(5000d, ValueOrigin.RAW_DATA,
              new DoubleSearchDomain(2320d, 1E6d, SearchScale.LOGARITHMIC,
                  DoubleSearchDomain.INTENSITY_PATTERN))), 0);

  private static @NotNull Solution candidate(final double height) {
    final Solution solution = new Solution(1, 1);
    HEIGHT.initialize(solution);
    ((RealVariable) solution.getVariable(0)).setValue(height);
    return solution;
  }

  @Test
  void candidatesAreEvaluatedShownAndAppliedRounded() {
    final Solution candidate = candidate(23456.7);
    Assertions.assertEquals(23000d, HEIGHT.value(candidate));
    Assertions.assertEquals("23000.0", HEIGHT.formatValue(candidate));
  }

  @Test
  void candidatesRoundingToTheSameValueShareTheirCoordinate() {
    Assertions.assertEquals(HEIGHT.effectiveCoordinate(candidate(23456.7)),
        HEIGHT.effectiveCoordinate(candidate(23389.1)));
    Assertions.assertNotEquals(HEIGHT.effectiveCoordinate(candidate(23456.7)),
        HEIGHT.effectiveCoordinate(candidate(23656.7)));
  }

  @Test
  void candidatesRoundedPastABoundStayInTheDomain() {
    Assertions.assertEquals(2320d, HEIGHT.value(candidate(2340d)));
  }

  @Test
  void nativeValuesAreShownExactly() {
    Assertions.assertEquals("2345.67", HEIGHT.formatNativeValue(2345.67));
  }
}
