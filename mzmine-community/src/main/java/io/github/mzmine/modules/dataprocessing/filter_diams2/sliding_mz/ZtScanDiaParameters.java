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

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaCorrelationOptions;
import io.github.mzmine.modules.dataprocessing.filter_diams2.no_corr.DiaMs2NoCorrParameters;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.DoubleParameter;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnumComboParameter;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import org.jetbrains.annotations.NotNull;

public class ZtScanDiaParameters extends SimpleParameterSet {

  private static final double MIN_MS2_INTENSITY = 1E3;

  public static final DoubleParameter minFragmentIntensity = new DoubleParameter(
      "Minimum fragment intensity",
      "Minimum intensity of fragment ions to be considered. Also applied to the selected pre-grouping.",
      ConfigService.getGuiFormats().intensityFormat(), MIN_MS2_INTENSITY, 0d,
      Double.POSITIVE_INFINITY);

  public static final ModuleOptionsEnumComboParameter<DiaCorrelationOptions> pregrouping = createPregroupingParameter();

  /**
   * @return the pre-grouping options and their mode-specific editor parameters
   */
  private static @NotNull ModuleOptionsEnumComboParameter<DiaCorrelationOptions> createPregroupingParameter() {
    final var options = new EnumMap<DiaCorrelationOptions, ParameterSet>(
        DiaCorrelationOptions.class);
    options.put(DiaCorrelationOptions.RT_CORRELATION,
        ZtScanDiaRtPregroupingParameters.createZtScanRtPregroupingDefaults(1E3, MIN_MS2_INTENSITY,
            new MZTolerance(0.01, 25)));

    options.put(DiaCorrelationOptions.NO_CORRELATION, DiaMs2NoCorrParameters.create(false));

    return new ModuleOptionsEnumComboParameter<>("Pre-grouping",
        "Select the algorithm you want to use to pair pseudo-MS2 spectra.\n%s".formatted(
            DiaCorrelationOptions.getDescriptions()), DiaCorrelationOptions.RT_CORRELATION, options,
        true);
  }

  public ZtScanDiaParameters() {
    super(
        "https://mzmine.github.io/mzmine_documentation/latest/module_docs/filter_diams2/dia_pseudo_ms2_builder.html#zt-scan-dia-deconvolution",
        minFragmentIntensity, pregrouping);
  }

  /**
   * Sets every parameter with RT correlation pre-grouping, add new parameters here so all callers
   * set them.
   *
   * @param minFragmentIntensity minimum intensity of fragment candidates, also used by the
   *                             pre-grouping
   * @param rtPregrouping        the RT correlation pre-grouping
   * @return parameters with all values set
   */
  public static @NotNull ZtScanDiaParameters create(final double minFragmentIntensity,
      @NotNull final ZtScanDiaRtPregroupingParameters rtPregrouping) {
    final ZtScanDiaParameters params = (ZtScanDiaParameters) new ZtScanDiaParameters().cloneParameterSet();
    params.setParameter(ZtScanDiaParameters.minFragmentIntensity, minFragmentIntensity);
    params.getParameter(ZtScanDiaParameters.pregrouping)
        .setValue(DiaCorrelationOptions.RT_CORRELATION, rtPregrouping);
    return params;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public boolean checkParameterValues(final @NotNull MZmineProject project,
      final @NotNull Collection<String> errorMessages,
      final boolean skipRawDataAndFeatureListParameters) {
    final boolean ok = super.checkParameterValues(project, errorMessages,
        skipRawDataAndFeatureListParameters);
    if (!ZtScanDiaModule.isLogicAvailable()) {
      errorMessages.add(ZtScanDiaModule.PRO_REQUIRED);
      return false;
    }
    return ok;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public @NotNull Map<String, Parameter<?>> getNameParameterMap() {
    final var names = super.getNameParameterMap();
    // Older batches stored rescue beside the pre-grouping selector.
    final var legacy = new FragmentRescueParameter();
    names.put(legacy.getName(), legacy);
    return names;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public void handleLoadedParameters(final @NotNull Map<String, Parameter<?>> loadedParams,
      final int version) {
    super.handleLoadedParameters(loadedParams, version);
    final var rescue = ZtScanDiaRtPregroupingParameters.fragmentRescue;
    final var rt = getParameter(pregrouping).getEmbeddedParameters(
        DiaCorrelationOptions.RT_CORRELATION);
    if (loadedParams.get(rescue.getName()) instanceof FragmentRescueParameter legacy) {
      rt.setParameter(rescue, legacy.getValue());
    } else if (!loadedParams.containsKey(pregrouping.getName())) {
      rt.setParameter(rescue, FragmentRescue.OFF);
    }
  }
}
