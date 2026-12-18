package import_data;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import io.github.mzmine.datamodel.IMSRawDataFile;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;

/**
 * Expected values for one unprocessed profile scan, using the MassLynx wrapper's reference schema.
 */
record MassLynxScanReference(int function, int scan, int totalScanCount, int polarity,
                             double retentionTimeMinutes, int pointCount, int peakIndex, double mz,
                             double intensity) {

  static final String RAW_PATH = "MZMINE_WATERS_PROFILE_RAW";
  static final String REFERENCE_PATH = "MZMINE_WATERS_PROFILE_REFERENCE";

  /**
   * Checks that both inputs are available before invoking a native reader.
   *
   * @param raw path to the configured Waters raw directory
   * @param reference path to the independent JSON reference
   */
  static void requireFixtureFiles(final @Nullable String raw, final @Nullable String reference) {
    Assertions.assertTrue(raw != null && !raw.isBlank() && reference != null && !reference.isBlank(),
        "Configure both " + RAW_PATH + " and " + REFERENCE_PATH);
    final Path rawPath = Path.of(raw);
    Assertions.assertTrue(Files.isDirectory(rawPath) && rawPath.getFileName() != null
        && rawPath.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".raw"),
        RAW_PATH + " must point to an existing .raw directory");
    Assertions.assertTrue(Files.isRegularFile(Path.of(reference)), REFERENCE_PATH
        + " must point to an existing reference JSON file");
  }

  /**
   * Reads a shared wrapper reference, requiring each of its measurement fields.
   *
   * @param reference the local JSON file
   * @return the expected scan measurements
   * @throws IOException if the file or a required field cannot be read
   */
  static @NotNull MassLynxScanReference read(final @NotNull Path reference) throws IOException {
    return new ObjectMapper()
        .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
        .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
        .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
        .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
        .readValue(reference.toFile(), MassLynxScanReference.class);
  }

  /**
   * Validates the imported profile file and the exact pair at the selected point index.
   *
   * @param imported the file produced by the Community import task
   */
  void check(final @NotNull RawDataFile imported) {
    Assertions.assertFalse(imported instanceof IMSRawDataFile, "Expected a non-IMS fixture");
    Assertions.assertTrue(function >= 0 && scan >= 0, "Function and scan indexes are zero-based");
    Assertions.assertTrue(totalScanCount > 0, "Reference scan count must be positive");
    Assertions.assertTrue(polarity == 1 || polarity == -1, "Reference polarity must be 1 or -1");
    Assertions.assertTrue(Double.isFinite(retentionTimeMinutes) && retentionTimeMinutes > 0,
        "Reference retention time must be finite and positive, in minutes");
    Assertions.assertTrue(pointCount > 0 && peakIndex >= 0 && peakIndex < pointCount,
        "Reference peak index must be within its profile scan");
    Assertions.assertTrue(Double.isFinite(mz) && mz > 0 && Double.isFinite(intensity)
        && intensity > 0, "Reference m/z and intensity must be finite and positive");

    Assertions.assertEquals(totalScanCount, imported.getNumOfScans(), "imported scan count");
    // The import sorts and renumbers scans. The definition retains the original native indexes.
    final String definition = "func=%d, scan=%d".formatted(function, scan);
    final List<Scan> matches = imported.getScans().stream()
        .filter(candidate -> definition.equals(candidate.getScanDefinition())).toList();
    Assertions.assertEquals(1, matches.size(), "imported scan " + definition);
    final Scan actual = matches.getFirst();

    Assertions.assertEquals(MassSpectrumType.PROFILE, actual.getSpectrumType(), "spectrum type");
    Assertions.assertEquals(polarity == 1 ? PolarityType.POSITIVE : PolarityType.NEGATIVE,
        actual.getPolarity(), "polarity");
    Assertions.assertEquals(retentionTimeMinutes, actual.getRetentionTime(),
        1e-6 * Math.max(1, retentionTimeMinutes), "retention time (minutes)");
    Assertions.assertEquals(pointCount, actual.getNumberOfDataPoints(), "profile point count");
    Assertions.assertEquals(mz, actual.getMzValue(peakIndex), "m/z at reference peak index");
    Assertions.assertEquals(intensity, actual.getIntensityValue(peakIndex),
        "paired intensity at reference peak index");
  }
}
