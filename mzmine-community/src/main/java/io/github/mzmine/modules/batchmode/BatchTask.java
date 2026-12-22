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

package io.github.mzmine.modules.batchmode;

import static io.github.mzmine.main.ConfigService.getPreference;
import static java.util.Objects.requireNonNullElse;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.gui.preferences.MZminePreferences;
import io.github.mzmine.javafx.concurrent.threading.FxThread;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.MZmineProcessingStep;
import io.github.mzmine.modules.batchmode.change_outfiles.ChangeOutputFilesUtils;
import io.github.mzmine.modules.batchmode.timing.StepMeasurement;
import io.github.mzmine.modules.batchmode.timing.StepStorageMeasurement;
import io.github.mzmine.modules.batchmode.timing.StepTimeMeasurement;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportParameters;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.EmbeddedParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesParameter;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelection;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.ProjectResultTask;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.taskcontrol.TaskController;
import io.github.mzmine.taskcontrol.TaskPriority;
import io.github.mzmine.taskcontrol.TaskService;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.taskcontrol.impl.WrappedTask;
import io.github.mzmine.taskcontrol.threadpools.ThreadPoolTask;
import io.github.mzmine.taskcontrol.utils.TaskUtils;
import io.github.mzmine.util.ExitCode;
import io.github.mzmine.util.MemoryMapSnapshot;
import io.github.mzmine.util.MemoryMapStorageStats;
import io.github.mzmine.util.files.ExtensionFilters;
import io.github.mzmine.util.files.FileAndPathUtil;
import io.github.mzmine.util.io.CsvWriter;
import java.io.File;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.scene.control.Alert.AlertType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Batch mode task
 */
public class BatchTask extends AbstractTask {

  private static final Logger logger = Logger.getLogger(BatchTask.class.getName());
  /**
   * Name of the measurement that covers the whole batch instead of a single step.
   */
  public static final String WHOLE_BATCH_NAME = "WHOLE BATCH";
  private final BatchQueue queue;
  private final AtomicReference<@Nullable ThreadPoolTask> activeThreadPoolTask = new AtomicReference<>();
  private final AtomicReference<@Nullable WrappedTask[]> activeWrappedTasks = new AtomicReference<>();
  // advanced parameters
  private final int stepsPerDataset;
  private final int totalSteps;
  private final boolean useAdvanced;
  private final int datasets;
  private final List<StepTimeMeasurement> stepTimes = new ArrayList<>();
  // collected in parallel to stepTimes - temp file (MemoryMapStorage) statistics per step
  private final List<StepStorageMeasurement> stepStorageStats = new ArrayList<>();
  private final boolean runGCafterBatchStep;
  // guards against logging the final summary twice, as run() has multiple exit paths
  private boolean summaryPrinted = false;
  private int processedSteps;
  /**
   * 1-based number of the step within the current dataset that is running, or of the last step that
   * ran once the batch has stopped. 0 before the first step starts. Unlike {@link #processedSteps}
   * this is not advanced after a step, so error messages logged after the batch stopped still name
   * the step that actually failed.
   */
  private int currentStepNumber = 0;
  private @Nullable List<File> subDirectories;
  private List<RawDataFile> createdDataFiles;
  private List<RawDataFile> previousCreatedDataFiles;
  private List<FeatureList> createdFeatureLists;
  private List<FeatureList> previousCreatedFeatureLists;
  private boolean skipOnError = false;
  private Boolean searchSubdirs;
  private Boolean createResultsDir;
  private File parentDir;
  private int currentDataset;
  /**
   * The project this batch runs on. Replaced if a step results in a different project, e.g., by
   * loading a project without merging, see {@link ProjectResultTask}.
   */
  private volatile @NotNull MZmineProject project;

  BatchTask(@NotNull MZmineProject project, @NotNull ParameterSet parameters,
      @NotNull Instant moduleCallDate) {
    this(project, parameters, moduleCallDate,
        null); // we don't create any new data here, date is irrelevant, too.
  }

  /**
   * @param project the project this batch runs on. Steps may replace this project, see
   *                {@link ProjectResultTask}.
   */
  public BatchTask(final @NotNull MZmineProject project, final @NotNull ParameterSet parameters,
      final @NotNull Instant moduleCallDate, final @Nullable List<File> subDirectories) {
    super(null, moduleCallDate);
    startProject(project);
    this.runGCafterBatchStep = requireNonNullElse(
        getPreference(MZminePreferences.runGCafterBatchStep), false);

    setName("Batch task");
    this.queue = parameters.getParameter(BatchModeParameters.batchQueue).getValue();

    // advanced parameters
    useAdvanced = false;
//    useAdvanced = parameters.getParameter(BatchModeParameters.advanced).getValue();
    if (useAdvanced) {
      // if sub directories is set - the input and output files are changed to each sub directory
      // each sub dir is processed sequentially as a different dataset
      AdvancedBatchModeParameters advanced = parameters.getParameter(BatchModeParameters.advanced)
          .getEmbeddedParameters();
      skipOnError = advanced.getValue(AdvancedBatchModeParameters.skipOnError);
      searchSubdirs = advanced.getValue(AdvancedBatchModeParameters.includeSubdirectories);
      createResultsDir = advanced.getValue(AdvancedBatchModeParameters.createResultsDirectory);
      parentDir = advanced.getValue(AdvancedBatchModeParameters.processingParentDir);
      this.subDirectories = subDirectories;
      datasets = subDirectories == null || subDirectories.isEmpty() ? 1 : subDirectories.size();
    } else {
      datasets = 1;
    }
    stepsPerDataset = queue.size();
    totalSteps = stepsPerDataset * datasets;
  }

  /**
   * Batch-last selections must only contain results from the active project.
   *
   * @param project the initial or replacement project for this batch
   */
  private void startProject(@NotNull final MZmineProject project) {
    createdDataFiles = List.of();
    createdFeatureLists = List.of();
    previousCreatedDataFiles = List.of();
    previousCreatedFeatureLists = List.of();
    this.project = project;
  }

  /**
   * Runs all tasks in a single {@link ThreadPoolTask} on the {@link TaskController#getExecutor()}
   * default executor
   *
   * @param method     for logging
   * @param tasksToRun list will be cleared after scheduling to avoid memory leak in long running
   *                   tasks. all tasks will be organized by ThreadPool
   * @return the {@link TaskStatus} of the carrier task reflecting the worst case of the sub tasks
   * meaning that if any had an error > cancel > finished
   */
  private TaskStatus runInTaskPool(final MZmineProcessingModule method,
      final List<Task> tasksToRun) {
    TaskController taskController = MZmineCore.getTaskController();
    var description = "%s on %d items".formatted(method.getName(), tasksToRun.size());
    var threadPoolTask = ThreadPoolTask.createDefaultTaskManagerPool(description, tasksToRun);
    // clear tasks to not leak the long running tasks by keeping them alive
    tasksToRun.clear();
    // Submit the tasks to the task controller for processing
    // this runs the ThreadPoolTask on this thread (blocking) and calls all sub tasks in the default executor
    setActiveThreadPoolTask(threadPoolTask);
    final WrappedTask finishedTask;
    try {
      WrappedTask completedTask = taskController.runTaskOnThisThreadBlocking(threadPoolTask);
      finishedTask = completedTask;
    } finally {
      activeThreadPoolTask.compareAndSet(threadPoolTask, null);
    }
    if (finishedTask == null) {
      return TaskStatus.ERROR;
    }

    String errorMessage = finishedTask.getErrorMessage();
    if (finishedTask.getStatus() == TaskStatus.ERROR) {
      // not needed as this is done by caller - just important to set this task to error
//      if (DesktopService.isGUI()) {
//        FxThread.runLater(
//            () -> DialogLoggerUtil.showErrorDialog("Batch had errors and stopped", errorMessage));
//      }
      error(errorMessage);
      return TaskStatus.ERROR;
    }

    return finishedTask.getActualTask().getStatus();
  }

  @Override
  public void run() {
    Instant batchStart = Instant.now();
    setStatus(TaskStatus.PROCESSING);
    logger.info("Starting a batch of " + totalSteps + " steps");

    try {
      // run batch that may fail with error message
      // BatchTask is often run directly without WrappedTask, so handling of error message is important
      runBatchQueue();
    } catch (Throwable e) {
      error(e.getMessage(), e instanceof Exception ? (Exception) e : null);
      // in case of an exception
      // regular errors are already handled in the runBatchQueue methods
      if (getErrorMessage() != null && !getErrorMessage().isBlank()) {
        if (DesktopService.isGUI()) {
          FxThread.runLater(
              () -> DialogLoggerUtil.showErrorDialog("EXCEPTION Batch had errors and stopped",
                  getErrorMessage()));
        }
      }
      // still report the steps that did finish before the exception
      finishBatchMeasurements(batchStart, false);
      return;
    }

    if (getStatus() == TaskStatus.ERROR && getErrorMessage() != null) {
      logger.log(Level.WARNING, getErrorMessage());
    }

    // isCanceled() is also true for ERROR
    if (isCanceled()) {
      finishBatchMeasurements(batchStart, false);
      return;
    }

    logger.info("Finished a batch of " + totalSteps + " steps");
    setStatus(TaskStatus.FINISHED);
    finishBatchMeasurements(batchStart, true);
  }

  /**
   * Appends the {@link #WHOLE_BATCH_NAME} summary row and logs all measurements. Called on every
   * exit path of {@link #run()} so that the numbers of the finished steps are also reported when
   * the batch stopped early. Only the first call produces output.
   *
   * @param batchStart      start of the batch, used for the whole batch wall clock time
   * @param finishedSuccess false if the batch stopped early by exception, error or cancel
   */
  private void finishBatchMeasurements(@NotNull final Instant batchStart,
      final boolean finishedSuccess) {
    if (summaryPrinted) {
      return;
    }
    summaryPrinted = true;

    final Duration duration = Duration.between(batchStart, Instant.now());
    if (runGCafterBatchStep) {
      System.gc();
    }
    stepTimes.add(new StepTimeMeasurement(0, WHOLE_BATCH_NAME, duration, runGCafterBatchStep));
    printBatchMeasurements(finishedSuccess);
  }

  private void runBatchQueue() {
    int errorDataset = 0;
    currentDataset = -1;
    String datasetName = "";
    // Process individual batch steps
    for (int i = 0; i < totalSteps; i++) {
      // at the end of one dataset, clear the project and start over again
      if (useAdvanced && currentStep() == 0 && subDirectories != null) {
        // replace the old project by an empty one
        startProject(ProjectService.getProjectManager().clearProject(project));
        currentDataset++;

        // print and reset per-dataset step measurements (timing + temp file usage)
        if (!stepStorageStats.isEmpty()) {
          printBatchMeasurements(getStatus() == TaskStatus.FINISHED);
          stepTimes.clear();
          stepStorageStats.clear();
        }

        // change files
        File datasetDir = subDirectories.get(currentDataset);
        datasetName = datasetDir.getName();
        File[] allFiles = FileAndPathUtil.findFilesInDirFlat(datasetDir,
            ExtensionFilters.ALL_MS_DATA_FILTER, true, searchSubdirs);

        logger.info(
            String.format("Processing batch dataset %s (%d/%d)", datasetName, currentDataset + 1,
                datasets));

        if (allFiles.length != 0) {
          // set files to import
          if (!queue.setImportFiles(allFiles, null, null)) {
            if (skipOnError) {
              processedSteps += stepsPerDataset;
              continue;
            } else {
              setStatus(TaskStatus.ERROR);
              setErrorMessage(
                  "Could not set data files in advanced batch mode. Will cancel all jobs. "
                      + datasetName);
              return;
            }
          }
          // set files to output
          setOutputFiles(parentDir, createResultsDir, datasetName);

        } else {
          errorDataset++;
          logger.info("No data files found in directory: " + datasetName);
          // no data files
          if (skipOnError) {
            processedSteps += stepsPerDataset;
            continue;
          } else {
            setStatus(TaskStatus.ERROR);
            setErrorMessage("No data files found in directory: " + datasetName);
            return;
          }
        }
      }

      // run step stepNumber (0 based)
      final int stepNumber = i % stepsPerDataset;
      currentStepNumber = stepNumber + 1;
      Instant start = Instant.now();
      final MemoryMapSnapshot storageBefore = MemoryMapStorageStats.snapshot();

      // the heavy lifting
      processQueueStep(stepNumber);
      processedSteps++;

      Duration duration = Duration.between(start, Instant.now());
      if (runGCafterBatchStep) {
        System.gc();
      }
      final MemoryMapSnapshot storageAfter = MemoryMapStorageStats.snapshot();
      final String stepName = queue.get(stepNumber).getModule().getName();
      final StepTimeMeasurement stepTime = new StepTimeMeasurement(stepNumber + 1, stepName,
          duration, runGCafterBatchStep);
      final StepStorageMeasurement stepStorage = new StepStorageMeasurement(stepNumber + 1,
          stepName, storageBefore, storageAfter);
      stepTimes.add(stepTime);
      stepStorageStats.add(stepStorage);
      // log each finished step right away so the measurements survive a failing or canceled batch
      logStepMeasurement(new StepMeasurement(stepTime, stepStorage));

      // If we are canceled or ran into error, stop here
      if (getStatus() == TaskStatus.ERROR) {
        errorDataset++;
        DialogLoggerUtil.showDialog(AlertType.ERROR, "Batch processing error",
            "An error occurred while processing batch step %d.\n%s".formatted(stepNumber + 1,
                getErrorMessage()), false);
        if (skipOnError && datasets - currentDataset > 0) {
          // skip to next dataset
          logger.info("Error in dataset: " + datasetName + " total error datasets:" + errorDataset);
          processedSteps = (processedSteps / stepsPerDataset + 1) * stepsPerDataset;
          continue;
        }
      }
      if (isCanceled()) {
        return;
      }
    }
  }

  /**
   * Timing, heap and temp file usage of all collected steps, followed by a
   * {@link #WHOLE_BATCH_NAME} summary row. Pairs {@link #stepTimes} and {@link #stepStorageStats}
   * by index. The summary row uses the measured wall clock of the whole batch (which also covers
   * overhead outside of the steps) and falls back to the sum of the step times while the batch is
   * still running. Its storage columns are the sums of the per-step deltas, its live columns are
   * the latest snapshot and therefore not a sum.
   *
   * @return an unmodifiable list, empty while no step has finished yet
   */
  public @NotNull List<StepMeasurement> getStepMeasurements() {
    final int steps = stepStorageStats.size();
    if (steps == 0) {
      return List.of();
    }
    final List<StepMeasurement> measurements = new ArrayList<>(steps + 1);
    for (int i = 0; i < steps; i++) {
      measurements.add(new StepMeasurement(stepTimes.get(i), stepStorageStats.get(i)));
    }

    // the trailing WHOLE BATCH timing entry is only added once the batch has finished
    final StepTimeMeasurement wholeBatch = stepTimes.size() > steps ? stepTimes.get(steps) : null;
    // round to 3 decimals to keep the CSV clean
    final double totalSeconds = wholeBatch != null ? wholeBatch.secondsToFinish() : round3(
        stepTimes.stream().limit(steps).mapToDouble(StepTimeMeasurement::secondsToFinish).sum());
    final long totalFiles = stepStorageStats.stream()
        .mapToLong(StepStorageMeasurement::filesCreatedInStep).sum();
    final double totalReservedGB = round3(
        stepStorageStats.stream().mapToDouble(StepStorageMeasurement::reservedGBInStep).sum());
    final double totalUsedGB = round3(
        stepStorageStats.stream().mapToDouble(StepStorageMeasurement::usedGBInStep).sum());

    final StepStorageMeasurement last = stepStorageStats.getLast();
    final String heap = wholeBatch != null ? wholeBatch.usedHeapGB() : null;
    measurements.add(
        new StepMeasurement(new StepTimeMeasurement(0, totalSeconds, WHOLE_BATCH_NAME, heap),
            new StepStorageMeasurement(0, WHOLE_BATCH_NAME, totalFiles, totalReservedGB,
                totalUsedGB, last.liveFiles(), last.liveUsedGB())));

    return List.copyOf(measurements);
  }

  /**
   * Logs the measurement of a single finished step. Called directly after each step so that timing
   * and memory numbers are available even if a later step fails or the batch is canceled before
   * {@link #printBatchMeasurements(boolean)} runs.
   */
  private void logStepMeasurement(@NotNull final StepMeasurement measurement) {
    logger.info(measurement.toString());
  }

  /**
   * Logs {@link #getStepMeasurements()} as a single CSV.
   *
   * @param finishedSuccess false adds a marker below the summary so that partial measurements of a
   *                        batch that stopped early are not mistaken for a full run
   */
  private void printBatchMeasurements(final boolean finishedSuccess) {
    final List<StepMeasurement> measurements = getStepMeasurements();
    if (measurements.isEmpty()) {
      // not a single step finished - still report why the batch stopped
      if (!finishedSuccess) {
        logger.info(incompleteBatchMarker());
      }
      return;
    }
    final String csv = CsvWriter.writeToString(measurements, StepMeasurement.class, '\t', true);
    final String marker = finishedSuccess ? ""
        : "\n%s The %s row covers the wall clock time until the batch stopped, its temp file columns only sum the steps listed above.".formatted(
            incompleteBatchMarker(), WHOLE_BATCH_NAME);
    // stripTrailing drops the trailing row separator so that the marker ends up on its own line
    logger.info("""
        Batch step measurements (timing + temp file usage)
        %s%s""".formatted(csv.stripTrailing(), marker));
  }

  /**
   * Names the reason the batch stopped and how far it got, logged below an incomplete summary.
   */
  private @NotNull String incompleteBatchMarker() {
    final String reason = switch (getStatus()) {
      case ERROR -> "error: " + Objects.requireNonNullElse(getErrorMessage(), "unknown");
      case CANCELED -> "canceled";
      // the batch may still be running when a dataset summary is printed in advanced batch mode
      case WAITING, PROCESSING, FINISHED -> "stopped early";
    };
    // currentStepNumber, not processedSteps, as the latter already counts the step that failed
    return "INCOMPLETE BATCH: stopped in step %d of %d (%s).".formatted(
        Math.max(currentStepNumber, 1), totalSteps, reason);
  }

  private static double round3(final double value) {
    return Math.round(value * 1e3) / 1e3;
  }

  private void setOutputFiles(final File parentDir, final boolean createResultsDir,
      final String datasetName) {
    File exportPath = createDatasetExportPath(parentDir, createResultsDir, datasetName);
    var countChanged = ChangeOutputFilesUtils.applyTo(queue, exportPath);

    if (countChanged == 0) {
      logger.info(
          "No output steps were changes... Make sure to include steps that include filename parameters for export");
      throw new IllegalStateException(
          "No output steps were changes... Make sure to include steps that include filename parameters for export");
    } else {
      logger.info("Changed output for n steps=" + countChanged);
    }
  }

  private File createDatasetExportPath(final File parentDir, final boolean createResultsDir,
      final String datasetName) {
    if (createResultsDir) {
      return Paths.get(parentDir.getPath(), "results", datasetName, datasetName).toFile();
    } else {
      return Paths.get(parentDir.getPath(), datasetName, datasetName).toFile();
    }
  }

  public List<StepTimeMeasurement> getStepTimes() {
    return stepTimes;
  }

  public int currentStep() {
    return processedSteps % stepsPerDataset;
  }

  private void processQueueStep(int stepNumber) {
    logger.info("Starting step # " + (stepNumber + 1));

    // Run next step of the batch
    MZmineProcessingStep<?> currentStep = queue.get(stepNumber);
    MZmineProcessingModule method = (MZmineProcessingModule) currentStep.getModule();
    ParameterSet batchStepParameters = currentStep.getParameterSet();

    final List<FeatureList> beforeFeatureLists = getProject().getCurrentFeatureLists();
    final List<RawDataFile> beforeDataFiles = getProject().getCurrentRawDataFiles();

    // If the last step did not produce any data files or feature lists, use
    // the ones from the previous step
    if (createdDataFiles.isEmpty()) {
      createdDataFiles = previousCreatedDataFiles;
    }
    if (createdFeatureLists.isEmpty()) {
      createdFeatureLists = previousCreatedFeatureLists;
    }

    // Update the RawDataFilesParameter parameters to reflect the current
    // state of the batch
    for (Parameter<?> p : batchStepParameters.getParameters()) {
      if (p instanceof RawDataFilesParameter rdp) {
        RawDataFile[] createdFiles = createdDataFiles.toArray(new RawDataFile[0]);
        final RawDataFilesSelection selectedFiles = rdp.getValue();
        if (selectedFiles == null) {
          setStatus(TaskStatus.ERROR);
          setErrorMessage("Invalid parameter settings for module " + method.getName() + ": "
              + "Missing parameter value for " + p.getName());
          return;
        }
        selectedFiles.setBatchLastFiles(createdFiles);
      }
    }

    if (!setBatchlastFeatureListsToParamSet(method, batchStepParameters)) {
      return;
    }

    // Check if the parameter settings are valid
    ArrayList<String> messages = new ArrayList<String>();
    boolean paramsCheck = batchStepParameters.checkParameterValues(getProject(), messages);
    if (!paramsCheck) {
      setStatus(TaskStatus.ERROR);
      setErrorMessage(
          "Invalid parameter settings for module " + method.getName() + ": " + Arrays.toString(
              messages.toArray()));
      return;
    }

    List<Task> currentStepTasks = new ArrayList<>();
    final Instant moduleCallDate = Instant.now();
    logger.finest(() -> "Module " + method.getName() + " called at " + moduleCallDate.toString()
        + " with parameters " + batchStepParameters.cloneParameterSet(true).toString());
    final ExitCode exitCode = method.runModule(getProject(), batchStepParameters, currentStepTasks,
        moduleCallDate);
    logger.finest(
        () -> "Module " + method.getName() + " created " + currentStepTasks.size() + " tasks");

    if (exitCode != ExitCode.OK) {
      setStatus(TaskStatus.ERROR);
      setErrorMessage("Could not start batch step " + method.getName());
      return;
    }

    // If current step didn't produce any tasks, continue with next step
    if (currentStepTasks.isEmpty()) {
      // this might be the case for AllSpectralDataImportModule if all files are already loaded
      // special option to skip already imported files in the AllSpectralDataImportParameters
      // add skipped files
      setLastFilesIfAllDataImportStep(batchStepParameters);
      if (getStatus() == TaskStatus.ERROR) {
        return;
      }
      return;
    }

    // keep the tasks that may replace the project as the task list is cleared on scheduling
    final List<ProjectResultTask> projectResultTasks = currentStepTasks.stream()
        .filter(ProjectResultTask.class::isInstance).map(ProjectResultTask.class::cast).toList();

    // submit as ThreadPoolTask
    final TaskStatus status;
    // create ThreadPool
    if (currentStepTasks.size() > 1) {
      status = runInTaskPool(method, currentStepTasks);
    } else {
      // Submit the tasks to the task controller for processing
      status = runTasksIndividually(currentStepTasks);
    }

    if (status != TaskStatus.FINISHED) {
      return;
    }

    if (!applyResultProject(method, projectResultTasks)) {
      return;
    }

    createdDataFiles = new ArrayList<>(getProject().getCurrentRawDataFiles());
    createdFeatureLists = new ArrayList<>(getProject().getCurrentFeatureLists());
    createdDataFiles.removeAll(beforeDataFiles);
    createdFeatureLists.removeAll(beforeFeatureLists);
    createdFeatureLists.removeIf(FeatureList::isExcludedFromBatchLastSelection);

    // special option to skip already imported files in the AllSpectralDataImportParameters
    // add skipped files
    setLastFilesIfAllDataImportStep(batchStepParameters);
    if (getStatus() == TaskStatus.ERROR) {
      return;
    }

    // Clear the saved data files and feature lists. Save them to the
    // "previous" lists, in case the next step does not produce any new data
    if (!createdDataFiles.isEmpty()) {
      previousCreatedDataFiles = createdDataFiles;
    }
    if (!createdFeatureLists.isEmpty()) {
      previousCreatedFeatureLists = createdFeatureLists;
    }
  }

  /**
   * Continues the batch on the result project of the step if it differs from the current batch
   * project. The tasks themselves replace the project in the
   * {@link io.github.mzmine.project.ProjectManager}.
   *
   * @param projectResultTasks the finished tasks of the step that declare a result project
   * @return false on error if the step resulted in more than one project
   */
  private boolean applyResultProject(@NotNull final MZmineProcessingModule method,
      @NotNull final List<ProjectResultTask> projectResultTasks) {
    // identity set, projects are never equal to another instance
    final Set<MZmineProject> resultProjects = Collections.newSetFromMap(new IdentityHashMap<>());
    for (final ProjectResultTask task : projectResultTasks) {
      final MZmineProject resultProject = task.getResultProject();
      if (resultProject != null) {
        resultProjects.add(resultProject);
      }
    }

    if (resultProjects.size() > 1) {
      error("Batch step %s resulted in %d different projects but only one is supported.".formatted(
          method.getName(), resultProjects.size()));
      return false;
    }
    if (resultProjects.isEmpty()) {
      return true;
    }

    final MZmineProject resultProject = resultProjects.iterator().next();
    if (resultProject != project) {
      logger.info("Batch step %s replaced the project. Continuing on the new project.".formatted(
          method.getName()));
      startProject(resultProject);
    }
    return true;
  }

  /**
   * Runs all tasks in the {@link TaskController}
   *
   * @param tasksToRun this list will be cleared after scheduling the tasks to avoid memory leaks
   *                   during long running tasks
   * @return TaskStatus of all tasks, the first cancel or error will be returned without checking
   * the rest of the threads
   */
  private TaskStatus runTasksIndividually(List<Task> tasksToRun) {
    final WrappedTask[] wrappedTasks = TaskService.getController()
        .addTasks(tasksToRun.toArray(new Task[0]));
    tasksToRun.clear(); // do not keep the instance alive during long-running tasks

    setActiveWrappedTasks(wrappedTasks);
    final TaskStatus result;
    try {
      result = TaskUtils.waitForTasksToFinish(this, wrappedTasks);
      waitForSubmittedTasksToExit(wrappedTasks);
    } finally {
      activeWrappedTasks.compareAndSet(wrappedTasks, null);
    }

    if (Arrays.stream(wrappedTasks).anyMatch(t -> t.getStatus() == TaskStatus.ERROR)) {
      // decision: TaskUtils already set the first sub task error, later sub tasks are set to ERROR
      // without a message when this task errors, so do not overwrite it
      if (getStatus() != TaskStatus.ERROR) {
        error(Arrays.stream(wrappedTasks).filter(t -> t.getStatus() == TaskStatus.ERROR)
            .map(WrappedTask::getErrorMessage).filter(Objects::nonNull).findFirst()
            .orElse("Batch step had an error, see log file."));
      }
      return TaskStatus.ERROR;
    }
    return result;
  }

  private void setLastFilesIfAllDataImportStep(final ParameterSet batchStepParameters) {
    if (AllSpectralDataImportParameters.isParameterSetClass(batchStepParameters)) {
      var loadedRawDataFiles = AllSpectralDataImportParameters.getLoadedRawDataFiles(getProject(),
          (AllSpectralDataImportParameters) batchStepParameters);

      // because of concurrency - the project may not have all the new raw data files - but all newly created files are in createdDataFiles
      Set<RawDataFile> files = new HashSet<>(loadedRawDataFiles);
      files.addAll(createdDataFiles);
      loadedRawDataFiles = new ArrayList<>(files);

      // loaded should always be >= created as we are at most skipping files
      if (loadedRawDataFiles.size() >= createdDataFiles.size()) {
        createdDataFiles = loadedRawDataFiles;
        previousCreatedDataFiles = createdDataFiles;
      } else {
        setStatus(TaskStatus.ERROR);
        setErrorMessage(
            "Wanted to set the last batch files from raw data import but failed because less data files were imported than expected.\n"
                + "expected %d  but loaded %d".formatted(loadedRawDataFiles.size(),
                createdDataFiles.size()));
      }
    }
  }

  /**
   * Recursively sets the last feature lists to the parameters since there might be embedded
   * parameters.
   *
   * @return false on error
   */
  private boolean setBatchlastFeatureListsToParamSet(MZmineProcessingModule method,
      ParameterSet batchStepParameters) {
    // Update the FeatureListsParameter parameters to reflect the current
    // state of the batch
    for (Parameter<?> p : batchStepParameters.getParameters()) {
      if (p instanceof FeatureListsParameter featureListsParameter) {
        FeatureList[] createdFlists = createdFeatureLists.toArray(new FeatureList[0]);
        final FeatureListsSelection selectedFeatureLists = featureListsParameter.getValue();
        if (selectedFeatureLists == null) {
          setStatus(TaskStatus.ERROR);
          setErrorMessage("Invalid parameter settings for module " + method.getName() + ": "
              + "Missing parameter value for " + p.getName());
          return false;
        }
        selectedFeatureLists.setBatchLastFeatureLists(createdFlists);
      } else if (p instanceof EmbeddedParameterSet embedded) {
        if (!setBatchlastFeatureListsToParamSet(method, embedded.getEmbeddedParameters())) {
          return false;
        }
      }
    }
    return true;
  }

  @Override
  public TaskPriority getTaskPriority() {
    // to not block mzmine when run with single thread
    return TaskPriority.HIGH;
  }

  @Override
  public double getFinishedPercentage() {
    if (totalSteps == 0) {
      return 0;
    }
    return (double) processedSteps / totalSteps;
  }

  @Override
  public String getTaskDescription() {
    // 1 before the first step started, so that the description does not read "step 0"
    final int step = Math.max(currentStepNumber, 1);
    if (datasets > 1) {
      if (stepsPerDataset == 0) {
        return "Batch mode";
      } else {
        return String.format("Batch step %d/%d of dataset %d/%d", step, stepsPerDataset,
            currentDataset + 1, datasets);
      }
    } else {
      return String.format("Batch step %d/%d", step, totalSteps);
    }
  }

  public BatchQueue getQueueCopy() {
    return queue.clone();
  }

  /**
   * @return the project this batch runs on. This may be a different project than the batch was
   * started on if a step replaced the project, e.g., by loading a project without merging.
   */
  public @NotNull MZmineProject getProject() {
    return project;
  }

  @Override
  public void cancel() {
    super.cancel();
    final ThreadPoolTask poolTask = activeThreadPoolTask.get();
    if (poolTask != null) {
      poolTask.cancel();
    }
    final WrappedTask[] wrappedTasks = activeWrappedTasks.get();
    if (wrappedTasks != null) {
      for (final WrappedTask wrappedTask : wrappedTasks) {
        wrappedTask.cancel();
      }
    }
  }

  private void setActiveThreadPoolTask(final @NotNull ThreadPoolTask poolTask) {
    activeThreadPoolTask.set(poolTask);
    if (isCanceled()) {
      poolTask.cancel();
    }
  }

  private void setActiveWrappedTasks(final @NotNull WrappedTask[] wrappedTasks) {
    activeWrappedTasks.set(wrappedTasks);
    if (isCanceled()) {
      for (final WrappedTask wrappedTask : wrappedTasks) {
        wrappedTask.cancel();
      }
    }
  }

  /**
   * TaskUtils observes task status, which can become canceled while a worker is still unwinding.
   * Keep this batch task alive until each wrapper has either skipped queued work or exited run.
   */
  private void waitForSubmittedTasksToExit(final @NotNull WrappedTask[] wrappedTasks) {
    boolean interrupted = false;
    try {
      while (Arrays.stream(wrappedTasks).anyMatch(task -> !task.isExecutionComplete())) {
        interrupted |= Thread.interrupted();
        if (interrupted || isCanceled()) {
          for (final WrappedTask task : wrappedTasks) {
            task.cancel();
          }
        }
        java.util.concurrent.locks.LockSupport.parkNanos(10_000_000L);
      }
    } finally {
      if (interrupted) {
        Thread.currentThread().interrupt();
      }
    }
  }

  @Nullable
  public List<FeatureList> getLatestCreatedFeatureLists() {
    if (createdFeatureLists != null && !createdFeatureLists.isEmpty()) {
      return createdFeatureLists;
    }
    return previousCreatedFeatureLists;
  }
}
