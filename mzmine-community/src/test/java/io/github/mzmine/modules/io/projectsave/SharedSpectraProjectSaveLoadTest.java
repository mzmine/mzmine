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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import integrationtest.IntegrationTest;
import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.modules.io.projectload.ProjectLoaderParameters;
import io.github.mzmine.modules.io.projectload.ProjectOpeningTask;
import io.github.mzmine.modules.io.projectload.version_3_0.CONST;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.spectraldb.entry.DBEntryField;
import io.github.mzmine.util.spectraldb.entry.SpectralDBAnnotation;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import testutils.MZmineTestUtil;

/**
 * Opens a project saved before spectra were shared, saves it with shared spectra and opens it
 * again. All library matches need to survive the round trip.
 */
@TestInstance(Lifecycle.PER_CLASS)
@DisabledOnOs(OS.MAC)
class SharedSpectraProjectSaveLoadTest {

  @TempDir
  Path tempDir;

  @BeforeAll
  void init() {
    MZmineTestUtil.startMzmineCore();
  }

  @AfterAll
  void tearDown() {
    MZmineTestUtil.clearProjectAndLibraries();
    MZmineTestUtil.cleanProject();
  }

  @Test
  void libraryMatchesSurviveResaveWithSharedSpectra() throws IOException {
    final File oldProject = new File(SharedSpectraProjectSaveLoadTest.class.getClassLoader()
        .getResource("rawdatafiles/dom_test.mzmine").getFile());
    openProject(oldProject);
    final List<String> before = describeLibraryMatches(ProjectService.getProject());
    assertFalse(before.isEmpty(), "test project needs library matches");

    final File newProject = tempDir.resolve("shared_spectra.mzmine").toFile();
    saveProject(newProject);
    try (ZipFile zip = new ZipFile(newProject)) {
      assertNotNull(zip.getEntry(SharedSpectraSaver.FILE_NAME), "shared spectra file is missing");
    }

    MZmineTestUtil.clearProjectAndLibraries();
    openProject(newProject);
    final List<String> after = describeLibraryMatches(ProjectService.getProject());

    assertEquals(before, after);
  }

  /**
   * Fresh processing results share pseudo spectra between the fragment scans of the rows and all
   * library matches of a row, so they are written once and are single instances again after load.
   */
  @Test
  void freshMseResultsWriteSharedSpectraOnce() throws IOException {
    IntegrationTest.builder("rawdatafiles/integration_tests/mse", "mse_batch.mzbatch")
        .tempDir(tempDir.toFile()).rawFiles("mse_20180205_0125.mzML")
        .specLibsFullPath("spectral_libraries/integration_tests/massbank_eu_nist_for_mse.msp")
        .build().runBatchGetCsvFile();
    final List<String> matchesBefore = describeLibraryMatches(ProjectService.getProject());
    final List<String> fragmentScansBefore = describeFragmentScans(ProjectService.getProject());
    final List<String> queryInstancesBefore = describeQueryInstances(ProjectService.getProject());
    assertFalse(matchesBefore.isEmpty(), "batch needs library matches");

    final File project = tempDir.resolve("mse_shared_spectra.mzmine").toFile();
    saveProject(project);

    // every pseudo spectrum and library entry is written once, but referenced more often
    int spectra = 0;
    int references = 0;
    try (ZipFile zip = new ZipFile(project)) {
      final ZipEntry shared = zip.getEntry(SharedSpectraSaver.FILE_NAME);
      assertNotNull(shared, "shared spectra file is missing");
      spectra = countMatches(zip, shared, "<" + CONST.XML_SHARED_SPECTRUM_ELEMENT + " ");
      for (ZipEntry entry : Collections.list(zip.entries())) {
        if (entry.getName().endsWith(FeatureListSaveTask.DATA_FILE_SUFFIX)) {
          references += countMatches(zip, entry, CONST.XML_SHARED_SPECTRUM_REF_ATTR + "=");
        }
      }
    }
    assertTrue(spectra > 0);
    assertTrue(references > spectra, "%d references to %d spectra".formatted(references, spectra));

    MZmineTestUtil.clearProjectAndLibraries();
    openProject(project);

    assertEquals(matchesBefore, describeLibraryMatches(ProjectService.getProject()));
    assertEquals(fragmentScansBefore, describeFragmentScans(ProjectService.getProject()));
    // matches that shared a query spectrum instance before saving share it again
    assertEquals(queryInstancesBefore, describeQueryInstances(ProjectService.getProject()));
  }

  /**
   * Number of matches and distinct query spectrum instances per row with library matches.
   */
  private static List<String> describeQueryInstances(MZmineProject project) {
    final List<String> lines = new ArrayList<>();
    final List<FeatureList> flists = project.getCurrentFeatureLists().stream()
        .sorted(Comparator.comparing(FeatureList::getName)).toList();
    for (FeatureList flist : flists) {
      for (FeatureListRow row : flist.getRows()) {
        final List<SpectralDBAnnotation> matches = row.getSpectralLibraryMatches();
        if (matches.isEmpty()) {
          continue;
        }
        final Set<Scan> queries = Collections.newSetFromMap(new IdentityHashMap<>());
        matches.stream().map(SpectralDBAnnotation::getQueryScan).filter(Objects::nonNull)
            .forEach(queries::add);
        lines.add("%s | row %d | %d matches | %d query instances".formatted(flist.getName(),
            row.getID(), matches.size(), queries.size()));
      }
    }
    return lines;
  }

  private static int countMatches(ZipFile zip, ZipEntry entry, String text) throws IOException {
    try (InputStream is = zip.getInputStream(entry)) {
      final String content = new String(is.readAllBytes(), StandardCharsets.UTF_8);
      int count = 0;
      for (int i = content.indexOf(text); i >= 0; i = content.indexOf(text, i + text.length())) {
        count++;
      }
      return count;
    }
  }

  private static List<String> describeFragmentScans(MZmineProject project) {
    final List<String> lines = new ArrayList<>();
    final List<FeatureList> flists = project.getCurrentFeatureLists().stream()
        .sorted(Comparator.comparing(FeatureList::getName)).toList();
    for (FeatureList flist : flists) {
      for (FeatureListRow row : flist.getRows()) {
        for (Scan scan : row.getAllFragmentScans()) {
          lines.add("%s | row %d | %s | rt %.4f | signals %d | tic %.4f".formatted(flist.getName(),
              row.getID(), scan.getClass().getSimpleName(), scan.getRetentionTime(),
              scan.getNumberOfDataPoints(), scan.getTIC()));
        }
      }
    }
    return lines;
  }

  private static void openProject(File file) {
    final ParameterSet param = new ProjectLoaderParameters().cloneParameterSet();
    param.setParameter(ProjectLoaderParameters.projectFile, file);
    final ProjectOpeningTask task = new ProjectOpeningTask(param, Instant.now());
    task.run();
    assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
  }

  private static void saveProject(File file) {
    final ParameterSet param = new ProjectSaveAsParameters().cloneParameterSet();
    param.setParameter(ProjectSaveAsParameters.projectFile, file);
    param.setParameter(ProjectSaveAsParameters.option, ProjectSaveOption.STANDALONE);
    final ProjectSavingTask task = new ProjectSavingTask(ProjectService.getProject(), param,
        Instant.now());
    task.run();
    assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
  }

  /**
   * One line per library match with its feature list, row, entry and query spectrum.
   */
  private static List<String> describeLibraryMatches(MZmineProject project) {
    final List<String> lines = new ArrayList<>();
    final List<FeatureList> flists = project.getCurrentFeatureLists().stream()
        .sorted(Comparator.comparing(FeatureList::getName)).toList();
    for (FeatureList flist : flists) {
      for (FeatureListRow row : flist.getRows()) {
        for (SpectralDBAnnotation match : row.getSpectralLibraryMatches()) {
          lines.add("%s | row %d | %s | %s | score %.6f | entry signals %d | query %s".formatted(
              flist.getName(), row.getID(), match.getCompoundName(),
              match.getEntry().getOrElse(DBEntryField.ENTRY_ID, ""),
              match.getSimilarity().getScore(), match.getEntry().getNumberOfDataPoints(),
              match.getQueryScan() == null ? "none"
                  : match.getQueryScan().getClass().getSimpleName() + " "
                      + match.getQueryScan().getNumberOfDataPoints()));
        }
      }
    }
    return lines;
  }
}
