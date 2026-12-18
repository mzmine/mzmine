/*
 * Copyright (c) 2004-2024 The MZmine Development Team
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

package import_data;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.Frame;
import io.github.mzmine.datamodel.ImagingScan;
import io.github.mzmine.datamodel.MassSpectrum;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.impl.SimpleDataPoint;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportParameters;
import io.github.mzmine.util.exceptions.MissingMassListException;
import io.github.mzmine.util.maths.Precision;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;

public record DataFileStats(String fileName, boolean advanced, int numScans, int numScansMs1,
                            int numScansMs2, int maxRawDataPoints, int maxCentroidDataPoints,
                            List<Integer> scanNumDataPoints, List<Double> scanTic,
                            List<String> scanType, List<Double> scanBasePeakMz,
                            List<Integer> scanNumber, List<String> scanMzRange,
                            List<Float> scanInjectTime, List<Integer> scanMsLevel,
                            List<String> scanPolarity, List<Double> scanPrecursorMz,
                            List<Integer> scanPrecursorCharge, List<Float> scanRetentionTime,
                            List<String> frameMobilityRange, List<Integer> imsMaxRawDataPoints,
                            List<Integer> imsMaxCentroidDataPoints,
                            List<Integer> imsScanNumMobScans, List<String> imageScanCoord,
                            List<List<Double>> firstCenterLastMz,
                            List<List<Double>> firstCenterLastIntensities) {

  public static final List<Integer> scanNumbers = List.of(0, 1, 5, 10, 20, 25, 50, 75, 100, 150,
      200, 300, 400, 600, 800, 1000, 1200, 1500);

  private static final Logger logger = Logger.getLogger(DataFileStats.class.getName());


  /**
   * Extract data for text
   */
  public static DataFileStats extract(RawDataFile raw) {
    var applied = raw.getAppliedMethods().get(0);
    boolean advanced = applied.getParameters()
        .getValue(AllSpectralDataImportParameters.advancedImport);

    int numScans = raw.getNumOfScans();
    int numScansMs1 = raw.getNumOfScans(1);
    int numScansMs2 = raw.getNumOfScans(2);
    int maxRawDataPoints = raw.getMaxRawDataPoints();
    int maxCentroidDataPoints = raw.getMaxCentroidDataPoints();
    var scanNumDataPoints = streamScans(raw).map(MassSpectrum::getNumberOfDataPoints).toList();
    var scanTic = streamScans(raw).map(MassSpectrum::getTIC).toList();
    var scanType = streamScans(raw).map(MassSpectrum::getSpectrumType).map(Objects::toString)
        .toList();
    var scanBasePeakMz = streamScans(raw).map(MassSpectrum::getBasePeakMz).toList();

    var scanNumber = streamScans(raw).map(Scan::getScanNumber).toList();
    var scanMzRange = streamScans(raw).map(Scan::getScanningMZRange).map(Range::toString).toList();
    var scanInjectTime = streamScans(raw).map(Scan::getInjectionTime).toList();
    var scanMsLevel = streamScans(raw).map(Scan::getMSLevel).toList();
    var scanPolarity = streamScans(raw).map(Scan::getPolarity).map(PolarityType::toString).toList();
    var scanPrecursorMz = streamScans(raw).map(Scan::getPrecursorMz).toList();
    var scanPrecursorCharge = streamScans(raw).map(Scan::getPrecursorCharge).toList();
    var scanRetentionTime = streamScans(raw).map(Scan::getRetentionTime).toList();

    // random data points check
    var dps = streamScans(raw).map(DataFileStats::extractSomeDataPoints).toList();
    var mzs = dps.stream().map(
        triple -> Arrays.stream(triple).map(dp -> dp.map(SimpleDataPoint::getMZ).orElse(null))
            .toList()).toList();
    var intensities = dps.stream().map(triple -> Arrays.stream(triple)
        .map(dp -> dp.map(SimpleDataPoint::getIntensity).orElse(null)).toList()).toList();

    // check ion mobility
    var frames = streamScans(raw).filter(scan -> scan instanceof Frame).map(scan -> (Frame) scan)
        .toList();

    var frameMobilityRange = frames.stream().map(Frame::getMobilityRange).map(Range::toString)
        .toList();
    var imsMaxRawDataPoints = frames.stream().map(Frame::getMaxMobilityScanRawDataPoints).toList();
    var imsMaxCentroidDataPoints = omitWhollyAbsentSamples(frames.stream().map(frame -> {
      try {
        return frame.getMaxMobilityScanMassListDataPoints();
      } catch (MissingMassListException ex) {
        return null;
      }
    }).toList());
    var imsScanNumMobScans = frames.stream().map(Frame::getMobilityScans).map(List::size).toList();

    // imaging
    var imagingScan = streamScans(raw).filter(scan -> scan instanceof ImagingScan)
        .map(scan -> (ImagingScan) scan).toList();
    var imageScanCoord = omitWhollyAbsentSamples(
        imagingScan.stream().map(ImagingScan::getCoordinates)
            .map(c -> c == null ? null : c.getX() + "," + c.getY()).toList());

    return new DataFileStats(raw.getFileName(), advanced, numScans, numScansMs1, numScansMs2,
        maxRawDataPoints, maxCentroidDataPoints, scanNumDataPoints, scanTic, scanType,
        scanBasePeakMz, scanNumber, scanMzRange, scanInjectTime, scanMsLevel, scanPolarity,
        scanPrecursorMz, scanPrecursorCharge, scanRetentionTime,
        // IMS
        frameMobilityRange, imsMaxRawDataPoints, imsMaxCentroidDataPoints, imsScanNumMobScans,
        // images
        imageScanCoord,
        // data
        mzs, intensities);
  }

  /**
   * Preserves null positions in populated samples and the legacy empty list for absent results.
   *
   * @param samples optional values, in sample order
   * @param <T> the type of the sampled value
   * @return the ordered samples, or an empty list when all samples are absent
   */
  private static <T> @NotNull List<T> omitWhollyAbsentSamples(final @NotNull List<T> samples) {
    return samples.stream().allMatch(Objects::isNull) ? List.of() : samples;
  }

  private static Optional<SimpleDataPoint>[] extractSomeDataPoints(Scan scan) {
    var size = scan.getNumberOfDataPoints();
    return new Optional[]{getDataPoint(scan, 0), getDataPoint(scan, size / 2),
        getDataPoint(scan, size - 1)};
  }

  private static Optional<SimpleDataPoint> getDataPoint(final Scan scan, int index) {
    if (index < 0 || index >= scan.getNumberOfDataPoints()) {
      return Optional.empty();
    }
    return Optional.of(new SimpleDataPoint(scan.getMzValue(index), scan.getIntensityValue(index)));
  }

  @NotNull
  private static Stream<Scan> streamScans(final RawDataFile raw) {
    return scanNumbers.stream().filter(i -> i < raw.getNumOfScans()).map(raw::getScan);
  }

  private static String convertToString(Object o) {
    return switch (o) {
      case null -> "null";
      case Float f -> f + "f"; // otherwise its double
      case Number n -> n.toString();
      case List<?> list -> (list.stream().anyMatch(Objects::isNull) ? "java.util.Arrays.asList(" : "List.of(")
          + list.stream().map(DataFileStats::convertToString).collect(Collectors.joining(", ")) + ")";
      default -> "\"" + o + "\"";
    };
  }

  /**
   * Compares a raw file with this reference, applying the defined tolerances to numeric fields.
   *
   * @param actualRaw the imported raw data file
   */
  public void test(final @NotNull RawDataFile actualRaw) {
    test(extract(actualRaw));
  }

  /**
   * Compares a sampled import with this reference.
   *
   * @param actual the observed import statistics
   */
  void test(final @NotNull DataFileStats actual) {
    for (final RecordComponent field : getClass().getRecordComponents()) {
      final String context = "%s in %s (advanced import: %s)"
          .formatted(field.getName(), fileName, advanced);
      switch (field.getName()) {
        // TIC may differ when files were converted with different settings.
        case "scanTic" -> checkWithPrecision(field.getName(), context, scanTic, actual.scanTic, 50);
        case "scanRetentionTime" -> checkWithPrecision(field.getName(), context, scanRetentionTime,
            actual.scanRetentionTime, 0.0001);
        case "scanBasePeakMz" -> checkWithPrecision(field.getName(), context, scanBasePeakMz,
            actual.scanBasePeakMz, 0.0001);
        case "firstCenterLastMz" -> checkSamplesWithPrecision(field.getName(), context,
            firstCenterLastMz, actual.firstCenterLastMz, 0.0001);
        case "firstCenterLastIntensities" -> checkSamplesWithPrecision(field.getName(), context,
            firstCenterLastIntensities, actual.firstCenterLastIntensities, 1);
        default -> Assertions.assertEquals(getValue(field), actual.getValue(field), context);
      }
    }
  }

  private static void checkSamplesWithPrecision(final @NotNull String field,
      final @NotNull String context, final @NotNull List<List<Double>> expected,
      final @NotNull List<List<Double>> actual, final double maxDiff) {
    Assertions.assertEquals(expected.size(), actual.size(), "Number of scans for " + context);
    for (int scan = 0; scan < expected.size(); scan++) {
      checkWithPrecision("%s[%d]".formatted(field, scan), context, expected.get(scan),
          actual.get(scan), maxDiff);
    }
  }

  private static void checkWithPrecision(final @NotNull String field, final @NotNull String context,
      final @NotNull List<? extends Number> expected, final @NotNull List<? extends Number> actual,
      final double maxDiff) {
    Assertions.assertEquals(expected.size(), actual.size(), "Number of values for " + context);
    for (int i = 0; i < expected.size(); i++) {
      final Number expectedValue = expected.get(i);
      final Number actualValue = actual.get(i);
      if (Objects.equals(expectedValue, actualValue)) {
        continue;
      }
      final int index = i;
      Assertions.assertTrue(expectedValue != null && actualValue != null
              && Precision.equals(expectedValue.doubleValue(), actualValue.doubleValue(), maxDiff),
          () -> "%s[%d] (%s) expected %s but was %s (absolute tolerance %s)"
              .formatted(field, index, context, expectedValue, actualValue, maxDiff));
    }
  }

  public String printInstance() {
    String arguments = Arrays.stream(getClass().getRecordComponents()).map(this::getValue)
        .map(DataFileStats::convertToString).collect(Collectors.joining(", "));

    String s = "new import_data.DataFileStats(" + arguments + ")";
    return s;
  }

  private @Nullable Object getValue(final @NotNull RecordComponent field) {
    try {
      return field.getAccessor().invoke(this);
    } catch (IllegalAccessException | InvocationTargetException e) {
      throw new RuntimeException(e);
    }
  }
}
