package import_data;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.gui.preferences.MassLynxImportOptions;
import io.github.mzmine.gui.preferences.VendorImportParameters;
import io.github.mzmine.gui.preferences.WatersLockmassParameters;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportModule;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportParameters;
import io.github.mzmine.modules.io.import_rawdata_masslynx.MassLynxImportTask;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.taskcontrol.TaskStatus;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import testutils.MZmineTestUtil;

/**
 * Optional native fixture check for Community. Set MZMINE_WATERS_PROFILE_RAW and
 * MZMINE_WATERS_PROFILE_REFERENCE on a licensed x86-64 Windows or Linux machine and run
 * {@code ./gradlew :mzmine-community:test --tests import_data.MassLynxReferenceImportTest}.
 *
 * Use independently reviewed measurements in the MassLynx wrapper's JSON format. Choose a
 * non-IMS profile fixture containing only ordinary MS functions so the wrapper's total scan
 * count equals the imported scan count. Exclude lock-mass, MRM, and other non-MS functions.
 * Choose a scan with strictly increasing native m/z values so the Community sort preserves the
 * reference point index. Use a nonzero retention time (minutes) and a distinctive paired m/z and
 * intensity. Store the peak values with full double precision. Keep fixture and reference local.
 */
class MassLynxReferenceImportTest {

  @TempDir
  Path tempDir;

  @Test
  void importsConfiguredProfileFixture() throws IOException {
    final String rawPath = System.getenv(MassLynxScanReference.RAW_PATH);
    final String referencePath = System.getenv(MassLynxScanReference.REFERENCE_PATH);
    Assumptions.assumeTrue(rawPath != null || referencePath != null,
        "No external MassLynx profile fixture configured");
    MassLynxScanReference.requireFixtureFiles(rawPath, referencePath);
    final String arch = System.getProperty("os.arch");
    final boolean x86_64 = "amd64".equals(arch) || "x86_64".equals(arch);
    Assertions.assertTrue(x86_64 && (OS.WINDOWS.isCurrentOs() || OS.LINUX.isCurrentOs()),
        "The configured MassLynx reference test requires x86-64 Windows or Linux");
    final MassLynxScanReference reference = MassLynxScanReference.read(Path.of(referencePath));

    MZmineTestUtil.startMzmineCore();
    final File raw = new File(rawPath);
    final VendorImportParameters vendor = VendorImportParameters.create(false,
        MassLynxImportOptions.NATIVE_WATERS_CENTROIDING, false,
        WatersLockmassParameters.createDefault(), true, VendorImportParameters.DEFAULT_AGILENT_OPTION,
        VendorImportParameters.DEFAULT_PRESSURE_COMPENSATION);
    final ParameterSet parameters = AllSpectralDataImportParameters.create(vendor,
        new File[]{raw}, null, null);
    final MassLynxImportTask task = new MassLynxImportTask(null, Instant.now(), raw,
        AllSpectralDataImportModule.class, parameters, new MZmineProjectImpl(),
        AllSpectralDataImportModule.createSpectralProcessors(null));
    task.run();

    Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus(), task::getErrorMessage);
    final RawDataFile imported = task.getImportedRawDataFiles().getFirst();
    try {
      reference.check(imported);
    } finally {
      imported.close();
    }
  }

  @Test
  void acceptsTheExactProfilePairFromTheSharedReference() throws IOException {
    final MassLynxScanReference reference = writeSyntheticReference();
    final RawDataFile imported = syntheticFile(1.25f, new double[]{11, 34, 88});
    reference.check(imported);
  }

  @Test
  void rejectsSecondsInPlaceOfMinutes() throws IOException {
    final MassLynxScanReference reference = writeSyntheticReference();
    final RawDataFile imported = syntheticFile(75f, new double[]{11, 34, 88});
    final AssertionError failure = Assertions.assertThrows(AssertionError.class,
        () -> reference.check(imported));
    Assertions.assertTrue(failure.getMessage().contains("retention time (minutes)"));
  }

  @Test
  void rejectsAnIntensityFromTheWrongPeak() throws IOException {
    final MassLynxScanReference reference = writeSyntheticReference();
    final RawDataFile imported = syntheticFile(1.25f, new double[]{11, 88, 34});
    final AssertionError failure = Assertions.assertThrows(AssertionError.class,
        () -> reference.check(imported));
    Assertions.assertTrue(failure.getMessage().contains("paired intensity at reference peak index"));
  }

  @Test
  void rejectsMissingConfiguredFixtureInputs() throws IOException {
    final Path raw = Files.createDirectory(tempDir.resolve("fixture.raw"));
    final Path reference = Files.createFile(tempDir.resolve("reference.json"));
    Assertions.assertDoesNotThrow(
        () -> MassLynxScanReference.requireFixtureFiles(raw.toString(), reference.toString()));
    Assertions.assertThrows(AssertionError.class, () -> MassLynxScanReference.requireFixtureFiles(
        tempDir.resolve("missing.raw").toString(), reference.toString()));
    Assertions.assertThrows(AssertionError.class, () -> MassLynxScanReference.requireFixtureFiles(
        raw.toString(), tempDir.resolve("missing.json").toString()));
    Assertions.assertThrows(AssertionError.class,
        () -> MassLynxScanReference.requireFixtureFiles(raw.toString(), null));
  }

  /**
   * @return the synthetic reference, using the same JSON fields as the native wrapper check
   * @throws IOException if the test reference cannot be written or read
   */
  private @NotNull MassLynxScanReference writeSyntheticReference() throws IOException {
    final Path path = Files.writeString(tempDir.resolve("reference.json"), """
        {
          "function": 0, "scan": 0, "total_scan_count": 1, "polarity": -1,
          "retention_time_minutes": 1.25, "point_count": 3, "peak_index": 1,
          "mz": 201.25, "intensity": 34.0
        }
        """);
    return MassLynxScanReference.read(path);
  }

  /**
   * @param retentionTime the synthetic profile scan's retention time
   * @param intensities the synthetic profile scan's intensities
   * @return a file with one in-memory Community scan and no native dependencies
   */
  private static @NotNull RawDataFile syntheticFile(final float retentionTime,
      final double @NotNull [] intensities) {
    final RawDataFileImpl file = new RawDataFileImpl("fixture.raw", null, null);
    final double[] mzs = {100, 201.25, 300};
    file.addScan(new SimpleScan(file, 1, 1, retentionTime, null, mzs, intensities,
        MassSpectrumType.PROFILE, PolarityType.NEGATIVE, "func=0, scan=0",
        Range.closed(100d, 300d)));
    return file;
  }
}
