package io.github.mzmine.modules.tools.batchwizard.builders;

import io.github.mzmine.modules.MZmineModule;
import io.github.mzmine.modules.batchmode.BatchQueue;
import io.github.mzmine.modules.dataprocessing.align_gc.GCAlignerModule;
import io.github.mzmine.modules.dataprocessing.featdet_chromatogramdeconvolution.minimumsearch.MinimumSearchFeatureResolverModule;
import io.github.mzmine.modules.dataprocessing.featdet_spectraldeconvolutiongc.SpectralDeconvolutionGCModule;
import io.github.mzmine.modules.dataprocessing.filter_duplicatefilter_gc_ei.GcEiDuplicateFilterModule;
import io.github.mzmine.modules.dataprocessing.gapfill_gc_ei.GcEiGapFillingModule;
import io.github.mzmine.modules.dataprocessing.norm_rtcalibration.RTCorrectionModule;
import io.github.mzmine.modules.dataprocessing.norm_rtcalibration2.ScanRtCorrectionModule;
import io.github.mzmine.modules.tools.batchwizard.WizardPart;
import io.github.mzmine.modules.tools.batchwizard.WizardSequence;
import io.github.mzmine.modules.tools.batchwizard.subparameters.DataImportWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.IonInterfaceGcElectronImpactWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.WizardStepParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.WorkflowGcElectronImpactWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.AnnotationWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.DataImportWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.FilterWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.IonInterfaceWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.IonMobilityWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.MassSpectrometerWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.workflows.WorkflowDeconvolution;
import java.io.File;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import testutils.MZmineTestUtil;

/**
 * Tests the GC-EI wizard workflow: scan based RT correction, gap filling and duplicate filtering.
 */
class WizardBatchBuilderGcEiDeconvolutionTest {

  @BeforeAll
  static void startCore() {
    MZmineTestUtil.startMzmineCore();
  }

  /**
   * @param recalibrateRt     recalibrate retention times option of the ion interface step
   * @param gapFillAndDuplicates gap filling and duplicate filter option of the workflow step
   * @return a GC-EI wizard sequence with two data files
   */
  private static @NotNull WizardSequence createSequence(final boolean recalibrateRt,
      final boolean gapFillAndDuplicates) {
    final WizardSequence s = new WizardSequence();

    final WizardStepParameters data = DataImportWizardParameterFactory.Data.create();
    // assumption: files do not need to exist, the raw data type is detected by the suffix
    data.setParameter(DataImportWizardParameters.fileNames,
        new File[]{new File("sample_1.mzML"), new File("sample_2.mzML")});
    s.set(WizardPart.DATA_IMPORT, data);

    final WizardStepParameters ionInterface = IonInterfaceWizardParameterFactory.GC_EI.create();
    ionInterface.setParameter(
        IonInterfaceGcElectronImpactWizardParameters.RECALIBRATE_RETENTION_TIMES, recalibrateRt);
    s.set(WizardPart.ION_INTERFACE, ionInterface);

    s.set(WizardPart.IMS, IonMobilityWizardParameterFactory.NO_IMS.create());
    s.set(WizardPart.MS, MassSpectrometerWizardParameterFactory.QTOF.create());
    s.set(WizardPart.FILTER, FilterWizardParameterFactory.Filters.create());
    s.set(WizardPart.ANNOTATION, AnnotationWizardParameterFactory.Annotation.create());

    final WizardStepParameters workflow = new WorkflowDeconvolution().create();
    workflow.setParameter(WorkflowGcElectronImpactWizardParameters.applyGapFillingAndDuplicateFilter,
        gapFillAndDuplicates);
    workflow.setParameter(WorkflowGcElectronImpactWizardParameters.exportPath, false);
    s.set(WizardPart.WORKFLOW, workflow);
    return s;
  }

  /**
   * @param s the wizard sequence
   * @return the module classes of the created batch queue in processing order
   */
  private static @NotNull List<Class<? extends MZmineModule>> createModules(
      @NotNull final WizardSequence s) {
    final BatchQueue q = new WorkflowDeconvolution().getBatchBuilder(s).createQueue();
    return q.stream().<Class<? extends MZmineModule>>map(step -> step.getModule().getClass())
        .toList();
  }

  @Test
  void scanBasedRtCorrectionAfterResolvingBeforeDeconvolution() {
    final List<Class<? extends MZmineModule>> modules = createModules(createSequence(true, true));

    Assertions.assertTrue(modules.contains(ScanRtCorrectionModule.class));
    // feature based correction would put gap-filled features on a different RT scale
    Assertions.assertFalse(modules.contains(RTCorrectionModule.class));
    final int resolver = modules.indexOf(MinimumSearchFeatureResolverModule.class);
    final int rtCorrection = modules.indexOf(ScanRtCorrectionModule.class);
    // pseudo spectra are created with corrected RTs
    Assertions.assertEquals(resolver + 1, rtCorrection);
    Assertions.assertTrue(rtCorrection < modules.indexOf(SpectralDeconvolutionGCModule.class));
  }

  @Test
  void noRtCorrectionIfDisabled() {
    final List<Class<? extends MZmineModule>> modules = createModules(createSequence(false, true));

    Assertions.assertFalse(modules.contains(ScanRtCorrectionModule.class));
    Assertions.assertFalse(modules.contains(RTCorrectionModule.class));
  }

  @Test
  void gapFillingAndDuplicateFilterAfterAlignment() {
    final List<Class<? extends MZmineModule>> modules = createModules(createSequence(true, true));

    final int alignment = modules.indexOf(GCAlignerModule.class);
    final int gapFilling = modules.indexOf(GcEiGapFillingModule.class);
    final int duplicates = modules.indexOf(GcEiDuplicateFilterModule.class);
    Assertions.assertTrue(alignment >= 0 && alignment < gapFilling);
    Assertions.assertTrue(gapFilling < duplicates);
  }

  @Test
  void gapFillingAndDuplicateFilterOptional() {
    final List<Class<? extends MZmineModule>> modules = createModules(createSequence(true, false));

    Assertions.assertFalse(modules.contains(GcEiGapFillingModule.class));
    Assertions.assertFalse(modules.contains(GcEiDuplicateFilterModule.class));
  }
}
