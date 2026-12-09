package io.github.mzmine.modules.io.projectload;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.gui.DefaultHeadlessDesktop;
import io.github.mzmine.gui.Desktop;
import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.modules.io.projectsave.RawDataFileSaveHandler;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.taskcontrol.TaskStatus;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.Enumeration;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import testutils.MZmineTestUtil;

/**
 * Opens a copy of the dom_test project whose MS data import lists a spectral library that does not
 * exist.
 */
@DisabledOnOs(OS.MAC)
class ProjectLoadLibraryImportOptionTest {

  private static final String EMPTY_LIBRARY_PARAMETER = "<parameter name=\"Spectral library files\"/>";

  @TempDir
  File tempDir;

  private Desktop previousDesktop;
  private File missingLibrary;
  private File project;

  @BeforeAll
  static void initMzmine() {
    MZmineTestUtil.startMzmineCore();
  }

  @AfterAll
  static void tearDown() {
    MZmineTestUtil.clearProjectAndLibraries();
  }

  @BeforeEach
  void setUp() throws IOException, URISyntaxException {
    previousDesktop = DesktopService.getDesktop();
    DesktopService.setDesktop(new DefaultHeadlessDesktop());
    missingLibrary = new File(tempDir, "missing_library.json");
    project = createProjectWithLibrary(missingLibrary);
  }

  @AfterEach
  void restoreDesktop() {
    DesktopService.setDesktop(previousDesktop);
  }

  @Test
  void optionOffOpensProjectWithoutTheMissingLibrary() {
    final ProjectOpeningTask task = new ProjectOpeningTask(
        ProjectLoaderParameters.create(project, false, false, false), Instant.now());
    task.run();

    Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
    final MZmineProject loaded = ProjectService.getProject();
    Assertions.assertEquals(2, loaded.getDataFiles().length);
    Assertions.assertFalse(loaded.getCurrentFeatureLists().isEmpty());
    Assertions.assertTrue(loaded.getCurrentSpectralLibraries().isEmpty());
  }

  @Test
  void optionOnFailsInHeadlessModeAndNamesTheMissingLibrary() {
    final ProjectOpeningTask task = new ProjectOpeningTask(
        ProjectLoaderParameters.create(project, false, false, true), Instant.now());
    task.run();

    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertTrue(task.getErrorMessage().contains(missingLibrary.getAbsolutePath()),
        task.getErrorMessage());
    Assertions.assertEquals(0, ProjectService.getProject().getDataFiles().length);
  }

  /**
   * Copies dom_test.mzmine into the temp dir and lists the library in its MS data import.
   *
   * @param library the library file to list
   * @return the copied project
   */
  private @NotNull File createProjectWithLibrary(@NotNull final File library)
      throws IOException, URISyntaxException {
    final File source = new File(Objects.requireNonNull(
            ProjectLoadLibraryImportOptionTest.class.getClassLoader()
                .getResource("rawdatafiles/dom_test.mzmine"), "missing test project").toURI());
    final File target = new File(tempDir, "dom_test_with_library.mzmine");

    try (final ZipFile zip = new ZipFile(source);
        final OutputStream fileOut = Files.newOutputStream(target.toPath());
        final ZipOutputStream out = new ZipOutputStream(fileOut)) {
      final Enumeration<? extends ZipEntry> entries = zip.entries();
      while (entries.hasMoreElements()) {
        final ZipEntry entry = entries.nextElement();
        out.putNextEntry(new ZipEntry(entry.getName()));
        try (final InputStream in = zip.getInputStream(entry)) {
          if (entry.getName().equals(RawDataFileSaveHandler.RAW_DATA_IMPORT_BATCH_FILENAME)) {
            out.write(addLibrary(new String(in.readAllBytes(), StandardCharsets.UTF_8), library)
                .getBytes(StandardCharsets.UTF_8));
          } else {
            in.transferTo(out);
          }
        }
        out.closeEntry();
      }
    }
    return target;
  }

  /**
   * @param batchXml the MS data import batch of the project
   * @param library  the library file to list
   * @return the batch with the library listed in its single MS data import step
   */
  private static @NotNull String addLibrary(@NotNull final String batchXml,
      @NotNull final File library) {
    final int first = batchXml.indexOf(EMPTY_LIBRARY_PARAMETER);
    Assertions.assertTrue(first >= 0, "test project has no empty library parameter");
    Assertions.assertEquals(first, batchXml.lastIndexOf(EMPTY_LIBRARY_PARAMETER),
        "test project has more than one import step");
    return batchXml.replace(EMPTY_LIBRARY_PARAMETER,
        "<parameter name=\"Spectral library files\"><file>%s</file></parameter>".formatted(
            library.getAbsolutePath()));
  }
}
