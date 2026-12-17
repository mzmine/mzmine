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
      "Minimum correlation coefficient",
      "Pearson correlation coefficient of the MS1 precursor shape and the MS2 fragment ion shape.",
      new DecimalFormat("0.00"), 0.8);

  public static final IntegerParameter minCorrelatedPoints = new IntegerParameter(
      "Minimum correlated points",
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
