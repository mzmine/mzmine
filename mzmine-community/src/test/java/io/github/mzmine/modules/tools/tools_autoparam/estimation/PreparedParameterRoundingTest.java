package io.github.mzmine.modules.tools.tools_autoparam.estimation;

import io.github.mzmine.modules.tools.tools_autoparam.estimation.domain.DoubleSearchDomain;
import io.github.mzmine.modules.tools.tools_autoparam.estimation.domain.MappedSearchDomain;
import io.github.mzmine.modules.tools.tools_autoparam.estimation.domain.SearchScale;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance.Unit;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class PreparedParameterRoundingTest {

  private static final DoubleSearchDomain HEIGHTS = new DoubleSearchDomain(1d, 1E9d,
      SearchScale.LOGARITHMIC, DoubleSearchDomain.INTENSITY_PATTERN);

  private static @NotNull MappedSearchDomain<RTTolerance> minutes() {
    return new MappedSearchDomain<>(new DoubleSearchDomain(0.001, 1, SearchScale.LINEAR, "0.000"),
        RTTolerance::getToleranceInMinutes, value -> new RTTolerance((float) value, Unit.MINUTES));
  }

  @Test
  void domainRoundsToItsPatternAndShowsTheExactValue() {
    Assertions.assertEquals(2300d, HEIGHTS.round(2345.67891));
    Assertions.assertEquals("2345.67891", HEIGHTS.format(2345.67891), "shown exactly");
    Assertions.assertEquals(HEIGHTS.round(2345.67891), HEIGHTS.round(HEIGHTS.round(2345.67891)),
        "rounding is stable");
  }

  @Test
  void smallValuesAreNeverRoundedToZero() {
    final DoubleSearchDomain rt = new DoubleSearchDomain(0, 1, SearchScale.LINEAR, "0.000");
    Assertions.assertEquals(0.0002, rt.round(0.0002));
    Assertions.assertEquals(0d, rt.round(0d));
  }

  @Test
  void domainWithoutPatternKeepsEveryDigit() {
    final DoubleSearchDomain exact = new DoubleSearchDomain(1d, 1E9d, SearchScale.LOGARITHMIC);
    Assertions.assertEquals(2345.67891, exact.round(2345.67891));
    Assertions.assertEquals("2345.67891", exact.format(2345.67891));
  }

  @Test
  void measuredEstimatesAreRounded() {
    final PreparedParameter<Double> height = new PreparedParameter<>(
        OptimizationParameterRegistry.MINIMUM_FEATURE_HEIGHT,
        new ParameterEstimate<>(2345.67891, ValueOrigin.RAW_DATA, HEIGHTS));
    Assertions.assertEquals(2300d, height.initialValue());

    final PreparedParameter<RTTolerance> fwhm = new PreparedParameter<>(
        OptimizationParameterRegistry.FWHM,
        new ParameterEstimate<>(new RTTolerance(0.02537f, Unit.MINUTES), ValueOrigin.RAW_DATA,
            minutes()));
    Assertions.assertEquals(0.025f, fwhm.initialValue().getTolerance());
    Assertions.assertEquals(Unit.MINUTES, fwhm.initialValue().getUnit());
  }

  @Test
  void roundingPastABoundIsClampedBackIntoTheDomain() {
    final DoubleSearchDomain noise = new DoubleSearchDomain(2320d, 1E6d, SearchScale.LOGARITHMIC,
        DoubleSearchDomain.INTENSITY_PATTERN);
    final PreparedParameter<Double> height = new PreparedParameter<>(
        OptimizationParameterRegistry.MINIMUM_FEATURE_HEIGHT,
        new ParameterEstimate<>(2340d, ValueOrigin.RAW_DATA, noise));
    Assertions.assertEquals(2320d, height.initialValue());
  }

  @Test
  void presetsAndDefaultsAreKeptExactly() {
    final PreparedParameter<Double> height = new PreparedParameter<>(
        OptimizationParameterRegistry.MINIMUM_FEATURE_HEIGHT,
        new ParameterEstimate<>(2345.67891, ValueOrigin.PRESET_DEFAULT, HEIGHTS));
    Assertions.assertEquals(2345.67891, height.initialValue());

    final PreparedParameter<RTTolerance> fwhm = new PreparedParameter<>(
        OptimizationParameterRegistry.FWHM,
        new ParameterEstimate<>(new RTTolerance(0.02537f, Unit.MINUTES), ValueOrigin.HEURISTIC,
            minutes()));
    Assertions.assertEquals(0.02537f, fwhm.initialValue().getTolerance());
  }
}
