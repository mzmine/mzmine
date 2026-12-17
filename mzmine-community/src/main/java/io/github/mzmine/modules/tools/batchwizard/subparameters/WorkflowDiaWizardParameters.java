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

import io.github.mzmine.modules.tools.batchwizard.subparameters.custom_parameters.WizardDiaPseudoMs2Options;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.workflows.WorkflowDIA;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.BooleanParameter;
import io.github.mzmine.parameters.parametertypes.DoubleParameter;
import io.github.mzmine.parameters.parametertypes.IntegerParameter;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileNameSuffixExportParameter;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnumComboParameter;
import java.io.File;
import java.text.DecimalFormat;
import java.util.Map;
import org.jetbrains.annotations.NotNull;

public final class WorkflowDiaWizardParameters extends WorkflowWizardParameters {

  /**
   * Names in presets before {@link #pseudoMs2Algorithm}, fixed so renaming the current parameters
   * keeps old presets loading.
   */
  private static final String LEGACY_MIN_PEARSON = "Minimum DIA correlation coefficient";
  private static final String LEGACY_MIN_CORRELATED_POINTS = "Minimum DIA correlated points";

  public static final ModuleOptionsEnumComboParameter<WizardDiaPseudoMs2Options> pseudoMs2Algorithm = new ModuleOptionsEnumComboParameter<>(
      "DIA pseudo MS2 algorithm",
      "Select how MS2 fragments are paired with MS1 features.\n%s".formatted(
          WizardDiaPseudoMs2Options.getDescriptions()), WizardDiaPseudoMs2Options.AUTO);

  public static final BooleanParameter applySpectralNetworking = WorkflowDdaWizardParameters.applySpectralNetworking.cloneParameter();

  public static final BooleanParameter analogSearch = new BooleanParameter("Apply analog search",
      """
          Applies analog search to find structurally related compounds.
          """, false);

  public static final BooleanParameter exportSirius = new BooleanParameter("Export for SIRIUS", "",
      true);
  public static final BooleanParameter exportGnps = new BooleanParameter(
      "Export for molecular networking (e.g., GNPS, FBMN, IIMN, MetGem)",
      "Export to Feature-based Molecular Networking (FBMN) and Ion Identity Molecular Networking (IIMN) on GNPS and other tools",
      true);
  public static final BooleanParameter exportAnnotationGraphics = new BooleanParameter(
      "Export annotation graphics", "Exports annotations to png and pdf images.", false);

  public static final OptionalParameter<FileNameSuffixExportParameter> exportPath = new OptionalParameter<>(
      new FileNameSuffixExportParameter("Export path",
          "If checked, export results for different tools, e.g., GNPS IIMN, SIRIUS, ...", null,
          false), false);


  public WorkflowDiaWizardParameters() {
    super(new WorkflowDIA(),
        // actual parameters
        pseudoMs2Algorithm, applySpectralNetworking, analogSearch, exportPath, exportGnps,
        exportSirius, exportAnnotationGraphics);
  }


  public WorkflowDiaWizardParameters(final boolean applyNetworking, final boolean applyAnalogSearch,
      final boolean exportActive, final File exportBasePath, final boolean exportGnpsActive,
      boolean exportSiriusActive, boolean exportAnnotationGraphicsActive) {
    this();
    setParameter(applySpectralNetworking, applyNetworking);
    setParameter(analogSearch, applyAnalogSearch);
    setParameter(exportPath, exportActive);
    getParameter(exportPath).getEmbeddedParameter().setValue(exportBasePath);
    setParameter(exportGnps, exportGnpsActive);
    setParameter(exportSirius, exportSiriusActive);
    setParameter(exportAnnotationGraphics, exportAnnotationGraphicsActive);
    setParameter(pseudoMs2Algorithm, WizardDiaPseudoMs2Options.AUTO);
  }

  @Override
  public Map<String, Parameter<?>> getNameParameterMap() {
    final Map<String, Parameter<?>> nameParameterMap = super.getNameParameterMap();
    putLegacyDiaCorrelationParameters(nameParameterMap);
    return nameParameterMap;
  }

  @Override
  public void handleLoadedParameters(Map<String, Parameter<?>> loadedParams, int loadedVersion) {
    super.handleLoadedParameters(loadedParams, loadedVersion);

    if (!loadedParams.containsKey(WorkflowDdaWizardParameters.analogSearch.getName())) {
      setParameter(WorkflowDdaWizardParameters.analogSearch, false);
    }
    handleLegacyDiaCorrelationParameters(this, loadedParams);
  }

  /**
   * Older presets stored the RT correlation values directly in the workflow. Adds them so they are
   * loaded, see {@link #handleLegacyDiaCorrelationParameters(ParameterSet, Map)}.
   *
   * @param nameParameterMap the name parameter map of a DIA workflow
   */
  public static void putLegacyDiaCorrelationParameters(
      @NotNull final Map<String, Parameter<?>> nameParameterMap) {
    // own parameters with fixed names, loading keys the loaded parameters by their names
    nameParameterMap.put(LEGACY_MIN_PEARSON,
        new DoubleParameter(LEGACY_MIN_PEARSON, "", new DecimalFormat("0.00"), 0.8));
    nameParameterMap.put(LEGACY_MIN_CORRELATED_POINTS,
        new IntegerParameter(LEGACY_MIN_CORRELATED_POINTS, "", 5));
  }

  /**
   * Older presets without {@link #pseudoMs2Algorithm} used RT correlation with the values stored in
   * the workflow, keeps this behaviour. Partial presets without the algorithm and without these
   * values (e.g., written by mzassist with only some overrides) use auto.
   *
   * @param workflow     the DIA workflow parameters with {@link #pseudoMs2Algorithm}
   * @param loadedParams the loaded parameters
   */
  public static void handleLegacyDiaCorrelationParameters(@NotNull final ParameterSet workflow,
      @NotNull final Map<String, Parameter<?>> loadedParams) {
    if (loadedParams.containsKey(pseudoMs2Algorithm.getName())) {
      return;
    }
    // decision: only the old RT values mark an old preset, a missing algorithm alone means auto
    if (loadedParams.containsKey(LEGACY_MIN_PEARSON) || loadedParams.containsKey(
        LEGACY_MIN_CORRELATED_POINTS)) {
      final ParameterSet rt = workflow.getParameter(pseudoMs2Algorithm)
          .setOptionGetParameters(WizardDiaPseudoMs2Options.RT_CORRELATION);
      if (loadedParams.get(LEGACY_MIN_PEARSON) instanceof DoubleParameter p) {
        rt.setParameter(WizardDiaRtCorrelationParameters.minPearson, p.getValue());
      }
      if (loadedParams.get(LEGACY_MIN_CORRELATED_POINTS) instanceof IntegerParameter p) {
        rt.setParameter(WizardDiaRtCorrelationParameters.minCorrelatedPoints, p.getValue());
      }
    } else {
      workflow.getParameter(pseudoMs2Algorithm).setValue(WizardDiaPseudoMs2Options.AUTO);
    }
  }
}
