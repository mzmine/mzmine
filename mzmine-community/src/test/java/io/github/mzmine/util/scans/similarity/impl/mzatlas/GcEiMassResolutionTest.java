package io.github.mzmine.util.scans.similarity.impl.mzatlas;

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.impl.SimpleDataPoint;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class GcEiMassResolutionTest {

  @Test
  void highResolutionIsDetectedFromThePooledPeaks() {
    final DataPoint[] unit = peaks(39.0, 51.0, 65.0, 91.0, 92.0);
    final DataPoint[] tenths = peaks(39.1, 50.9, 65.0, 91.1, 92.1);
    final DataPoint[] exact = peaks(39.0229, 51.0229, 65.0386, 91.0542, 92.0621);
    Assertions.assertFalse(GcEiMassResolution.looksHighResolution(List.<DataPoint[]>of(unit)));
    Assertions.assertFalse(GcEiMassResolution.looksHighResolution(List.<DataPoint[]>of(tenths)));
    Assertions.assertTrue(GcEiMassResolution.looksHighResolution(List.<DataPoint[]>of(exact)));
    Assertions.assertFalse(GcEiMassResolution.looksHighResolution(List.of()));
    Assertions.assertFalse(
        GcEiMassResolution.looksHighResolution(List.<DataPoint[]>of(new DataPoint[0])));

    // the peaks of all spectra are pooled: a sparse spectrum cannot flip the whole list
    final DataPoint[] sparseExact = peaks(91.0542);
    Assertions.assertFalse(
        GcEiMassResolution.looksHighResolution(List.of(unit, tenths, sparseExact)));
    Assertions.assertTrue(GcEiMassResolution.looksHighResolution(List.of(exact, exact, peaks(91.0))));
  }

  @Test
  void onlyDetectReadsTheSpectra() {
    final List<DataPoint[]> unit = List.<DataPoint[]>of(peaks(39.0, 51.0, 65.0));
    final List<DataPoint[]> exact = List.<DataPoint[]>of(peaks(39.0229, 51.0229, 65.0386));
    Assertions.assertTrue(GcEiMassResolution.AUTO.isHighResolution(exact));
    Assertions.assertFalse(GcEiMassResolution.AUTO.isHighResolution(unit));
    Assertions.assertFalse(GcEiMassResolution.NOMINAL.isHighResolution(exact));
    Assertions.assertTrue(GcEiMassResolution.HIGH_RESOLUTION.isHighResolution(unit));
  }

  private static DataPoint @NotNull [] peaks(final double... mzs) {
    return Arrays.stream(mzs).mapToObj(mz -> new SimpleDataPoint(mz, 100))
        .toArray(DataPoint[]::new);
  }
}
