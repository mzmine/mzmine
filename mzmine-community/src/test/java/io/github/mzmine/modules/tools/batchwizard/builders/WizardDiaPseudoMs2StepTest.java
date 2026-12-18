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

package io.github.mzmine.modules.tools.batchwizard.builders;

import io.github.mzmine.project.ProjectService;
import io.github.mzmine.modules.MZmineProcessingStep;
import io.github.mzmine.modules.batchmode.BatchQueue;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaCorrelationOptions;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrModule;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.auto.DiaAutoParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrParameters;
import io.github.mzmine.modules.tools.batchwizard.WizardPart;
import io.github.mzmine.modules.tools.batchwizard.WizardSequence;
import io.github.mzmine.modules.tools.batchwizard.subparameters.DataImportWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.MassSpectrometerWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.WizardDiaRtCorrelationParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.WorkflowDiaWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.custom_parameters.WizardDiaPseudoMs2Options;
import io.github.mzmine.modules.tools.batchwizard.subparameters.custom_parameters.WizardMsPolarity;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.AnnotationWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.DataImportWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.FilterWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.IonInterfaceWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.IonMobilityWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.MassSpectrometerWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.workflows.WorkflowDIA;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import java.io.File;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import testutils.MZmineTestUtil;

/**
 * The DIA wizard adds the pseudo MS2 builder with the selected algorithm and the wizard values.
 */
class WizardDiaPseudoMs2StepTest {

  private static final double MIN_PEARSON = 0.85;
  private static final int CORR_POINTS = 7;
  private static final double MIN_FEATURE_HEIGHT = 12345d;

  @BeforeAll
  static void initialize() {
    MZmineTestUtil.startMzmineCore();
  }

  /**
   * @param workflow the DIA workflow parameters
   * @return the parameters of the DIA pseudo MS2 builder step of the wizard batch
   */
  private static @NotNull DiaMs2CorrParameters createDiaStep(
      @NotNull final WorkflowDiaWizardParameters workflow) {
    final WizardSequence sequence = new WizardSequence();
    sequence.set(WizardPart.DATA_IMPORT, DataImportWizardParameterFactory.Data.create());
    sequence.set(WizardPart.ION_INTERFACE, IonInterfaceWizardParameterFactory.HPLC.create());
    sequence.set(WizardPart.IMS, IonMobilityWizardParameterFactory.NO_IMS.create());
    sequence.set(WizardPart.MS, MassSpectrometerWizardParameterFactory.Orbitrap.create());
    sequence.set(WizardPart.FILTER, FilterWizardParameterFactory.Filters.create());
    sequence.set(WizardPart.ANNOTATION, AnnotationWizardParameterFactory.Annotation.create());
    sequence.set(WizardPart.WORKFLOW, workflow);

    sequence.get(WizardPart.DATA_IMPORT).orElseThrow()
        .setParameter(DataImportWizardParameters.fileNames, new File[]{new File("test.mzML")});
    final ParameterSet ms = sequence.get(WizardPart.MS).orElseThrow();
    ms.setParameter(MassSpectrometerWizardParameters.polarity, WizardMsPolarity.Positive);
    ms.setParameter(MassSpectrometerWizardParameters.minimumFeatureHeight, MIN_FEATURE_HEIGHT);

    final BatchQueue queue = new WorkflowDIA().getBatchBuilder(sequence).createQueue();
    return queue.stream().filter(step -> step.getModule() instanceof DiaMs2CorrModule)
        .map(MZmineProcessingStep::getParameterSet).map(DiaMs2CorrParameters.class::cast)
        .findFirst().orElseThrow();
  }

  @Test
  void defaultIsAuto() {
    final WorkflowDiaWizardParameters workflow = (WorkflowDiaWizardParameters) new WorkflowDIA().create();
    Assertions.assertEquals(WizardDiaPseudoMs2Options.AUTO,
        workflow.getValue(WorkflowDiaWizardParameters.pseudoMs2Algorithm));
  }

  @ParameterizedTest
  @EnumSource(WizardDiaPseudoMs2Options.class)
  void diaStepUsesSelectedAlgorithm(@NotNull final WizardDiaPseudoMs2Options option) {
    final WorkflowDiaWizardParameters workflow = (WorkflowDiaWizardParameters) new WorkflowDIA().create();
    final ParameterSet optionParameters = workflow.getParameter(
        WorkflowDiaWizardParameters.pseudoMs2Algorithm).setOptionGetParameters(option);
    if (option == WizardDiaPseudoMs2Options.RT_CORRELATION) {
      optionParameters.setParameter(WizardDiaRtCorrelationParameters.minPearson, MIN_PEARSON);
      optionParameters.setParameter(WizardDiaRtCorrelationParameters.minCorrelatedPoints,
          CORR_POINTS);
    }

    final DiaMs2CorrParameters dia = createDiaStep(workflow);
    Assertions.assertEquals(FeatureListsSelectionType.BATCH_LAST_FEATURELISTS,
        dia.getValue(DiaMs2CorrParameters.flists).getSelectionType());
    final var algorithm = dia.getParameter(DiaMs2CorrParameters.algorithm);
    final ParameterSet embedded = algorithm.getEmbeddedParameters();
    switch (option) {
      case AUTO, ZT_SCAN -> {
        Assertions.assertEquals(DiaCorrelationOptions.AUTO, algorithm.getValue());
        Assertions.assertInstanceOf(DiaAutoParameters.class, embedded);
        Assertions.assertEquals(MIN_FEATURE_HEIGHT,
            embedded.getValue(DiaAutoParameters.minMs1Intensity));
      }
      case RT_CORRELATION -> {
        Assertions.assertEquals(DiaCorrelationOptions.RT_CORRELATION, algorithm.getValue());
        Assertions.assertInstanceOf(DiaMs2RtCorrParameters.class, embedded);
        Assertions.assertEquals(MIN_FEATURE_HEIGHT,
            embedded.getValue(DiaMs2RtCorrParameters.minMs1Intensity));
        Assertions.assertEquals(MIN_PEARSON, embedded.getValue(DiaMs2RtCorrParameters.minPearson));
        Assertions.assertEquals(CORR_POINTS,
            embedded.getValue(DiaMs2RtCorrParameters.numCorrPoints));
        Assertions.assertFalse(embedded.getValue(DiaMs2RtCorrParameters.advanced));
      }
    }
  }

  @Test
  void oldPresetLoadsAsRtCorrelationWithItsValues() throws Exception {
    // presets before the algorithm option stored the RT correlation values in the workflow
    final String oldPreset = """
        <parameterset>
          <parameter name="Minimum DIA correlation coefficient">0.85</parameter>
          <parameter name="Minimum DIA correlated points">7</parameter>
        </parameterset>""";
    final WorkflowDiaWizardParameters workflow = (WorkflowDiaWizardParameters) new WorkflowDIA().create();
    ParameterUtils.loadValuesFromXMLString(ProjectService.getProject(), workflow, oldPreset);

    final var algorithm = workflow.getParameter(WorkflowDiaWizardParameters.pseudoMs2Algorithm);
    Assertions.assertEquals(WizardDiaPseudoMs2Options.RT_CORRELATION, algorithm.getValue());
    Assertions.assertEquals(MIN_PEARSON,
        algorithm.getEmbeddedParameters().getValue(WizardDiaRtCorrelationParameters.minPearson));
    Assertions.assertEquals(CORR_POINTS, algorithm.getEmbeddedParameters()
        .getValue(WizardDiaRtCorrelationParameters.minCorrelatedPoints));
  }

  @Test
  void partialPresetWithoutRtValuesLoadsAsAuto() throws Exception {
    // partial presets (e.g., mzassist overrides) have neither the algorithm nor the old RT values
    final String partialPreset = """
        <parameterset>
          <parameter name="Apply spectral networking (FBMN/IIMN)">false</parameter>
        </parameterset>""";
    final WorkflowDiaWizardParameters workflow = (WorkflowDiaWizardParameters) new WorkflowDIA().create();
    workflow.getParameter(WorkflowDiaWizardParameters.pseudoMs2Algorithm)
        .setValue(WizardDiaPseudoMs2Options.RT_CORRELATION);
    ParameterUtils.loadValuesFromXMLString(ProjectService.getProject(), workflow, partialPreset);

    Assertions.assertEquals(WizardDiaPseudoMs2Options.AUTO,
        workflow.getValue(WorkflowDiaWizardParameters.pseudoMs2Algorithm));
  }

  @Test
  void savedPresetKeepsAlgorithm() throws Exception {
    final WorkflowDiaWizardParameters workflow = (WorkflowDiaWizardParameters) new WorkflowDIA().create();
    workflow.getParameter(WorkflowDiaWizardParameters.pseudoMs2Algorithm)
        .setOptionGetParameters(WizardDiaPseudoMs2Options.ZT_SCAN);

    final WorkflowDiaWizardParameters loaded = (WorkflowDiaWizardParameters) new WorkflowDIA().create();
    ParameterUtils.loadValuesFromXMLString(ProjectService.getProject(), loaded, ParameterUtils.saveValuesToXMLString(ProjectService.getProject(), workflow));
    Assertions.assertEquals(WizardDiaPseudoMs2Options.ZT_SCAN,
        loaded.getValue(WorkflowDiaWizardParameters.pseudoMs2Algorithm));
  }
}
