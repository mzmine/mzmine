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

import io.github.mzmine.modules.tools.output_compare_csv.CheckResult;
import java.io.File;
import java.util.List;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.junit.jupiter.MockitoExtension;
import testutils.MZmineTestUtil;

@ExtendWith(MockitoExtension.class)
public class IntegrationTests {

  private static final Logger logger = Logger.getLogger(IntegrationTests.class.getName());

  private static final String WORKSHOP_DATA = "rawdatafiles/integration_tests/workshop_dataset/";
  private static final String WORKSHOP_BATCH_REFERENCE = WORKSHOP_DATA + "expected_results.csv";
  private static final String WORKSHOP_PROJECT_REFERENCE = WORKSHOP_DATA + "expected_results_project.csv";
  private static final String LOCAL_DATASET_ROOT = "D:\\OneDrive - mzio GmbH";

  /**
   * Tests must be run sequentially and mzmine core must be initialised.
   */
  @BeforeAll
  static void initMzmine() {
    MZmineTestUtil.startMzmineCore();
    MZmineTestUtil.clearProjectAndLibraries();
  }

  @AfterEach
  void clearProject() {
    MZmineTestUtil.clearProjectAndLibraries();
  }

  @Test
  void testSmallLcMsBatchRemove(@TempDir File tempDir) {
    testSmallLcMsBatch(tempDir, "workshop_dataset_integration_test.mzbatch");
  }

  @Test
  void testSmallLcMsBatchKeep(@TempDir File tempDir) {
    testSmallLcMsBatch(tempDir, "workshop_dataset_integration_test_keep.mzbatch");
  }

  @Test
  void testSmallLcMsBatchInPlace(@TempDir File tempDir) {
    // also check one directly, this method can trigger creation of the new results file
    Assertions.assertEquals(0,
        IntegrationTest.builder("rawdatafiles/integration_tests/workshop_dataset",
                "workshop_dataset_integration_test_process_in_place.mzbatch").tempDir(tempDir)
            .metadataFile("fake_metadata.csv")
            .rawFiles("171103_PMA_TK_QC_04-4to5min.mzML", "171103_PMA_TK_QC_05-4to5min.mzML")
            .specLibsFullPath("spectral_libraries/integration_tests/massbank_nist_for_tests.msp",
                "spectral_libraries/integration_tests/MoNA-export-LC-MS-MS_Spectra.json").build()
            .runBatchGetCheckResults(
                "rawdatafiles/integration_tests/workshop_dataset/expected_results.csv").size());
  }


  void testSmallLcMsBatch(File tempDir, String batchFile) {
    final File results = IntegrationTest.builder("rawdatafiles/integration_tests/workshop_dataset",
            batchFile).tempDir(tempDir).metadataFile("fake_metadata.csv")
        .rawFiles("171103_PMA_TK_QC_04-4to5min.mzML", "171103_PMA_TK_QC_05-4to5min.mzML")
        .specLibsFullPath("spectral_libraries/integration_tests/massbank_nist_for_tests.msp",
            "spectral_libraries/integration_tests/MoNA-export-LC-MS-MS_Spectra.json").build()
        .runBatchGetCsvFile();

    Assertions.assertTrue(IntegrationTestUtils.getCsvComparisonResults(
            "rawdatafiles/integration_tests/workshop_dataset/expected_results.csv", results, batchFile)
        .isEmpty());

    logger.info("Checking file with 80 known differences. Table below is expected:");
    Assertions.assertEquals(145, IntegrationTestUtils.getCsvComparisonResults(
        "rawdatafiles/integration_tests/workshop_dataset/expected_results_error.csv", results,
        batchFile).size());
  }

  @Test
  void testLcMsFullBatch(@TempDir File tempDir) {
    Assumptions.assumeTrue(new File(LOCAL_DATASET_ROOT).isDirectory(), "Requires local LC-MS data");
    Assertions.assertEquals(0, filterErrors(
        IntegrationTest.builder("rawdatafiles/integration_tests/workshop_dataset",
            "workshop_dataset_full.mzbatch").tempDir(tempDir).build().runBatchGetCheckResults(
            "rawdatafiles/integration_tests/workshop_dataset/expected_results_full.csv")).size());
  }

  @Test
  @DisabledOnOs({OS.LINUX, OS.MAC})
    // windows paths don't work on linux/mac
  void testProjectLoadLcms(@TempDir File tempDir) {
    final File csvExportFile = IntegrationTestUtils.loadProjectExportFeatureList(tempDir,
        WORKSHOP_DATA + "project.mzmine");

    assertHistoricalWorkshopDifferences(IntegrationTestUtils.getCsvComparisonResults(
        WORKSHOP_BATCH_REFERENCE, csvExportFile, "project_load_lcms"));

    final List<CheckResult> differences = IntegrationTestUtils.getCsvComparisonResults(
        WORKSHOP_PROJECT_REFERENCE, csvExportFile, "project_load_lcms");
    Assertions.assertTrue(differences.isEmpty(), differences::toString);
  }

  @Test
  void testHistoricalWorkshopReferenceDifferences() {
    final File projectReference = IntegrationTestUtils.urlToFile(
        IntegrationTests.class.getClassLoader().getResource(WORKSHOP_PROJECT_REFERENCE));
    assertHistoricalWorkshopDifferences(IntegrationTestUtils.getCsvComparisonResults(
        WORKSHOP_BATCH_REFERENCE, projectReference, "historical_workshop_reference"));
  }

  /**
   * The original project predates the library-name export and CSV database timestamps.
   *
   * @param differences differences from fresh processing, including column warnings
   */
  private static void assertHistoricalWorkshopDifferences(
      final @NotNull List<CheckResult> differences) {
    final List<String> expected = List.of(
        "WARN row types: num columns | unequal number of columns",
        "WARN skip row types columns | Downstream analysis will skip 1 columns: database_name",
        "ERROR preferred_annotation:database_name | Row 3 with ID 4: String value does not equal",
        "ERROR preferred_annotation:database_name | Row 4 with ID 5: String value does not equal",
        "ERROR preferred_annotation:database_name | Row 7 with ID 9: String value does not equal",
        "ERROR preferred_annotation:database_name | Row 19 with ID 22: String value does not equal",
        "ERROR preferred_annotation:database_name | Row 34 with ID 39: String value does not equal",
        "ERROR preferred_annotation:database_name | Row 57 with ID 65: String value does not equal",
        "ERROR preferred_annotation:database_name | Row 90 with ID 102: String value does not equal",
        "ERROR preferred_annotation:database_name | Row 113 with ID 140: String value does not equal",
        "ERROR compound_db_identity:database_name | Row 4 with ID 5: String value does not equal",
        "ERROR compound_db_identity:database_name | Row 34 with ID 39: String value does not equal",
        "ERROR compound_db_identity:database_name | Row 113 with ID 140: String value does not equal");
    final List<String> actual = differences.stream()
        .map(diff -> "%s %s | %s".formatted(diff.severity(), diff.identifier(), diff.message()))
        .sorted().toList();
    Assertions.assertEquals(expected.stream().sorted().toList(), actual);
  }

  @Test
  @DisabledOnOs({OS.LINUX, OS.MAC})
  void testDiTimsMs(@TempDir File tempDir) {
    Assertions.assertEquals(0,
        IntegrationTest.builder("rawdatafiles/integration_tests/timstof_ditimsms_pasef",
                "di_tims_ms.mzbatch") //
            .rawFilesFullPath("rawdatafiles/additional/lc-tims-ms-pasef-a.d").tempDir(tempDir)
            .build()//
            .runBatchGetCheckResults(
                "rawdatafiles/integration_tests/timstof_ditimsms_pasef/expected_results.csv")
            .size());
  }

  @Test
  void testGcTofMs(@TempDir File tempDir) {
    Assertions.assertEquals(0,
        IntegrationTest.builder("rawdatafiles/integration_tests/gc_tof_ms", "gc_tof.mzbatch")
            .rawFiles("019_KR8_20220715.mzML")
            .specLibsFullPath("spectral_libraries/integration_tests/GC_HRMS_Archeology.json")
            .tempDir(tempDir).build() //
            .runBatchGetCheckResults(
                "rawdatafiles/integration_tests/gc_tof_ms/expected_results.csv").size());
  }

  @Test
  void testMseMs(@TempDir File tempDir) {
    Assertions.assertEquals(0,
        IntegrationTest.builder("rawdatafiles/integration_tests/mse", "mse_batch.mzbatch")
            .tempDir(tempDir).rawFiles("mse_20180205_0125.mzML")
            .specLibsFullPath("spectral_libraries/integration_tests/massbank_eu_nist_for_mse.msp")
            .build()
            .runBatchGetCheckResults("rawdatafiles/integration_tests/mse/expected_results.csv")
            .size());
  }

  @Test
  @DisabledOnOs({OS.LINUX, OS.MAC})
  void testMseMsProject(@TempDir File tempDir) {
    final File exportedFlist = IntegrationTestUtils.loadProjectExportFeatureList(tempDir,
        "rawdatafiles/integration_tests/mse/mse_project.mzmine");

    Assertions.assertEquals(0, IntegrationTestUtils.getCsvComparisonResults(
        "rawdatafiles/integration_tests/mse/expected_results_project.csv", exportedFlist,
        "mse_project.mzmine").size());

    Assertions.assertEquals(2, IntegrationTestUtils.getCsvComparisonResults(
        "rawdatafiles/integration_tests/mse/expected_results.csv", exportedFlist,
        "mse_project.mzmine").size());
  }

  @Test
  void testLibToFlist(@TempDir File tempDir) {
    Assertions.assertEquals(0,
        IntegrationTest.builder("rawdatafiles/integration_tests/library_to_flist",
                "lib_batch.mzbatch").tempDir(tempDir)
            .specLibsFullPath("spectral_libraries/integration_tests/lib_to_flist.json").build()
            .runBatchGetCheckResults(
                "rawdatafiles/integration_tests/library_to_flist/expected_results.csv").size());
  }

  @Test
  @DisabledOnOs({OS.LINUX, OS.MAC})
  void timsFullBatch(@TempDir File tempDir) {
    // only run the test on local machines
    Assumptions.assumeTrue(new File(LOCAL_DATASET_ROOT).isDirectory(), "Requires local timsTOF data");
    Assertions.assertEquals(0, filterErrors(
        IntegrationTest.builder("rawdatafiles/integration_tests/lc_tims", "lc_tims_local.mzbatch")
            .specLibsFullPath("spectral_libraries/integration_tests/matches_for_tims-full.json")
            .tempDir(tempDir).build().runBatchGetCheckResults(
                "rawdatafiles/integration_tests/lc_tims/expected_results.csv")).size());

//    ConfigService.getPreferences().setParameter(MZminePreferences.numOfThreads, 4);
//    final File first = IntegrationTest.builder("rawdatafiles/integration_tests/lc_tims",
//        "lc_tims_local_ims.mzbatch").tempDir(tempDir).build().runBatchGetCsvFile();
//    ProjectService.getProject().removeFeatureLists(ProjectService.getProject()
//        .getCurrentFeatureLists());
//    ConfigService.getPreferences().setParameter(MZminePreferences.numOfThreads, 2);
//    final File second = IntegrationTest.builder("rawdatafiles/integration_tests/lc_tims",
//        "lc_tims_local_ims.mzbatch").tempDir(tempDir).build().runBatchGetCsvFile();
//    final List<@NotNull CheckResult> results = IntegrationTestUtils.getCsvComparisonResults(first,
//        second, "ims");
//    Assertions.assertEquals(0, results.size());
  }

  @Test
  void testDiaPasef(@TempDir File tempDir) {
    // only run the test on local machines
    Assumptions.assumeTrue(new File(LOCAL_DATASET_ROOT).isDirectory(), "Requires local timsTOF data");
    Assertions.assertEquals(0, filterErrors(
        IntegrationTest.builder("rawdatafiles/integration_tests/diaPASEF",
            "dia_pasef_local.mzbatch").tempDir(tempDir).build().runBatchGetCheckResults(
            "rawdatafiles/integration_tests/diaPASEF/expected_results.csv")).size());
  }

  @Test
  @Disabled("This test needs to be run from the $ProjectFileDir$ working directory to resolve to the correct path.")
  void testThermo(@TempDir File tempDir) {
    // only run the test on local machines
    if (!new File("D:\\OneDrive - mzio GmbH").exists()) {
      logger.info("Skipping thermo full batch integration test.");
      return;
    }
//    Assertions.assertEquals(0, IntegrationTest.builder("rawdatafiles/integration_tests/thermo_import",
//            "trp_batch.mzbatch").tempDir(tempDir).build()
//        .runBatchGetCheckResults("rawdatafiles/integration_tests/thermo_import/test_trp_old.csv")
//        .size());
    Assertions.assertEquals(0,
        IntegrationTest.builder("rawdatafiles/integration_tests/thermo_import", "trp_batch.mzbatch")
            .tempDir(tempDir).build().runBatchGetCheckResults(
                "rawdatafiles/integration_tests/thermo_import/test_msconvert.csv").size());
  }

  @Test
  void testProjectLoadInBatch(@TempDir File tempDir) {
    Assertions.assertEquals(0,
        IntegrationTest.builder("rawdatafiles/integration_tests/workshop_dataset",
                "workshop_dataset_integration_test_project_keep_processing.mzbatch").tempDir(tempDir)
            .rawFiles("171103_PMA_TK_QC_05-4to5min.mzML")
            .specLibsFullPath("spectral_libraries/integration_tests/massbank_nist_for_tests.msp")
            .checkImportedFilesAndLibraries(false).build().runBatchGetCheckResults(
                "rawdatafiles/integration_tests/workshop_dataset/expected_results_project_merging.csv")
            .size());
  }

  /**
   * Allows dropping of errors from integration tests. Smiles and inchi should be stable now. The
   * cache might still sometimes hit different harmonized structure for inchi but is less likely.
   */
  public List<CheckResult> filterErrors(List<CheckResult> checkResults) {
    return checkResults;
//    return checkResults.stream()
//        .filter(r -> !Objects.requireNonNullElse(r.type(), "").contains("smiles")).toList();
  }
}
