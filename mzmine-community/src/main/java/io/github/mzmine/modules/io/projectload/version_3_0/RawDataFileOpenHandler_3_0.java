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

package io.github.mzmine.modules.io.projectload.version_3_0;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.MZmineProcessingStep;
import io.github.mzmine.modules.batchmode.BatchModeModule;
import io.github.mzmine.modules.batchmode.BatchModeParameters;
import io.github.mzmine.modules.batchmode.BatchQueue;
import io.github.mzmine.modules.batchmode.BatchTask;
import io.github.mzmine.modules.io.import_spectral_library.SpectralLibraryImportParameters;
import io.github.mzmine.modules.io.projectload.ProjectLoaderParameters;
import io.github.mzmine.modules.io.projectload.RawDataFileOpenHandler;
import io.github.mzmine.modules.io.projectsave.RawDataFileSaveHandler;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileNameParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileNamesParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileSelectionType;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilePlaceholder;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesParameter;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelectionType;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.TaskPriority;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.StreamCopy;
import io.github.mzmine.util.XMLUtils;
import io.github.mzmine.util.ZipUtils;
import io.github.mzmine.util.files.FileAndPathUtil;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.stream.Collectors;
import java.util.zip.ZipFile;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;
import org.jetbrains.annotations.NotNull;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

public class RawDataFileOpenHandler_3_0 extends AbstractTask implements RawDataFileOpenHandler {

  public static final String TEMP_RAW_DATA_FOLDER = "mzmine_msdatafiles_temp";
  private static final Logger logger = Logger.getLogger(RawDataFileOpenHandler_3_0.class.getName());
  private int numSteps = 1;
  private int processedSteps = 0;

  private InputStream batchFileStream;
  private MZmineProject project;
  private AbstractTask currentTask;
  private ZipFile zipFile;
  private boolean importSpectralLibraries = false;

  public RawDataFileOpenHandler_3_0(@NotNull Instant moduleCallDate) {
    super(null, moduleCallDate);
  }

  public InputStream getBatchFileStream() {
    return batchFileStream;
  }

  public void setBatchFileStream(InputStream batchFileStream) {
    this.batchFileStream = batchFileStream;
  }

  public MZmineProject getProject() {
    return project;
  }

  public void setProject(MZmineProject project) {
    this.project = project;
  }

  @Override
  public void run() {
    setStatus(TaskStatus.PROCESSING);
    if (batchFileStream != null) {
      try {
        if (!loadRawDataFiles()) {
          // keep a specific message, e.g., the missing spectral libraries in headless mode
          final String message = getErrorMessage();
          if (message == null || message.isBlank()) {
            setErrorMessage("Error while loading raw data files.");
          }
          setStatus(TaskStatus.ERROR);
          return;
        }
      } catch (InterruptedException e) {
        setErrorMessage("Error while loading raw data files.");
        logger.log(Level.SEVERE, e.getMessage(), e);
        setStatus(TaskStatus.ERROR);
        return;
      }
    }

    setStatus(TaskStatus.FINISHED);
  }

  private List<BatchQueue> loadBatchQueues() throws IOException {

    final List<BatchQueue> queues = new ArrayList<>();

    File tempFile = null;
    FileOutputStream fstream = null;
    try {
      tempFile = FileAndPathUtil.createTempFile(RawDataFileSaveHandler.TEMP_FILE_NAME, ".tmp");
      fstream = new FileOutputStream(tempFile);
      StreamCopy copyMachine = new StreamCopy();
      copyMachine.copy(batchFileStream, fstream);

      final Document batchQueuesDocument = XMLUtils.load(tempFile);

      final XPathFactory factory = XPathFactory.newInstance();
      final XPath xpath = factory.newXPath();

      final XPathExpression expr = xpath.compile("//" + RawDataFileSaveHandler.ROOT_ELEMENT + "/"
          + RawDataFileSaveHandler.BATCH_QUEUES_ROOT);

      final NodeList nodes = (NodeList) expr.evaluate(batchQueuesDocument, XPathConstants.NODESET);
      if (nodes.getLength() != 1) {
        logger.warning(
            () -> "NodeList for element " + RawDataFileSaveHandler.BATCH_QUEUES_ROOT + " is != 1.");
      }

      final Element batchQueuesRoot = (Element) nodes.item(0);
      final NodeList batchQueues = batchQueuesRoot.getElementsByTagName(
          RawDataFileSaveHandler.BATCH_QUEUE_ELEMENT);

      for (int i = 0; i < batchQueues.getLength(); i++) {
        Element queueElement = (Element) batchQueues.item(i);

        List<String> errorMessages = new ArrayList<>();
        BatchQueue batchQueue = BatchQueue.loadFromXml(queueElement, errorMessages, true);
        // TODO decide what to do with the warnings here
        if (!errorMessages.isEmpty()) {
          logger.log(Level.WARNING, "Warnings during batch file import:");
          for (final String errorMessage : errorMessages) {
            logger.log(Level.WARNING, errorMessage);
          }
        }

        if (!batchQueue.isEmpty()) {
          queues.add(batchQueue);
        }
      }

    } catch (IOException | XPathExpressionException | ParserConfigurationException |
             SAXException e) {
      logger.log(Level.SEVERE, "Error while opening loading raw data file batch queue.", e);
    } finally {
      if (tempFile != null) {
        tempFile.delete();
      }
      if (fstream != null) {
        fstream.close();
      }
    }
    return queues;
  }

  @Override
  public String getTaskDescription() {
    return "Importing raw data files from project. Processing import batch step " + (processedSteps
        + 1) + "/" + numSteps + ".";
  }

  @Override
  public double getFinishedPercentage() {
    return currentTask != null ? (double) (processedSteps) / numSteps : 0d;
  }

  public boolean loadRawDataFiles() throws InterruptedException {
    if (batchFileStream == null) {
      return false;
    }

    try {
      List<BatchQueue> batchQueues = loadBatchQueues();
      numSteps = batchQueues.size();

      Path tempDir = FileAndPathUtil.createTempDirectory(TEMP_RAW_DATA_FOLDER);

      for (BatchQueue batchQueue : batchQueues) {
        final ParameterSet param = ConfigService.getConfiguration()
            .getModuleParameters(BatchModeModule.class).cloneParameterSet();

        resolvePathsUnpackFiles(batchQueue, tempDir);
        // before the batch runs, so a missing library cannot stop the MS data import in the GUI
        if (!applySpectralLibraryImportOption(batchQueue)) {
          return false;
        }

        param.setParameter(BatchModeParameters.batchQueue, batchQueue);

        currentTask = new BatchTask(project, param, Instant.now(), null);
        currentTask.run();

        if (currentTask.getStatus() == TaskStatus.ERROR) {
          error(currentTask.getErrorMessage());
          return false;
        }
        if (!currentTask.isFinished()) {
          return false;
        }

        processedSteps++;
      }

    } catch (IOException e) {
      logger.log(Level.WARNING, "Cannot load batch queues for raw data import.", e);
      setErrorMessage("Cannot load batch queues for raw data import.");
      setStatus(TaskStatus.ERROR);
      return false;
    }
    return true;
  }

  @Override
  public TaskPriority getTaskPriority() {
    return TaskPriority.HIGH;
  }

  /**
   * Unpacks all raw data files of the given batch queue into the tempDir.
   *
   * @param batchQueue the batch queue.
   * @param tempDir    The temp dir.
   */
  private void resolvePathsUnpackFiles(BatchQueue batchQueue, @NotNull final Path tempDir)
      throws IOException {
    final String separator = System.getProperty("file.separator");
    for (MZmineProcessingStep<MZmineProcessingModule> step : batchQueue) {
      for (Parameter<?> parameter : step.getParameterSet().getParameters()) {
        if (parameter instanceof FileNamesParameter fnp) {
          File[] files = fnp.getValue();
          File[] newFiles = new File[files.length];
          for (int i = 0; i < files.length; i++) {
            final File file = files[i];
            String path = file.getPath();
            Matcher matcher = RawDataFileSaveHandler.DATA_FILE_PATTERN.matcher(path);
            if (matcher.matches()) {
              path = matcher.group(2);
              ZipUtils.unzipDirectory(path.replaceAll("\\\\", "/"), zipFile,
                  tempDir.toFile()); // always "/" in zips
              path = path.replace("\\", separator); // appropriate separator afterwards
              newFiles[i] = new File(tempDir.toFile(), path);
            } else {
              newFiles[i] = files[i];
            }
          }
          fnp.setValue(newFiles);
        } else if (parameter instanceof RawDataFilesParameter rfp) {
          if (rfp.getValue().getSelectionType() == RawDataFilesSelectionType.SPECIFIC_FILES) {
            // we set specific files during export. We might have to adjust the paths if we saved
            // the files to zip and unpack them
            final RawDataFilePlaceholder[] specificFilesPlaceholders = rfp.getValue()
                .getSpecificFilesPlaceholders();
            var newPlaceholders = new RawDataFilePlaceholder[specificFilesPlaceholders.length];
            for (int i = 0; i < specificFilesPlaceholders.length; i++) {
              RawDataFilePlaceholder placeholder = specificFilesPlaceholders[i];
              if (placeholder.getAbsolutePath() != null) {
                Matcher matcher = RawDataFileSaveHandler.DATA_FILE_PATTERN.matcher(
                    placeholder.getAbsolutePath());
                // if the matcher matches, we have to replace the path.
                if (matcher.matches()) {
                  String filename = matcher.group(2);
                  newPlaceholders[i] = new RawDataFilePlaceholder(placeholder.getName(),
                      new File(tempDir.toFile(), filename).getAbsolutePath());
                } else {
                  newPlaceholders[i] = placeholder;
                }
              } else {
                newPlaceholders[i] = new RawDataFilePlaceholder(placeholder.getName(), null);
              }
            }
            rfp.getValue().setSpecificFiles(newPlaceholders);
          }
        } else if ((parameter instanceof FileNameParameter fnp && fnp.getValue() != null) || (
            parameter instanceof OptionalParameter<?> op
                && op.getEmbeddedParameter() instanceof FileNameParameter && op.isSelected())) {
          // eg like metadata
          final FileNameParameter fnp = switch (parameter) {
            case FileNameParameter p -> p;
            case OptionalParameter<?> p -> ((FileNameParameter) p.getEmbeddedParameter());
            default -> null;
          };
          if (fnp == null || fnp.getType() != FileSelectionType.OPEN) {
            continue;
          }
          final File file = fnp.getValue();
          // check if the file was actually saved in the project
          final Matcher matcher = RawDataFileSaveHandler.DATA_FILE_PATTERN.matcher(
              file.getPath());
          if (matcher.matches()) {
            String fileInZip = matcher.group(2);
            ZipUtils.unzipDirectory(fileInZip.replaceAll("\\\\", "/"), zipFile,
                tempDir.toFile()); // always "/" in zips
            fileInZip = fileInZip.replace("\\", separator); // appropriate separator afterwards

            final File unzipped = new File(tempDir.toFile(), fileInZip);
            if (!unzipped.exists()) {
              throw new IllegalStateException("Expected file " + file.getName()
                  + " to be included in the project, but file was not found.");
            }
            fnp.setValue(unzipped);
          }
        }
      }
    }
  }

  @Override
  public void setZipFile(ZipFile zipFile) {
    this.zipFile = zipFile;
  }

  @Override
  public void setImportSpectralLibraries(final boolean importSpectralLibraries) {
    this.importSpectralLibraries = importSpectralLibraries;
  }

  /**
   * Applies the option to import the spectral libraries of the project to a replayed MS data import
   * queue before it runs. If the option is off, all library files are removed from the queue. If it
   * is on, library files that do not exist anymore are removed and listed in a notification in the
   * GUI. In headless mode, missing library files set this task to error instead.
   *
   * @param batchQueue the replayed queue, changed in place
   * @return true if the queue can run, false if this task was set to error
   */
  boolean applySpectralLibraryImportOption(@NotNull final BatchQueue batchQueue) {
    if (!importSpectralLibraries) {
      final List<File> skipped = removeSpectralLibraryFiles(batchQueue, _ -> true);
      if (!skipped.isEmpty()) {
        logger.info(() -> "Skipped the import of %d spectral libraries listed in the project."
            .formatted(skipped.size()));
      }
      return true;
    }

    // decision: removed before the headless check, the queue does not run if this fails
    final List<File> missing = removeSpectralLibraryFiles(batchQueue,
        Predicate.not(File::exists));
    if (missing.isEmpty()) {
      return true;
    }

    final String missingPaths = missing.stream().map(File::getAbsolutePath)
        .collect(Collectors.joining("\n"));
    if (DesktopService.isHeadLess()) {
      error("""
          Cannot open the project because these spectral library files of the project do not exist:
          %s
          Restore the files or turn off "%s" in the project import.""".formatted(missingPaths,
          ProjectLoaderParameters.importProjectLibraries.getName()));
      return false;
    }

    // decision: the GUI opens the project without the missing libraries, matches load without them
    DialogLoggerUtil.showWarningNotification("Spectral libraries not found", """
        Opened the project without these spectral libraries because the files do not exist:
        %s""".formatted(missingPaths));
    return true;
  }

  /**
   * Removes spectral library files from all steps of the queue that list libraries in
   * {@link SpectralLibraryImportParameters#dataBaseFiles}.
   *
   * @param batchQueue the queue, changed in place
   * @param filter     selects the library files to remove
   * @return the removed library files in queue order
   */
  static @NotNull List<File> removeSpectralLibraryFiles(@NotNull final BatchQueue batchQueue,
      @NotNull final Predicate<File> filter) {
    final String libraryParameterName = SpectralLibraryImportParameters.dataBaseFiles.getName();
    final List<File> removed = new ArrayList<>();
    for (final MZmineProcessingStep<MZmineProcessingModule> step : batchQueue) {
      for (final Parameter<?> parameter : step.getParameterSet().getParameters()) {
        if (!(parameter instanceof FileNamesParameter fnp) || !fnp.getName()
            .equals(libraryParameterName)) {
          continue;
        }
        final File[] files = fnp.getValue();
        if (files == null || files.length == 0) {
          continue;
        }
        final List<File> kept = new ArrayList<>();
        for (final File file : files) {
          if (filter.test(file)) {
            removed.add(file);
          } else {
            kept.add(file);
          }
        }
        fnp.setValue(kept.toArray(File[]::new));
      }
    }
    return removed;
  }
}
