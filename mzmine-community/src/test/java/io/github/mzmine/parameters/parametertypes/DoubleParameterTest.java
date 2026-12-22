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

package io.github.mzmine.parameters.parametertypes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mzmine.project.ProjectService;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class DoubleParameterTest {

  @Test
  void describingDisplayPrecisionCannotChangeTheFormatOrRestrictStoredPrecision() {
    final DoubleParameter parameter = new DoubleParameter("Threshold", "",
        new DecimalFormat("0.0E0", DecimalFormatSymbols.getInstance(Locale.US)), 2345.67891);
    final DecimalFormat exposed = (DecimalFormat) parameter.getNumberFormat();
    assertEquals("2.3E3", exposed.format(parameter.getValue()));

    exposed.applyPattern("0.00000");

    assertEquals("2.3E3", parameter.getNumberFormat().format(parameter.getValue()));
    assertEquals(2345.67891, parameter.getValue());
    assertTrue(parameter.checkValue(ProjectService.getProject(), new ArrayList<>()));
  }
}
