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
import org.jetbrains.annotations.NotNull;

/**
 * Retention time (RT) check of the spectral library search. Only applied to imported libraries,
 * not yet to mzatlas databases.
 */
public class RetentionTimeCheckParameters extends SimpleParameterSet {

  /** Default RT tolerance. */
  public static final RTTolerance DEFAULT_RT_TOLERANCE = new RTTolerance(0.1f,
      RTTolerance.Unit.MINUTES);

  public static final StringParameter methodId = new StringParameter("RT method id", """
      mzatlas databases: the RT method whose library retention times count (see the RT methods \
      in the mzatlas compound lookup). Imported libraries compare the RT of each library \
      spectrum.""", "", true);

  public static final RTToleranceParameter rtTolerance = new RTToleranceParameter("RT tolerance",
      "Maximum difference between the row's RT and the library RT.", DEFAULT_RT_TOLERANCE);

  public static final BooleanParameter requireRtMatch = new BooleanParameter("Require RT match", """
      Remove matches with a library RT outside the tolerance. Library spectra without an RT are \
      kept.""", false);

  public RetentionTimeCheckParameters() {
    super(methodId, rtTolerance, requireRtMatch);
  }

  /**
   * Creates the parameters with every value set. A new parameter must be added here, so that all
   * callers set it.
   *
   * @param methodId       the mzatlas RT method whose library retention times count, may be blank
   * @param rtTolerance    the maximum difference between the row's RT and the library RT
   * @param requireRtMatch remove matches with a library RT outside the tolerance
   * @return the parameters
   */
  public static @NotNull RetentionTimeCheckParameters create(final @NotNull String methodId,
      final @NotNull RTTolerance rtTolerance, final boolean requireRtMatch) {
    final RetentionTimeCheckParameters param = (RetentionTimeCheckParameters) new RetentionTimeCheckParameters().cloneParameterSet();
    param.setParameter(RetentionTimeCheckParameters.methodId, methodId);
    param.setParameter(RetentionTimeCheckParameters.rtTolerance, rtTolerance);
    param.setParameter(RetentionTimeCheckParameters.requireRtMatch, requireRtMatch);
    return param;
  }

  /**
   * Creates the parameters with the default values: no RT method, the
   * {@link #DEFAULT_RT_TOLERANCE}, and no required RT match.
   *
   * @return the default parameters
   */
  public static @NotNull RetentionTimeCheckParameters createDefault() {
    return create("", DEFAULT_RT_TOLERANCE, false);
  }
}
