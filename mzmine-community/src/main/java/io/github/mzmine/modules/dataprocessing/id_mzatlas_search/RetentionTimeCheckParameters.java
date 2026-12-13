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

package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.BooleanParameter;
import io.github.mzmine.parameters.parametertypes.StringParameter;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RTToleranceParameter;

/**
 * Retention time check of the spectral library search. Imported libraries compare their spectrum
 * RT; mzatlas databases are not checked yet.
 */
public class RetentionTimeCheckParameters extends SimpleParameterSet {

  public static final StringParameter methodId = new StringParameter("RT method id", """
      mzatlas databases: the RT method whose library retention times count (see the RT methods \
      in the mzatlas compound lookup). Imported libraries compare the RT of each library \
      spectrum.""", "", true);

  public static final RTToleranceParameter rtTolerance = new RTToleranceParameter("RT tolerance",
      "Maximum difference between the row's RT and the library RT.",
      new RTTolerance(0.1f, RTTolerance.Unit.MINUTES));

  public static final BooleanParameter requireRtMatch = new BooleanParameter("Require RT match", """
      Remove matches with a library RT outside the tolerance. Library spectra without an RT are \
      kept.""", false);

  public RetentionTimeCheckParameters() {
    super(methodId, rtTolerance, requireRtMatch);
  }
}
