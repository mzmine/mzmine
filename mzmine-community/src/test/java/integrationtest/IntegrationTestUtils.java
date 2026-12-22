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

package integrationtest;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.compoundlist.CompoundRowSelection;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.MZmineProcessingStep;
import io.github.mzmine.modules.batchmode.BatchModeModule;
import io.github.mzmine.modules.batchmode.BatchQueue;
import io.github.mzmine.modules.batchmode.BatchTask;
import io.github.mzmine.modules.impl.MZmineProcessingStepImpl;
import io.github.mzmine.modules.io.export_features_csv.CSVExportModularModule;
import io.github.mzmine.modules.io.export_features_csv.CSVExportModularParameters;
import io.github.mzmine.modules.io.export_features_csv.CSVExportModularTask;
import io.github.mzmine.modules.io.export_features_gnps.fbmn.FeatureListRowsFilter;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportModule;
import io.github.mzmine.modules.io.import_spectral_library.SpectralLibraryImportModule;
import io.github.mzmine.modules.io.projectload.ProjectLoaderParameters;
import io.github.mzmine.modules.io.projectload.ProjectOpeningTask;
import io.github.mzmine.modules.tools.output_compare_csv.CheckResult;
import io.github.mzmine.modules.tools.output_compare_csv.CheckResult.Severity;
import io.github.mzmine.modules.tools.output_compare_csv.CompareModularCsvParameters;
import io.github.mzmine.modules.tools.output_compare_csv.CompareModularCsvTask;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.parametertypes.combowithinput.FieldSeparator;
import io.github.mzmine.parameters.parametertypes.filenames.FileNameParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileNamesParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileSelectionType;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.XMLUtils;
import io.github.mzmine.util.files.FileAndPathUtil;
import io.github.mzmine.util.io.SemverVersionReader;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.file.Files;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Logger;
import javax.xml.parsers.ParserConfigurationException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.xml.sax.SAXException;

public class IntegrationTestUtils {

  private static final Logger logger = Logger.getLogger(IntegrationTestUtils.class.getName());

  @NotNull
  public static File urlToFile(@Nullable final URL url) {
    if (url == null) {
      throw new RuntimeException("URL is null");
    }
    return new File(url.getFile());
  }

  /**
   * Executes a batch comparison process using the provided batch file.
   *
   * @param batchFile                 the relative path string of the batch file to be executed
   * @param baseCsvFile               the relative path string  of the base CSV file for comparison
   * @param tempDir                   the temporary directory for intermediate files during
   *                                  execution
   * @param overrideDataFiles         optional array of relative path strings  for data files that
   *                                  override batch defaults (null or empty means no overrides)
   * @param overrideSpectralLibraries optional array of relative path strings  for spectral library
   *                                  files that override batch defaults (null or empty means no
   *                                  overrides)
   * @return a list of CheckResult objects containing the comparison results; the list is empty if
   * all comparisons are successful
   */
  public static List<CheckResult> runBatchCompareToCsv(String batchFile, String baseCsvFile,
      File tempDir, @Nullable String @Nullable [] overrideDataFiles,
      @Nullable String @Nullable [] overrideSpectralLibraries, @Nullable File overrideMetadataFile,
      boolean checkImportedFilesAndLibraries) {

    final URL batch = IntegrationTestUtils.class.getClassLoader().getResource(batchFile);
    final URL expectedResultsUrl = IntegrationTestUtils.class.getClassLoader()
        .getResource(baseCsvFile);

    final @Nullable File @Nullable [] files =
        overrideDataFiles != null ? Arrays.stream(overrideDataFiles).filter(Objects::nonNull)
            .map(str -> IntegrationTestUtils.class.getClassLoader().getResource(str))
            .filter(Objects::nonNull).map(IntegrationTestUtils::urlToFile).toArray(File[]::new)
            : null;

    final @Nullable File @Nullable [] libraries =
        overrideSpectralLibraries != null ? Arrays.stream(overrideSpectralLibraries)
            .filter(Objects::nonNull)
            .map(str -> IntegrationTestUtils.class.getClassLoader().getResource(str))
            .filter(Objects::nonNull).map(IntegrationTestUtils::urlToFile).toArray(File[]::new)
            : null;

    if (Objects.requireNonNullElse(files, new File[0]).length != Objects.requireNonNullElse(
        overrideDataFiles, new File[0]).length) {
      throw new RuntimeException("Not all data files were found");
    }

    if (Objects.requireNonNullElse(libraries, new File[0]).length != Objects.requireNonNullElse(
        overrideSpectralLibraries, new File[0]).length) {
      throw new RuntimeException("Not all libraries were found");
    }

    return runBatchCompareToCsv(urlToFile(batch), urlToFile(expectedResultsUrl), tempDir, files,
        libraries, overrideMetadataFile, checkImportedFilesAndLibraries);
  }

  /**
   * Executes a batch comparison process using the provided batch file.
   *
   * @param batchFile                      the batch file to be executed
   * @param baseCsvFile                    the base CSV file for comparison
   * @param tempDir                        the temporary directory for intermediate files during
   *                                       execution
   * @param overrideDataFiles              optional array of files for data files (null or empty
   *                                       means no overrides)
   * @param overrideSpectralLibraries      optional array of spectral library files that override
   *                                       batch defaults (null or empty means no overrides)
   * @param checkImportedFilesAndLibraries checks if the number of imported files matches the number
   *                                       of the file overrides
   * @return a list of CheckResult objects containing the comparison results; the list is empty if
   * all comparisons are successful
   */
  public static List<CheckResult> runBatchCompareToCsv(File batchFile, File baseCsvFile,
      File tempDir, @Nullable File @Nullable [] overrideDataFiles,
      @Nullable File @Nullable [] overrideSpectralLibraries, @Nullable File overrideMetadataFile,
      boolean checkImportedFilesAndLibraries) {

    final String batchFileName = batchFile.getName();
    final File csvExportFile = runBatchGetExportedCsv(batchFile, tempDir, overrideDataFiles,
        overrideSpectralLibraries, overrideMetadataFile, checkImportedFilesAndLibraries);

    return getCsvComparisonResults(baseCsvFile, csvExportFile, batchFileName);
  }


  public static List<CheckResult> runBatchCompareToCsv(@NotNull final IntegrationTest test,
      String expectedResultsFullPath) {
    final URL resource = IntegrationTestUtils.class.getClassLoader()
        .getResource(expectedResultsFullPath);
    return runBatchCompareToCsv(test.batchFile(), urlToFile(resource), test.tempDir(),
        test.rawFiles(), test.specLibs(), test.metadataFile(),
        test.checkImportedFilesAndLibraries());
  }

  /**
   * Runs a batch and returns the file of the exported modular csv file. This method can be used if
   * multiple comparisons shall be done, e.g., a purposefully failing test.
   */
  public static @NotNull File runBatchGetExportedCsv(@NotNull String batchFile,
      @NotNull File tempDir, @Nullable String @Nullable [] overrideDataFiles,
      @Nullable String @Nullable [] overrideSpectralLibraries, @Nullable File overrideMetadataFile,
      boolean checkImportedFilesAndLibraries) {

    final URL batch = IntegrationTestUtils.class.getClassLoader().getResource(batchFile);
    final @Nullable File @Nullable [] files =
        overrideDataFiles != null ? Arrays.stream(overrideDataFiles).filter(Objects::nonNull)
            .map(str -> IntegrationTestUtils.class.getClassLoader().getResource(str))
            .filter(Objects::nonNull).map(IntegrationTestUtils::urlToFile).toArray(File[]::new)
            : null;

    final @Nullable File @Nullable [] libraries =
        overrideSpectralLibraries != null ? Arrays.stream(overrideSpectralLibraries)
            .filter(Objects::nonNull)
            .map(str -> IntegrationTestUtils.class.getClassLoader().getResource(str))
            .filter(Objects::nonNull).map(IntegrationTestUtils::urlToFile).toArray(File[]::new)
            : null;

    if (Objects.requireNonNullElse(files, new File[0]).length != Objects.requireNonNullElse(
        overrideDataFiles, new File[0]).length) {
      throw new RuntimeException("Not all data files were found");
    }

    if (Objects.requireNonNullElse(libraries, new File[0]).length != Objects.requireNonNullElse(
        overrideSpectralLibraries, new File[0]).length) {
      throw new RuntimeException("Not all libraries were found");
    }

    return runBatchGetExportedCsv(urlToFile(batch), tempDir, files, libraries, overrideMetadataFile,
        checkImportedFilesAndLibraries);
  }

  public static File runBatchGetExportedCsv(@NotNull final IntegrationTest test,
      boolean checkImportedFilesAndLibraries) {
    return runBatchGetExportedCsv(test.batchFile(), test.tempDir(), test.rawFiles(),
        test.specLibs(), test.metadataFile(), checkImportedFilesAndLibraries);
  }

  /**
   * Runs a batch and returns the file of the exported modular csv file. This method can be used if
   * multiple comparisons shall be done, e.g., a purposefully failing test.
   */
  public static @NotNull File runBatchGetExportedCsv(File batchFile, File tempDir,
      @Nullable File @Nullable [] overrideDataFiles, File[] overrideSpectralLibraries,
      @Nullable File overrideMetadataFile, boolean checkImportedFilesAndLibraries) {

    final MZmineProject project = new MZmineProjectImpl();
    ProjectService.getProjectManager().setCurrentProject(project);
    final String batchFileName = batchFile.getName();

    final BatchQueue queue = loadBatchFromFile(batchFile);
    // some paths like the normalization file might be wrong absolute paths
    // now try to change other files before that
    // the raw files, metadata, spectral libraries are changed later
    tryChangeInputFiles(queue, batchFile);

    final File csvExportFile = addOrModifyModularCsvExportStep(batchFileName, tempDir, queue);

    final BatchTask batchTask = BatchModeModule.runBatchQueue(queue, project, overrideDataFiles,
        overrideMetadataFile, overrideSpectralLibraries, null, Instant.now(), null, null);

    if (checkImportedFilesAndLibraries) {
      // the batch may have replaced the project, e.g., by loading a project
      final MZmineProject resultProject = batchTask != null ? batchTask.getProject() : project;
      checkImportedFilesAndLibraries(overrideDataFiles, overrideSpectralLibraries, batchFileName,
          resultProject);
    }

    if (batchTask == null || batchTask.getStatus() != TaskStatus.FINISHED) {
      throw new RuntimeException(
          "Batch task for batch file %s did not finish".formatted(batchFileName));
    }
    if (batchFile.getParentFile().getName().equals("workshop_dataset")) {
      normalizeWorkshopVersions(batchFile.getParentFile(), csvExportFile);
    }
    return csvExportFile;
  }

  /**
   * Replace only the exact expected versions so missing or incorrect versions still fail comparison.
   *
   * @param directory workshop batch and input files
   * @param export temporary CSV used for comparison and fixture regeneration
   */
  private static void normalizeWorkshopVersions(@NotNull final File directory,
      @NotNull final File export) {
    final File database = new File(directory, "fake_is_norm.csv");
    final Instant modified = Instant.ofEpochMilli(database.lastModified());
    try {
      final String csv = Files.readString(export.toPath())
          .replace("fake_is_norm.csv (" + modified + ")", "fake_is_norm.csv (${modified})")
          .replace("mzmine (" + SemverVersionReader.getMZmineVersion() + ")", "mzmine (${version})");
      Files.writeString(export.toPath(), csv);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /// search for input files next to the batch file, like normalization files
  private static void tryChangeInputFiles(BatchQueue queue, File batchFile) {
    final File parentFile = batchFile.getParentFile();
    for (MZmineProcessingStep<MZmineProcessingModule> step : queue) {
      final MZmineProcessingModule module = step.getModule();
      if (module instanceof AllSpectralDataImportModule
          || module instanceof SpectralLibraryImportModule) {
        // data files, libraries, metadata is replaced in a different step
        continue;
      }

      final ParameterSet params = step.getParameterSet();
      ParameterUtils.streamParametersDeep(params, FileNameParameter.class)
          .filter(p -> p.getType() == FileSelectionType.OPEN).forEach(fp -> {
            final File value = fp.getValue();
            final File existingFile = findExistingFileInPath(value, parentFile);
            fp.setValue(existingFile);
          });

      ParameterUtils.streamParametersDeep(params, FileNamesParameter.class).forEach(fp -> {
        final var files = fp.getValue();
        final File[] existingFiles = new File[files.length];
        for (int i = 0; i < files.length; i++) {
          existingFiles[i] = findExistingFileInPath(files[i], parentFile);
        }
        fp.setValue(existingFiles);
      });
    }
  }

  private static File findExistingFileInPath(File file, File directory) {
    // Use the workshop fixture's timestamp even if the original absolute path exists locally.
    if (file.exists() && !file.getName().equals("fake_is_norm.csv")) {
      return file;
    }
    final String name = FileAndPathUtil.getFileNameFromPath(file);
    final File newFile = new File(directory, name);
    if (newFile.exists()) {
      return newFile;
    }
    throw new RuntimeException(
        "File %s not found in directory %s and not found at original path %s".formatted(name,
            directory.getAbsolutePath(), file.getPath()));
  }

  private static void checkImportedFilesAndLibraries(@Nullable File @Nullable [] overrideDataFiles,
      @Nullable File @Nullable [] overrideSpectralLibraries, @NotNull String batchFileName,
      @NotNull MZmineProject project) {
    logger.info("Batch task for file %s finished. Batch resulted in %d feature lists.".formatted(
        batchFileName, project.getNumberOfFeatureLists()));
    if (overrideDataFiles != null && overrideDataFiles.length != project.getNumberOfDataFiles()) {
      throw new RuntimeException(
          "Batch task for file %s loaded %d/%d files.".formatted(batchFileName,
              overrideDataFiles.length, project.getNumberOfDataFiles()));
    }
    if (overrideSpectralLibraries != null
        && overrideSpectralLibraries.length != project.getNumberOfLibraries()) {
      throw new RuntimeException(
          "Batch task for file %s loaded %d/%d spectral libraries.".formatted(batchFileName,
              overrideSpectralLibraries.length, project.getCurrentSpectralLibraries().size()));
    }
  }

  /**
   * Loads a batch mode from a batch file or throws an exception.
   */
  public static @NotNull BatchQueue loadBatchFromFile(File batchFile) {
    final List<String> batchLoadErrors = new ArrayList<>();
    final BatchQueue queue;
    try {
      queue = BatchQueue.loadFromXml(ProjectService.getProject(),
          XMLUtils.load(batchFile).getDocumentElement(), batchLoadErrors,
          true);
    } catch (ParserConfigurationException | IOException | SAXException e) {
      throw new RuntimeException("Error while loading batch file" + e);
    }
    return queue;
  }

  /**
   * @param expectedResultsFullPath path string to the expected results.
   * @param batchExportedFile       the exported csv file.
   * @param batchFileName           the batch name for logging.
   * @return A list of check results. empty if everything was ok.
   */
  public static List<@NotNull CheckResult> getCsvComparisonResults(
      @NotNull String expectedResultsFullPath, File batchExportedFile, String batchFileName) {

    return getCsvComparisonResults(
        urlToFile(IntegrationTestUtils.class.getClassLoader().getResource(expectedResultsFullPath)),
        batchExportedFile, batchFileName);
  }

  /**
   * Compares two CSV files and returns a list of checks with the comparison results.
   *
   * @param expectedResultsFile the expected results CSV file to be used as the base for comparison
   * @param batchExportedFile   the exported CSV file to compare against the expected results
   * @param batchFileName       the name of the batch file associated with this comparison, used for
   *                            error reporting
   * @return a list of CheckResult with the level warning or error. All checks were successful if
   * the list is empty.
   */
  @NotNull
  public static List<@NotNull CheckResult> getCsvComparisonResults(File expectedResultsFile,
      File batchExportedFile, String batchFileName) {
    CompareModularCsvParameters param = (CompareModularCsvParameters) new CompareModularCsvParameters().cloneParameterSet();
    param.setParameter(CompareModularCsvParameters.baseFile, expectedResultsFile);
    param.setParameter(CompareModularCsvParameters.compareFile, batchExportedFile);
    param.setParameter(CompareModularCsvParameters.filterLevel, Severity.WARN);
    param.setParameter(CompareModularCsvParameters.outFile, false);

    final CompareModularCsvTask comparisonTask = new CompareModularCsvTask(Instant.now(), param);
    comparisonTask.run();
    if (comparisonTask.getStatus() != TaskStatus.FINISHED) {
      return List.of(CheckResult.create("Comparison failed", Severity.ERROR,
          "Comparison check task did not finish for batch file %s".formatted(batchFileName)));
    }
    return comparisonTask.getChecks();
  }

  /**
   * Adds or modifies a modular CSV export step in the provided batch queue. If the last step in the
   * queue is already a CSV export step, its parameters are updated. Otherwise, a new CSV export
   * step is added to the queue with default parameters. The CSV export file is automatically named
   * based on the provided batch name and a random UUID.
   *
   * @param batchName the name of the batch, used to construct the name of the CSV export file.
   * @param tempDir   the temporary directory where the CSV export file will be created.
   * @param queue     the batch queue to which the modular CSV export step will be added or
   *                  modified.
   * @return the file representing the created CSV export file.
   */
  public static @NotNull File addOrModifyModularCsvExportStep(String batchName, File tempDir,
      BatchQueue queue) {
    final MZmineProcessingStep<MZmineProcessingModule> last = queue.getLast();
    final File csvExportFile = new File(tempDir,
        "modular_export_%s_%s.csv".formatted(batchName, UUID.randomUUID().toString()));
    if (last.getModule().getName().equals(CSVExportModularModule.MODULE_NAME)) {
      final ParameterSet parameters = last.getParameterSet();
      parameters.setParameter(CSVExportModularParameters.filename, csvExportFile);
    } else {
      final ParameterSet parameters = CSVExportModularParameters.create(csvExportFile,
          FeatureListRowsFilter.ALL, true, ";", FieldSeparator.COMMA,
          new FeatureListsSelection(FeatureListsSelectionType.BATCH_LAST_FEATURELISTS),
          CompoundRowSelection.ALL_FEATURE_ROWS);
      queue.add(
          new MZmineProcessingStepImpl<>(MZmineCore.getModuleInstance(CSVExportModularModule.class),
              parameters));
    }
//    csvExportFile.deleteOnExit();
    return csvExportFile;
  }

  /**
   * @param projectFile relative file path to the project in the resources folder.
   * @return The exported feature list.
   */
  static @NotNull File loadProjectExportFeatureList(File tempDir, String projectFile) {
    final URL resource = IntegrationTestUtils.class.getClassLoader().getResource(projectFile);
    return loadProjectExportFeatureList(tempDir, urlToFile(resource));
  }

  static @NotNull File loadProjectExportFeatureList(File tempDir, File projectFile) {
    // clear old porject
    ProjectService.getProjectManager().setCurrentProject(new MZmineProjectImpl());

    var parameters = (ProjectLoaderParameters) new ProjectLoaderParameters().cloneParameterSet();
    parameters.setParameter(ProjectLoaderParameters.projectFile, projectFile);
    ProjectOpeningTask task = new ProjectOpeningTask(ProjectService.getProject(), parameters,
        Instant.now());
    task.run();

    // new project created in project opening task
    final MZmineProject loadedProject = Objects.requireNonNull(task.getResultProject());

    final FeatureList finalFlist = loadedProject.getCurrentFeatureLists().stream()
        .max(Comparator.comparingInt(fl -> fl.getName().length())).get();

    final File csvExportFile = new File(tempDir,
        "modular_export_%s_%s.csv".formatted(projectFile.getName(), UUID.randomUUID().toString()));

    final CSVExportModularTask exportTask = new CSVExportModularTask(
        new ModularFeatureList[]{(ModularFeatureList) finalFlist}, csvExportFile, ",", ";",
        FeatureListRowsFilter.ALL, true, Instant.now(), CompoundRowSelection.ALL_FEATURE_ROWS);
    exportTask.run();
    return csvExportFile;
  }
}
