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
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.parameters.parametertypes.PercentParameter;
import io.github.mzmine.parameters.parametertypes.submodules.OptionalModuleParameter;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Retention index, retention time and CCS checks of the spectral library search. Without these
 * advanced parameters, GC-EI matches are ranked by RI with {@link MzatlasRiSettings#DEFAULT}.
 */
public class UnifiedSpectralLibrarySearchAdvancedParameters extends SimpleParameterSet {

  /** Default relative CCS tolerance when the CCS check is turned on. */
  public static final double DEFAULT_CCS_TOLERANCE = 0.05;

  public static final OptionalModuleParameter<RetentionIndexCheckParameters> retentionIndex = new OptionalModuleParameter<>(
      "Retention index", """
      Use the row's retention index (run the RI \
      calculation module first) to rank library compounds and, optionally, to remove those \
      outside an RI window. Rows without an RI are searched without RI checks.
      MS2 searches currently skip RI but may apply it in the future.""",
      new RetentionIndexCheckParameters(), true);

  /** Not applied to mzatlas databases yet. */
  public static final OptionalModuleParameter<RetentionTimeCheckParameters> retentionTime = new OptionalModuleParameter<>(
      "Retention time", """
      Use the row's retention time against library RTs: rank by RT difference and, optionally, \
      require an RT match.""", new RetentionTimeCheckParameters(), false);

  /** Not applied to mzatlas databases yet. */
  public static final OptionalParameter<PercentParameter> ccsTolerance = new OptionalParameter<>(
      new PercentParameter("CCS tolerance [%]", """
          Maximum relative difference between the row's CCS and the library CCS. Rows without a \
          CCS are not checked; library spectra without a CCS are not matched to rows with \
          one.""", DEFAULT_CCS_TOLERANCE), false);

  public UnifiedSpectralLibrarySearchAdvancedParameters() {
    super(retentionIndex, retentionTime, ccsTolerance);
  }

  /**
   * Creates the parameters with every value set, including the embedded RI and RT parameters. A
   * new parameter must be added here, so that all callers set it.
   *
   * @param retentionIndex the RI check, see {@link RetentionIndexCheckParameters#create}, or
   *                       {@code null} to not use the RI (the defaults are kept as values)
   * @param retentionTime  the RT check, see {@link RetentionTimeCheckParameters#create}, or
   *                       {@code null} to not use the RT (the defaults are kept as values)
   * @param ccsTolerance   the relative CCS tolerance, or {@code null} to not check the CCS
   *                       ({@value #DEFAULT_CCS_TOLERANCE} is kept as value)
   * @return the parameters
   */
  public static @NotNull UnifiedSpectralLibrarySearchAdvancedParameters create(
      final @Nullable RetentionIndexCheckParameters retentionIndex,
      final @Nullable RetentionTimeCheckParameters retentionTime,
      final @Nullable Double ccsTolerance) {
    final UnifiedSpectralLibrarySearchAdvancedParameters param = (UnifiedSpectralLibrarySearchAdvancedParameters) new UnifiedSpectralLibrarySearchAdvancedParameters().cloneParameterSet();
    param.setParameter(UnifiedSpectralLibrarySearchAdvancedParameters.retentionIndex,
        retentionIndex != null);
    param.getParameter(UnifiedSpectralLibrarySearchAdvancedParameters.retentionIndex)
        .setEmbeddedParameters(Objects.requireNonNullElseGet(retentionIndex,
            RetentionIndexCheckParameters::createDefault));
    param.setParameter(UnifiedSpectralLibrarySearchAdvancedParameters.retentionTime,
        retentionTime != null);
    param.getParameter(UnifiedSpectralLibrarySearchAdvancedParameters.retentionTime)
        .setEmbeddedParameters(Objects.requireNonNullElseGet(retentionTime,
            RetentionTimeCheckParameters::createDefault));
    param.setParameter(UnifiedSpectralLibrarySearchAdvancedParameters.ccsTolerance,
        ccsTolerance != null, Objects.requireNonNullElse(ccsTolerance, DEFAULT_CCS_TOLERANCE));
    return param;
  }

  /**
   * Creates the parameters with the default values: the default RI check, no RT and no CCS check.
   *
   * @return the default parameters
   */
  public static @NotNull UnifiedSpectralLibrarySearchAdvancedParameters createDefault() {
    return create(RetentionIndexCheckParameters.createDefault(), null, null);
  }
}
