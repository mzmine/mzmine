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

import io.github.mzmine.project.ProjectService;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaCorrelationOptions;
import io.github.mzmine.modules.dataprocessing.filter_diams2.auto.DiaAutoModule;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrAdvancedParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrParameters;
import io.github.mzmine.parameters.ParameterSet;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ZtScanDiaParametersTest {

  @Test
  void parameterCheckRequiresRegisteredLogic() {
    ZtScanDiaModule.registerLogic(null);
    final List<String> errors = new ArrayList<>();
    final boolean ok = new ZtScanDiaParameters().cloneParameterSet()
        .checkParameterValues(ProjectService.getProject(), errors, true);
    Assertions.assertFalse(ok);
    Assertions.assertTrue(errors.contains(ZtScanDiaModule.PRO_REQUIRED), errors.toString());
  }

  @Test
  void rtPregroupingDefaultsToZtScanSettings() {
    final ParameterSet rt = new ZtScanDiaParameters().cloneParameterSet()
        .getParameter(ZtScanDiaParameters.pregrouping)
        .getEmbeddedParameters(DiaCorrelationOptions.RT_CORRELATION);
    Assertions.assertEquals(DiaAutoModule.SLIDING_CORRELATED_POINTS,
        rt.getValue(DiaMs2RtCorrParameters.numCorrPoints));
    Assertions.assertEquals(DiaAutoModule.SLIDING_MIN_PEARSON,
        rt.getValue(DiaMs2RtCorrParameters.minPearson));
    Assertions.assertTrue(rt.getValue(DiaMs2RtCorrParameters.advanced));
    Assertions.assertEquals(DiaAutoModule.SLIDING_CORRELATION_THRESHOLD,
        rt.getParameter(DiaMs2RtCorrParameters.advanced).getEmbeddedParameters()
            .getParameter(DiaMs2RtCorrAdvancedParameters.correlationThreshold)
            .getEmbeddedParameter().getValue());
    Assertions.assertEquals(FragmentRescue.OFF,
        rt.getValue(ZtScanDiaRtPregroupingParameters.fragmentRescue));
  }
}
