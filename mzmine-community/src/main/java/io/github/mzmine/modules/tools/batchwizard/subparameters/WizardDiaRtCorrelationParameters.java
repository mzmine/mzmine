package io.github.mzmine.modules.tools.batchwizard.subparameters;

import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.DoubleParameter;
import io.github.mzmine.parameters.parametertypes.IntegerParameter;
import java.text.DecimalFormat;
import org.jetbrains.annotations.NotNull;

/**
 * RT correlation option of the DIA pseudo MS2 algorithm in the DIA wizard workflows.
 */
public class WizardDiaRtCorrelationParameters extends SimpleParameterSet {

  public static final DoubleParameter minPearson = new DoubleParameter(
      "Minimum DIA correlation coefficient",
      "Pearson correlation coefficient of the MS1 precursor shape and the MS2 fragment ion shape.",
      new DecimalFormat("0.00"), 0.8);

  public static final IntegerParameter minCorrelatedPoints = new IntegerParameter(
      "Minimum DIA correlated points",
      "Minimum number of correlated points between MS1 and MS2 ions for pearson correlation.", 5, 3,
      Integer.MAX_VALUE);

  public WizardDiaRtCorrelationParameters() {
    super(minPearson, minCorrelatedPoints);
  }

  /**
   * Sets every parameter, add new parameters here so all callers set them.
   *
   * @param minPearson          minimum pearson correlation
   * @param minCorrelatedPoints minimum correlated points
   * @return parameters with all values set
   */
  public static @NotNull WizardDiaRtCorrelationParameters create(final double minPearson,
      final int minCorrelatedPoints) {
    final WizardDiaRtCorrelationParameters params = (WizardDiaRtCorrelationParameters) new WizardDiaRtCorrelationParameters().cloneParameterSet();
    params.setParameter(WizardDiaRtCorrelationParameters.minPearson, minPearson);
    params.setParameter(WizardDiaRtCorrelationParameters.minCorrelatedPoints, minCorrelatedPoints);
    return params;
  }
}
