package io.github.mzmine.modules.tools.batchwizard.builders;

import io.github.mzmine.main.ConfigService;
import io.github.mzmine.modules.MZmineProcessingStep;
import io.github.mzmine.modules.batchmode.BatchQueue;
import io.github.mzmine.modules.dataprocessing.filter_scan_merge_select.PresetSimpleSpectraMergeSelectParameters;
import io.github.mzmine.modules.dataprocessing.filter_scan_merge_select.options.SpectraMergeSelectModuleOptions;
import io.github.mzmine.modules.dataprocessing.filter_scan_merge_select.options.SpectraMergeSelectPresets;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasCosineParameters;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasDatabaseSelectionParameter;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasMatchingAlgorithm;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasSelection;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.RetentionIndexCheckParameters;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.UnifiedSpectralLibrarySearchAdvancedParameters;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.UnifiedSpectralLibrarySearchModule;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.UnifiedSpectralLibrarySearchParameters;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.SpectralLibrarySearchModule;
import io.github.mzmine.modules.tools.batchwizard.WizardPart;
import io.github.mzmine.modules.tools.batchwizard.WizardSequence;
import io.github.mzmine.modules.tools.batchwizard.subparameters.AnnotationLocalCSVDatabaseSearchParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.AnnotationWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.DataImportWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.MassSpectrometerWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.WorkflowLibraryGenerationWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.custom_parameters.WizardMsPolarity;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.AnnotationWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.DataImportWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.FilterWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.IonInterfaceWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.IonMobilityWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.MassSpectrometerWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.WorkflowWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.workflows.WorkflowDDA;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.workflows.WorkflowDeconvolution;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.workflows.WorkflowLibraryGeneration;
import io.github.mzmine.modules.tools.mzatlas_databases.MzatlasDatabasesHooks;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.parametertypes.IntegerParameter;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelectionType;
import java.io.File;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import testutils.MZmineTestUtil;

/**
 * The batch wizard adds the spectral library search as the
 * {@link UnifiedSpectralLibrarySearchModule} with the Auto identity algorithm, never the older
 * {@link SpectralLibrarySearchModule}, if library files are selected or mzatlas databases are
 * installed.
 */
class WizardLibrarySearchStepTest {

  private static final File[] LIBRARY_FILES = {new File("library.json")};

  @BeforeAll
  static void initialize() {
    MZmineTestUtil.startMzmineCore();
  }

  @Test
  void lcDdaSearchesLibrariesAndDatabasesWithAutoIdentity() {
    final ParameterSet search = librarySearch(
        createQueue(IonInterfaceWizardParameterFactory.HPLC,
            MassSpectrometerWizardParameterFactory.Orbitrap, new WorkflowDDA(), LIBRARY_FILES));

    assertAutoIdentity(search, SpectraMergeSelectPresets.REPRESENTATIVE_SCANS);
    Assertions.assertTrue(search.getValue(UnifiedSpectralLibrarySearchParameters.databases));
  }

  @Test
  void gcEiSearchesOneMergedSpectrumWithAutoIdentity() {
    final ParameterSet search = librarySearch(
        createQueue(IonInterfaceWizardParameterFactory.GC_EI,
            MassSpectrometerWizardParameterFactory.LOW_RES, new WorkflowDeconvolution(),
            LIBRARY_FILES));

    assertAutoIdentity(search, SpectraMergeSelectPresets.SINGLE_MERGED_SCAN);
    Assertions.assertTrue(search.getValue(UnifiedSpectralLibrarySearchParameters.databases));
  }

  @Test
  void libraryGenerationSearchesOnlyImportedLibraries() {
    final ParameterSet search = librarySearch(
        createQueue(IonInterfaceWizardParameterFactory.HPLC,
            MassSpectrometerWizardParameterFactory.Orbitrap, new WorkflowLibraryGeneration(),
            new File[0]));

    assertAutoIdentity(search, SpectraMergeSelectPresets.REPRESENTATIVE_SCANS);
    Assertions.assertFalse(search.getValue(UnifiedSpectralLibrarySearchParameters.databases));
  }

  @Test
  void installedDatabasesAddLibrarySearchWithoutLibraryFiles() {
    final MzatlasDatabasesHooks previous = MzatlasDatabasesHooks.HOOKS.get();
    MzatlasDatabasesHooks.HOOKS.set(new MzatlasDatabasesHooks() {
      @Override
      public boolean hasInstalledDatabases() {
        return true;
      }
    });
    try {
      final ParameterSet search = librarySearch(
          createQueue(IonInterfaceWizardParameterFactory.HPLC,
              MassSpectrometerWizardParameterFactory.Orbitrap, new WorkflowDDA(), new File[0]));

      assertAutoIdentity(search, SpectraMergeSelectPresets.REPRESENTATIVE_SCANS);
      Assertions.assertTrue(search.getValue(UnifiedSpectralLibrarySearchParameters.databases));
    } finally {
      MzatlasDatabasesHooks.HOOKS.set(previous);
    }
  }

  @Test
  void noLibraryFilesAndNoDatabasesAddNoLibrarySearch() {
    // assumption: no hooks are registered in mzmine community, so no database is installed
    final BatchQueue queue = createQueue(IonInterfaceWizardParameterFactory.HPLC,
        MassSpectrometerWizardParameterFactory.Orbitrap, new WorkflowDDA(), new File[0]);

    Assertions.assertTrue(librarySearchSteps(queue).isEmpty());
  }

  @Test
  void lastUsedModuleParametersDoNotChangeTheDefaults() {
    // the module parameters in the configuration share their values with every new parameter set
    final ParameterSet lastUsed = ConfigService.getConfiguration()
        .getModuleParameters(UnifiedSpectralLibrarySearchModule.class);
    final boolean databasesBefore = lastUsed.getValue(
        UnifiedSpectralLibrarySearchParameters.databases);
    final MzatlasSelection selectionBefore = lastUsed.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchParameters.databases);
    final IntegerParameter minMatched = lastUsed.getParameter(
            UnifiedSpectralLibrarySearchParameters.algorithm)
        .getEmbeddedParameters(MzatlasMatchingAlgorithm.AUTO_IDENTITY)
        .getParameter(MzatlasCosineParameters.minMatchedSignals);
    final Integer minMatchedBefore = minMatched.getValue();
    final boolean advancedBefore = lastUsed.getValue(
        UnifiedSpectralLibrarySearchParameters.advanced);
    final ParameterSet lastUsedRi = lastUsed.getEmbeddedParameterValue(
            UnifiedSpectralLibrarySearchParameters.advanced)
        .getEmbeddedParameterValue(UnifiedSpectralLibrarySearchAdvancedParameters.retentionIndex);
    final boolean riWindowBefore = lastUsedRi.getValue(RetentionIndexCheckParameters.window);
    try {
      lastUsed.setParameter(UnifiedSpectralLibrarySearchParameters.databases, false,
          new MzatlasSelection(List.of("ALL_MS2"), false, true));
      minMatched.setValue(minMatchedBefore + 10);
      lastUsed.setParameter(UnifiedSpectralLibrarySearchParameters.advanced, true);
      lastUsedRi.setParameter(RetentionIndexCheckParameters.window, !riWindowBefore);

      final ParameterSet search = librarySearch(
          createQueue(IonInterfaceWizardParameterFactory.HPLC,
              MassSpectrometerWizardParameterFactory.Orbitrap, new WorkflowDDA(), LIBRARY_FILES));

      assertAutoIdentity(search, SpectraMergeSelectPresets.REPRESENTATIVE_SCANS);
      Assertions.assertTrue(search.getValue(UnifiedSpectralLibrarySearchParameters.databases));
    } finally {
      lastUsed.setParameter(UnifiedSpectralLibrarySearchParameters.databases, databasesBefore,
          selectionBefore);
      minMatched.setValue(minMatchedBefore);
      lastUsed.setParameter(UnifiedSpectralLibrarySearchParameters.advanced, advancedBefore);
      lastUsedRi.setParameter(RetentionIndexCheckParameters.window, riWindowBefore);
    }
  }

  /**
   * Asserts the Auto identity algorithm with its default thresholds and m/z tolerance, all imported
   * libraries, all mzatlas databases with the default filters, no advanced checks, and the query
   * spectra merged with {@code preset}.
   *
   * @param search the parameters of the library search step
   * @param preset the expected merge preset
   */
  private static void assertAutoIdentity(final @NotNull ParameterSet search,
      final @NotNull SpectraMergeSelectPresets preset) {
    Assertions.assertEquals(MzatlasMatchingAlgorithm.AUTO_IDENTITY,
        search.getValue(UnifiedSpectralLibrarySearchParameters.algorithm));
    Assertions.assertTrue(ParameterUtils.equalValues(
        MzatlasMatchingAlgorithm.AUTO_IDENTITY.getModuleParameters(),
        search.getEmbeddedParameterValue(UnifiedSpectralLibrarySearchParameters.algorithm)));
    Assertions.assertEquals(SpectralLibrarySelectionType.ALL_IMPORTED,
        search.getValue(UnifiedSpectralLibrarySearchParameters.libraries).getSelectionType());
    final MzatlasSelection databases = search.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchParameters.databases);
    Assertions.assertEquals(MzatlasSelection.of(List.of(MzatlasDatabaseSelectionParameter.ALL)),
        databases);
    Assertions.assertFalse(search.getValue(UnifiedSpectralLibrarySearchParameters.advanced));
    Assertions.assertTrue(ParameterUtils.equalValues(
        UnifiedSpectralLibrarySearchAdvancedParameters.createDefault(),
        search.getEmbeddedParameterValue(UnifiedSpectralLibrarySearchParameters.advanced)));

    final var merge = search.getParameter(UnifiedSpectralLibrarySearchParameters.spectraMergeSelect);
    Assertions.assertEquals(SpectraMergeSelectModuleOptions.SIMPLE_MERGED, merge.getValue());
    Assertions.assertEquals(preset,
        merge.getEmbeddedParameters().getValue(PresetSimpleSpectraMergeSelectParameters.preset));
  }

  /**
   * @return the parameters of the only library search step, which must be the unified search
   */
  private static @NotNull ParameterSet librarySearch(final @NotNull BatchQueue queue) {
    final List<MZmineProcessingStep<?>> steps = librarySearchSteps(queue);
    Assertions.assertEquals(1, steps.size());
    Assertions.assertInstanceOf(UnifiedSpectralLibrarySearchModule.class,
        steps.getFirst().getModule());
    return steps.getFirst().getParameterSet();
  }

  /**
   * @return the steps of the unified and the older spectral library search
   */
  private static @NotNull List<MZmineProcessingStep<?>> librarySearchSteps(
      final @NotNull BatchQueue queue) {
    return queue.stream().<MZmineProcessingStep<?>>map(step -> step).filter(
        step -> step.getModule() instanceof UnifiedSpectralLibrarySearchModule
            || step.getModule() instanceof SpectralLibrarySearchModule).toList();
  }

  /**
   * @param ionInterface the ion interface
   * @param ms           the mass spectrometer
   * @param workflow     the workflow that builds the batch
   * @param libraries    the spectral library files of the annotation step
   * @return the batch of the wizard
   */
  private static @NotNull BatchQueue createQueue(
      final @NotNull IonInterfaceWizardParameterFactory ionInterface,
      final @NotNull MassSpectrometerWizardParameterFactory ms,
      final @NotNull WorkflowWizardParameterFactory workflow, final @NotNull File[] libraries) {
    final WizardSequence sequence = new WizardSequence();
    sequence.set(WizardPart.DATA_IMPORT, DataImportWizardParameterFactory.Data.create());
    sequence.set(WizardPart.ION_INTERFACE, ionInterface.create());
    sequence.set(WizardPart.IMS, IonMobilityWizardParameterFactory.NO_IMS.create());
    sequence.set(WizardPart.MS, ms.create());
    sequence.set(WizardPart.FILTER, FilterWizardParameterFactory.Filters.create());
    sequence.set(WizardPart.ANNOTATION, AnnotationWizardParameterFactory.Annotation.create());
    sequence.set(WizardPart.WORKFLOW, workflow.create());

    sequence.get(WizardPart.DATA_IMPORT).orElseThrow()
        .setParameter(DataImportWizardParameters.fileNames, new File[]{new File("test.mzML")});
    sequence.get(WizardPart.MS).orElseThrow()
        .setParameter(MassSpectrometerWizardParameters.polarity, WizardMsPolarity.Positive);
    sequence.get(WizardPart.ANNOTATION).orElseThrow()
        .setParameter(AnnotationWizardParameters.dataBaseFiles, libraries);
    if (workflow instanceof WorkflowLibraryGeneration) {
      // library generation requires the compound list of the local CSV database search
      final ParameterSet annotation = sequence.get(WizardPart.ANNOTATION).orElseThrow();
      annotation.setParameter(AnnotationWizardParameters.localCsvSearch, true);
      annotation.getParameter(AnnotationWizardParameters.localCsvSearch).getEmbeddedParameters()
          .setParameter(AnnotationLocalCSVDatabaseSearchParameters.dataBaseFile,
              new File("compounds.csv"));
      sequence.get(WizardPart.WORKFLOW).orElseThrow()
          .setParameter(WorkflowLibraryGenerationWizardParameters.exportPath,
              new File("library.msp"));
    }

    return workflow.getBatchBuilder(sequence).createQueue();
  }
}
