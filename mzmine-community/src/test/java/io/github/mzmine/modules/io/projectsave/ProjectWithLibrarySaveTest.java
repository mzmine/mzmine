package io.github.mzmine.modules.io.projectsave;

import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.SimpleFeatureListAppliedMethod;
import io.github.mzmine.modules.MZmineRunnableModule;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectionModule;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectionParameters;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectors;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.centroid.CentroidMassDetectorParameters;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.library_to_featurelist.SpectralLibraryToFeatureListModule;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.library_to_featurelist.SpectralLibraryToFeatureListParameters;
import io.github.mzmine.modules.io.projectload.ProjectLoadModule;
import io.github.mzmine.modules.io.projectload.ProjectLoaderParameters;
import io.github.mzmine.modules.visualization.projectmetadata.table.MetadataTable;
import io.github.mzmine.modules.visualization.projectmetadata.table.columns.StringMetadataColumn;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelection;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelection;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.util.spectraldb.entry.DBEntryField;
import io.github.mzmine.util.spectraldb.entry.SpectralDBEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibrary;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import testutils.MZmineTestUtil;
import testutils.TaskResult;

/**
 * Spectral libraries that were converted to feature lists are raw data files in the project but
 * cannot be restored. They must not prevent saving or opening a project.
 */
class ProjectWithLibrarySaveTest {

  private static final String RAW_FILE = "rawdatafiles/additional/dia_classification/sciex_dda.mzML";
  private static final String RAW_NAME = "sciex_dda.mzML";
  // same name as the raw data file except for the format, metadata must still not be mixed up
  private static final String LIBRARY_NAME = "sciex_dda.mgf";

  // unpacked raw data files may still be open
  @TempDir(cleanup = CleanupMode.NEVER)
  Path tempDir;

  @BeforeAll
  static void initMzmine() {
    MZmineTestUtil.startMzmineCore();
  }

  @BeforeEach
  @AfterEach
  void cleanProject() {
    MZmineTestUtil.cleanProject();
  }

  @ParameterizedTest
  @EnumSource(ProjectSaveOption.class)
  void skipsLibraryAndKeepsEverythingElse(final @NotNull ProjectSaveOption option)
      throws Exception {
    MZmineTestUtil.importFiles(List.of(RAW_FILE), 60);
    final RawDataFile raw = MZmineTestUtil.getRawFromProject(RAW_NAME);
    final StringMetadataColumn group = new StringMetadataColumn("group");
    ProjectService.getMetadata().setValue(group, raw, "control");

    convertLibraryToFeatureLists();
    final RawDataFile libraryFile = MZmineTestUtil.getRawFromProject(LIBRARY_NAME);
    // steps on both files and only on the library
    detectMasses(raw, libraryFile);
    detectMasses(libraryFile);
    addFeatureList("raw only", raw);
    addFeatureList("raw and library", raw, libraryFile);

    saveAndReopen(option);

    Assertions.assertEquals(List.of(RAW_NAME),
        ProjectService.getProject().getCurrentRawDataFiles().stream().map(RawDataFile::getName)
            .toList());
    Assertions.assertEquals(List.of("raw only"),
        ProjectService.getProject().getCurrentFeatureLists().stream().map(FeatureList::getName)
            .toList());
    final RawDataFile loaded = MZmineTestUtil.getRawFromProject(RAW_NAME);
    Assertions.assertNotSame(raw, loaded);
    Assertions.assertNotNull(loaded.getScan(0).getMassList());
    final MetadataTable metadata = ProjectService.getMetadata();
    Assertions.assertEquals("control",
        metadata.getValue(metadata.getColumnByName("group"), loaded));
  }

  @ParameterizedTest
  @EnumSource(ProjectSaveOption.class)
  void opensProjectWithOnlyALibrary(final @NotNull ProjectSaveOption option) throws Exception {
    convertLibraryToFeatureLists();

    saveAndReopen(option);

    Assertions.assertEquals(0, ProjectService.getProject().getNumberOfDataFiles());
    Assertions.assertTrue(ProjectService.getProject().getCurrentFeatureLists().isEmpty());
  }

  private void convertLibraryToFeatureLists() throws Exception {
    final File libraryFile = Files.writeString(tempDir.resolve(LIBRARY_NAME), "").toFile();
    final SpectralLibrary library = new SpectralLibrary(null, libraryFile);
    library.addEntry(new SpectralDBEntry(null, new double[]{100d, 200d}, new double[]{50d, 100d},
        Map.of(DBEntryField.NAME, "compound", DBEntryField.PRECURSOR_MZ, 500d)));
    ProjectService.getProject().addSpectralLibrary(library);

    final ParameterSet parameters = new SpectralLibraryToFeatureListParameters().cloneParameterSet();
    parameters.setParameter(SpectralLibraryToFeatureListParameters.libraries,
        new SpectralLibrarySelection());
    runModule(SpectralLibraryToFeatureListModule.class, parameters);
    Assertions.assertEquals(1, ProjectService.getProject().getCurrentFeatureLists().size());
  }

  private static void detectMasses(final @NotNull RawDataFile... files) throws Exception {
    final ParameterSet detector = new CentroidMassDetectorParameters().cloneParameterSet();
    detector.setParameter(CentroidMassDetectorParameters.noiseLevel, 0d);
    final ParameterSet parameters = new MassDetectionParameters().cloneParameterSet();
    parameters.setParameter(MassDetectionParameters.dataFiles, new RawDataFilesSelection(files));
    parameters.setParameter(MassDetectionParameters.scanSelection, ScanSelection.ALL_SCANS);
    parameters.getParameter(MassDetectionParameters.massDetector)
        .setValue(MassDetectors.CENTROID, detector);
    runModule(MassDetectionModule.class, parameters);
  }

  private static void addFeatureList(final @NotNull String name,
      final @NotNull RawDataFile... files) {
    final ModularFeatureList featureList = new ModularFeatureList(name, null, files);
    for (final RawDataFile file : files) {
      featureList.setSelectedScans(file, List.<Scan>copyOf(file.getScans()));
    }
    // loading requires at least one applied method
    featureList.addDescriptionOfAppliedTask(
        new SimpleFeatureListAppliedMethod(MassDetectionModule.class,
            new MassDetectionParameters().cloneParameterSet(), Instant.now()));
    ProjectService.getProject().addFeatureList(featureList);
  }

  private void saveAndReopen(final @NotNull ProjectSaveOption option) throws Exception {
    final File projectFile = tempDir.resolve("project.mzmine").toFile();
    final ParameterSet saveParameters = new ProjectSaveAsParameters().cloneParameterSet();
    saveParameters.setParameter(ProjectSaveAsParameters.projectFile, projectFile);
    saveParameters.setParameter(ProjectSaveAsParameters.option, option);
    runModule(ProjectSaveAsModule.class, saveParameters);

    MZmineTestUtil.cleanProject();
    final ParameterSet loadParameters = new ProjectLoaderParameters().cloneParameterSet();
    loadParameters.setParameter(ProjectLoaderParameters.projectFile, projectFile);
    loadParameters.setParameter(ProjectLoaderParameters.mergeOntoExisting, false);
    loadParameters.setParameter(ProjectLoaderParameters.keepLibraries, false);
    loadParameters.setParameter(ProjectLoaderParameters.loadProjectConfiguration, false);
    runModule(ProjectLoadModule.class, loadParameters);
  }

  private static void runModule(final @NotNull Class<? extends MZmineRunnableModule> module,
      final @NotNull ParameterSet parameters) throws Exception {
    final TaskResult result = MZmineTestUtil.callModuleWithTimeout(60, module, parameters);
    Assertions.assertInstanceOf(TaskResult.FINISHED.class, result, result.description());
  }
}
