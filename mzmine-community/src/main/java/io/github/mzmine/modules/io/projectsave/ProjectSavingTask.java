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

package io.github.mzmine.modules.io.projectsave;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.main.MZmineConfiguration;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.tools.siriusapi.Sirius;
import io.github.mzmine.modules.visualization.projectmetadata.io.ProjectMetadataProjectIO;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.StreamCopy;
import io.github.mzmine.util.exceptions.ExceptionUtils;
import io.github.mzmine.util.files.FileAndPathUtil;
import io.github.mzmine.util.io.SemverVersionReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.Hashtable;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.ButtonType;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.TransformerConfigurationException;
import org.jetbrains.annotations.NotNull;
import org.xml.sax.SAXException;

public class ProjectSavingTask extends AbstractTask {

  public static final String VERSION_FILENAME = "MZMINE_VERSION";
  public static final String STANDALONE_FILENAME = "STANDALONE"; // only exists if it's a standalone project.
  public static final String CONFIG_FILENAME = MZmineConfiguration.CONFIG_FILE.getName();
  private static final Logger logger = Logger.getLogger(ProjectSavingTask.class.getName());
  private final ProjectSaveOption projectType;

  private final File saveFile;
  private final MZmineProjectImpl savedProject;
  private final int totalSaveItems;
  private final int finishedSaveItems = 0;
  // This hashtable maps raw data files to their ID within the saved project
  private final Hashtable<RawDataFile, String> dataFilesIDMap;
  private RawDataFileSaveHandler rawDataFileSaveHandler;
  private int currentStage;
  private String currentSavedObjectName;

  public ProjectSavingTask(MZmineProject project, ParameterSet parameters,
      @NotNull Instant moduleCallDate) {
    super(null, moduleCallDate);
    this.savedProject = (MZmineProjectImpl) project;
    this.saveFile = parameters.getValue(ProjectSaveAsParameters.projectFile);
    this.projectType = parameters.getValue(ProjectSaveAsParameters.option);
    dataFilesIDMap = new Hashtable<>();
    this.totalSaveItems = project.getDataFiles().length + project.getCurrentFeatureLists().size();

    // failed tasks just disappear from the task view, so tell the user that nothing was saved
    addTaskStatusListener((_, newStatus, _) -> {
      if (newStatus == TaskStatus.ERROR) {
        DialogLoggerUtil.showDialog(AlertType.ERROR, "Project was not saved",
            "Could not save project to %s\n%s".formatted(saveFile, getErrorMessage()), false);
      }
    });
  }

  @Override
  public String getTaskDescription() {
    if (currentSavedObjectName == null) {
      return "Saving project";
    }
    return "Saving project (" + currentSavedObjectName + ")";
  }

  @Override
  public double getFinishedPercentage() {

    if (totalSaveItems == 0) {
      return 0.0;
    }

    double currentItemProgress = 0.0;

    switch (currentStage) {
      case 2:
        if (rawDataFileSaveHandler != null) {
          currentItemProgress = rawDataFileSaveHandler.getProgress();
        }
        break;
      case 3:
        // todo update feature list saving progress
        break;
      case 4:
      case 5:
        return 1.0;
      default:
        return 0;
    }

    return (finishedSaveItems + currentItemProgress) / totalSaveItems;
  }

  @Override
  public void cancel() {

    logger.info("Canceling saving of project to " + saveFile);

    setStatus(TaskStatus.CANCELED);

    if (rawDataFileSaveHandler != null) {
      rawDataFileSaveHandler.cancel();
    }
  }

  @Override
  public void run() {
    try {
      logger.info("Saving project to " + saveFile);
      setStatus(TaskStatus.PROCESSING);

      if (Boolean.TRUE.equals(savedProject.isStandalone())
          && projectType == ProjectSaveOption.REFERENCING) {
        Optional<ButtonType> result = DialogLoggerUtil.showDialog(AlertType.WARNING,
            "Project warning",
            "The project was loaded from a standalone project. Saving as referencing will result in a project that cannot be opened. "
                + "Do you want to save as referencing project anyway?", ButtonType.YES,
            ButtonType.NO);
        // in batch the return is Optional.empty
        final boolean continueSaving = result.map(ButtonType.YES::equals).orElse(false);
        if (!continueSaving) {
          error(
              "The project was loaded from a standalone project. Saving as referencing will result in a project that cannot be opened. Save as standalone or update the imported project to referencing.");
          return;
        }
      }

      switch (projectType) {
        case STANDALONE -> savedProject.setStandalone(true);
        case REFERENCING -> savedProject.setStandalone(false);
      }

      // Update the location of the project
      // set the location before starting the save process, so we can also determine relative
      // paths for this project.
      savedProject.setProjectFile(saveFile);

      // Prepare a temporary ZIP file. We create this file in the same
      // directory as the final saveFile to avoid moving between
      // filesystems in the last stage (renameTo)

      // checking if directory exists first
      if (!FileAndPathUtil.createDirectory(saveFile.getParentFile())) {
        setErrorMessage("Could not create directories for file " + saveFile + " for writing.");
        setStatus(TaskStatus.ERROR);
        return;
      }

      File tempFile = File.createTempFile(saveFile.getName(), ".tmp", saveFile.getParentFile());
      tempFile.deleteOnExit();

      // Create a ZIP stream writing to the temporary file
      FileOutputStream tempStream = new FileOutputStream(tempFile);
      ZipOutputStream zipStream = new ZipOutputStream(tempStream);

      // Stage 1 - save version and configuration
      currentStage++;
      saveVersion(zipStream);
      saveStandalone(zipStream);
      saveConfiguration(zipStream);
      if (isCanceled()) {
        zipStream.close();
        tempFile.delete();
        return;
      }

      // Stage 2 - save RawDataFile objects
      currentStage++;
      saveRawDataFiles(zipStream);
      if (isCanceled()) {
        zipStream.close();
        tempFile.delete();
        return;
      }

      // Stage 3 - save project metadata
      currentStage++;
      currentSavedObjectName = "project metadata";
      ProjectMetadataProjectIO.saveToZip(zipStream);
      currentSavedObjectName = "raw file metadata";
      RawFileMetadataProjectIO.saveToZip(zipStream, savedProject);

      if (isCanceled()) {
        zipStream.close();
        tempFile.delete();
        return;
      }

      // Stage 4 - save PeakList objects
      currentStage++;
      savePeakLists(zipStream);
      if (isCanceled()) {
        zipStream.close();
        tempFile.delete();
        return;
      }

      // Stage 5 - finish and close the temporary ZIP file
      currentStage++;
      currentSavedObjectName = null;
      zipStream.close();

      // Final check for cancel
      if (isCanceled()) {
        tempFile.delete();
        return;
      }

      // stage 6 - copy sirius file, same filename as mzmine project, but .sirius
      if (Sirius.getSessionSpecificTempProject() != null) {
        logger.info("Saving SIRIUS project.");
        Sirius.copyDefaultProject(
            FileAndPathUtil.getRealFilePath(saveFile.getParentFile(), saveFile.getName(),
                ".sirius"));
      }

      // Move the temporary ZIP file to the final location
      if (saveFile.exists() && !saveFile.delete()) {
        throw new IOException("Could not delete old file " + saveFile);
      }

      boolean renameOK = tempFile.renameTo(saveFile);
      if (!renameOK) {
        throw new IOException(
            "Could not move the temporary file " + tempFile + " to the final location " + saveFile);
      }

      // Update the window title to reflect the new name of the project
      // if (MZmineCore.getDesktop() instanceof MainWindow) {
      // MainWindow mainWindow = (MainWindow) MZmineCore.getDesktop();
      // mainWindow.updateTitle();
      // }

      logger.info("Finished saving the project to " + saveFile);
      setStatus(TaskStatus.FINISHED);

      // add to last loaded projects
      MZmineCore.getConfiguration().getLastProjectsParameter().addFile(saveFile);

    } catch (Throwable e) {

      logger.log(Level.SEVERE, e.getMessage(), e);

      // set the message before the status, status listeners show it
      if (currentSavedObjectName == null) {
        setErrorMessage("Failed saving the project: " + ExceptionUtils.exceptionToString(e));
      } else {
        setErrorMessage(
            "Failed saving the project. Error while saving " + currentSavedObjectName + ": "
                + ExceptionUtils.exceptionToString(e));
      }
      setStatus(TaskStatus.ERROR);
    }
  }

  /**
   * Save the version info
   *
   * @throws java.io.IOException
   */
  private void saveVersion(ZipOutputStream zipStream) throws IOException {

    zipStream.putNextEntry(new ZipEntry(VERSION_FILENAME));

    String MZmineVersion = String.valueOf(SemverVersionReader.getMZmineVersion());

    zipStream.write(MZmineVersion.getBytes());

  }

  private void saveStandalone(ZipOutputStream zipStream) throws IOException {
    if (savedProject.isStandalone()) {
      zipStream.putNextEntry(new ZipEntry(STANDALONE_FILENAME));
      String MZmineVersion = STANDALONE_FILENAME;
      zipStream.write(MZmineVersion.getBytes());
    }
  }

  /**
   * Save the configuration file.
   *
   * @throws java.io.IOException
   */
  private void saveConfiguration(ZipOutputStream zipStream) throws IOException {

    logger.info("Saving configuration file");

    currentSavedObjectName = "configuration";

    zipStream.putNextEntry(new ZipEntry(CONFIG_FILENAME));

    try {
      File tempConfigFile = FileAndPathUtil.createTempFile("mzmineconfig", ".tmp");
      MZmineCore.getConfiguration().saveConfiguration(tempConfigFile);
      FileInputStream fileStream = new FileInputStream(tempConfigFile);

      StreamCopy copyMachine = new StreamCopy();
      copyMachine.copy(fileStream, zipStream);

      fileStream.close();
      tempConfigFile.delete();
    } catch (Exception e) {
      logger.log(Level.SEVERE, e.getMessage(), e);
      logger.warning("Could not save configuration" + ExceptionUtils.exceptionToString(e));
    }
  }

  /**
   * Save the raw data files
   */
  private void saveRawDataFiles(ZipOutputStream zipStream)
      throws IOException, ParserConfigurationException {

    AtomicBoolean finished = new AtomicBoolean(false);
    rawDataFileSaveHandler = new RawDataFileSaveHandler(savedProject, zipStream,
        Objects.requireNonNullElse(savedProject.isStandalone(), true), getModuleCallDate());
    rawDataFileSaveHandler.addTaskStatusListener((task, newStatus, oldStatus) -> {
      switch (newStatus) {
        case WAITING, PROCESSING -> {
        }
        case FINISHED -> {
          finished.set(true);
        }
        case CANCELED -> {
          finished.set(true);
          setStatus(TaskStatus.CANCELED);
        }
        case ERROR -> {
          finished.set(true);
          setErrorMessage("Error while saving raw data files.");
          setStatus(TaskStatus.ERROR);
        }
      }
    });
    MZmineCore.getTaskController().addTask(rawDataFileSaveHandler);

    while (!finished.get() && !isCanceled()) {
      try {
        Thread.sleep(100);
      } catch (InterruptedException e) {
        logger.log(Level.SEVERE, e.getMessage(), e);
      }
    }
  }

  /**
   * Save the feature lists
   *
   * @throws SAXException
   * @throws TransformerConfigurationException
   */
  private void savePeakLists(ZipOutputStream zipStream)
      throws IOException, TransformerConfigurationException, SAXException {

    final List<FeatureList> currentFeatureLists = savedProject.getCurrentFeatureLists();
    for (FeatureList featureList : currentFeatureLists) {
      FeatureListSaveTask saveTask = new FeatureListSaveTask((ModularFeatureList) featureList,
          zipStream);

      AtomicBoolean finished = new AtomicBoolean(false);
      saveTask.addTaskStatusListener((_, newStatus, _) -> {
        switch (newStatus) {
          case WAITING, PROCESSING -> {
          }
          case FINISHED, ERROR, CANCELED -> finished.set(true);
        }
      });
      MZmineCore.getTaskController().addTask(saveTask);

      while (!finished.get()) {
        try {
          Thread.sleep(50);
        } catch (InterruptedException e) {
          logger.log(Level.SEVERE, e.getMessage(), e);
        }
      }

      // never replace the old project file with one that misses a feature list
      if (saveTask.getStatus() == TaskStatus.ERROR) {
        error("Error while saving feature list %s: %s".formatted(featureList.getName(),
            saveTask.getErrorMessage()));
      } else if (saveTask.getStatus() == TaskStatus.CANCELED) {
        setStatus(TaskStatus.CANCELED);
      }

      if (isCanceled()) {
        break;
      }
    }
  }

}
