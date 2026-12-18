package io.github.mzmine.modules.io.projectload.version_3_0;

import io.github.mzmine.gui.DefaultHeadlessDesktop;
import io.github.mzmine.gui.Desktop;
import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.batchmode.BatchQueue;
import io.github.mzmine.modules.impl.MZmineProcessingStepImpl;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportModule;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportParameters;
import io.github.mzmine.modules.io.import_spectral_library.SpectralLibraryImportParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.taskcontrol.TaskStatus;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentMatchers;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import testutils.MZmineTestUtil;

/**
 * Tests how the replayed MS data import of a project handles its spectral libraries, see
 * {@link RawDataFileOpenHandler_3_0#applySpectralLibraryImportOption(BatchQueue)}.
 */
class RawDataFileOpenHandlerLibraryImportTest {

  @TempDir
  File tempDir;

  private Desktop previousDesktop;
  private File existingLibrary;
  private File missingLibrary;
  private File msDataFile;

  @BeforeAll
  static void initMzmine() {
    MZmineTestUtil.startMzmineCore();
  }

  @BeforeEach
  void setUp() throws IOException {
    previousDesktop = DesktopService.getDesktop();
    existingLibrary = Files.createFile(tempDir.toPath().resolve("existing_library.json")).toFile();
    missingLibrary = new File(tempDir, "missing_library.json");
    msDataFile = new File(tempDir, "sample.mzML");
  }

  @AfterEach
  void restoreDesktop() {
    DesktopService.setDesktop(previousDesktop);
  }

  @Test
  void optionOffRemovesAllLibrariesAndKeepsMsData() {
    final BatchQueue queue = createImportQueue(existingLibrary, missingLibrary);
    final RawDataFileOpenHandler_3_0 handler = createHandler(false);

    Assertions.assertTrue(handler.applySpectralLibraryImportOption(queue));

    Assertions.assertArrayEquals(new File[0], getLibraries(queue));
    Assertions.assertArrayEquals(new File[]{msDataFile},
        getStepParameters(queue).getValue(AllSpectralDataImportParameters.fileNames));
    Assertions.assertNotEquals(TaskStatus.ERROR, handler.getStatus());
  }

  @Test
  void optionOnKeepsExistingLibraries() {
    DesktopService.setDesktop(new DefaultHeadlessDesktop());
    final BatchQueue queue = createImportQueue(existingLibrary);
    final RawDataFileOpenHandler_3_0 handler = createHandler(true);

    Assertions.assertTrue(handler.applySpectralLibraryImportOption(queue));

    Assertions.assertArrayEquals(new File[]{existingLibrary}, getLibraries(queue));
    Assertions.assertNotEquals(TaskStatus.ERROR, handler.getStatus());
  }

  @Test
  void optionOnInGuiDropsMissingLibrariesAndNotifies() {
    DesktopService.setDesktop(new DefaultHeadlessDesktop() {
      @Override
      public boolean isGUI() {
        return true;
      }
    });
    final BatchQueue queue = createImportQueue(existingLibrary, missingLibrary);
    final RawDataFileOpenHandler_3_0 handler = createHandler(true);

    try (final MockedStatic<DialogLoggerUtil> dialogs = Mockito.mockStatic(
        DialogLoggerUtil.class)) {
      Assertions.assertTrue(handler.applySpectralLibraryImportOption(queue));
      dialogs.verify(() -> DialogLoggerUtil.showWarningNotification(ArgumentMatchers.anyString(),
          ArgumentMatchers.contains(missingLibrary.getAbsolutePath())));
    }

    Assertions.assertArrayEquals(new File[]{existingLibrary}, getLibraries(queue));
    Assertions.assertArrayEquals(new File[]{msDataFile},
        getStepParameters(queue).getValue(AllSpectralDataImportParameters.fileNames));
    Assertions.assertNotEquals(TaskStatus.ERROR, handler.getStatus());
  }

  @Test
  void optionOnHeadlessFailsOnMissingLibraries() {
    DesktopService.setDesktop(new DefaultHeadlessDesktop());
    final BatchQueue queue = createImportQueue(existingLibrary, missingLibrary);
    final RawDataFileOpenHandler_3_0 handler = createHandler(true);

    try (final MockedStatic<DialogLoggerUtil> dialogs = Mockito.mockStatic(
        DialogLoggerUtil.class)) {
      Assertions.assertFalse(handler.applySpectralLibraryImportOption(queue));
      dialogs.verifyNoInteractions();
    }

    Assertions.assertEquals(TaskStatus.ERROR, handler.getStatus());
    Assertions.assertTrue(handler.getErrorMessage().contains(missingLibrary.getAbsolutePath()),
        handler.getErrorMessage());
    Assertions.assertFalse(handler.getErrorMessage().contains(existingLibrary.getAbsolutePath()),
        handler.getErrorMessage());
  }

  /**
   * @param importLibraries the option to import the libraries of the project
   * @return a handler with the option set
   */
  private static @NotNull RawDataFileOpenHandler_3_0 createHandler(final boolean importLibraries) {
    final RawDataFileOpenHandler_3_0 handler = new RawDataFileOpenHandler_3_0(Instant.now());
    handler.setImportSpectralLibraries(importLibraries);
    return handler;
  }

  /**
   * @param libraries the library files of the import step
   * @return a queue with one MS data import step, like the one replayed from a project
   */
  private @NotNull BatchQueue createImportQueue(@NotNull final File... libraries) {
    final ParameterSet parameters = new AllSpectralDataImportParameters().cloneParameterSet();
    parameters.setParameter(AllSpectralDataImportParameters.fileNames, new File[]{msDataFile});
    parameters.setParameter(SpectralLibraryImportParameters.dataBaseFiles, libraries);

    final BatchQueue queue = new BatchQueue();
    queue.add(new MZmineProcessingStepImpl<>(
        MZmineCore.getModuleInstance(AllSpectralDataImportModule.class), parameters));
    return queue;
  }

  /**
   * @param queue the queue with a single import step
   * @return the parameters of the import step
   */
  private static @NotNull ParameterSet getStepParameters(@NotNull final BatchQueue queue) {
    Assertions.assertEquals(1, queue.size());
    return queue.getFirst().getParameterSet();
  }

  /**
   * @param queue the queue with a single import step
   * @return the library files of the import step
   */
  private static File[] getLibraries(@NotNull final BatchQueue queue) {
    return getStepParameters(queue).getValue(SpectralLibraryImportParameters.dataBaseFiles);
  }
}
