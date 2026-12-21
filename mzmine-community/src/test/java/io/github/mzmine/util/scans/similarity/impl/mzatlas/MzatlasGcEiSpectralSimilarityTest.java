package io.github.mzmine.util.scans.similarity.impl.mzatlas;

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.impl.SimpleDataPoint;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.util.scans.similarity.SpectralSimilarity;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class MzatlasGcEiSpectralSimilarityTest {

  private static @NotNull List<String> signals(final DataPoint @NotNull [] dps) {
    return Arrays.stream(dps).map(dp -> dp.getMZ() + "@" + dp.getIntensity()).sorted().toList();
  }

  private static @NotNull List<String> pairs(final DataPoint @NotNull [] @NotNull [] aligned) {
    final String[] pairs = new String[aligned[0].length];
    for (int i = 0; i < pairs.length; i++) {
      pairs[i] =
          aligned[0][i].getMZ() + "-" + aligned[1][i].getMZ() + "@" + aligned[1][i].getIntensity();
    }
    return Arrays.stream(pairs).sorted().toList();
  }

  @Test
  void nominalKeepsOriginalQuerySignalsAndSharesLibrarySignal() {
    final var function = new MzatlasGcEiSpectralSimilarity(GcEiMassResolution.NOMINAL, 0d, false);
    // 57.0704 and 57.034 are summed into 57; 30.2 has no library signal
    final DataPoint[] query = {new SimpleDataPoint(57.0704, 6000),
        new SimpleDataPoint(57.034, 3000), new SimpleDataPoint(43.0184, 1500),
        new SimpleDataPoint(71.0861, 4600), new SimpleDataPoint(30.2, 100)};
    final DataPoint[] library = {new SimpleDataPoint(43, 1000), new SimpleDataPoint(57, 5000),
        new SimpleDataPoint(71, 3000)};

    final SpectralSimilarity similarity = function.getSimilarity(new MZTolerance(0.4, 0), 3,
        library, query);

    Assertions.assertNotNull(similarity);
    Assertions.assertEquals(3, similarity.getOverlap());
    Assertions.assertEquals(signals(query), signals(similarity.getQuery()));
    Assertions.assertEquals(signals(library), signals(similarity.getLibrary()));
    Assertions.assertEquals(
        List.of("43.0-43.0184@1500.0", "57.0-57.034@3000.0", "57.0-57.0704@6000.0",
            "71.0-71.0861@4600.0"), pairs(similarity.getAlignedDataPoints()));
  }

  @Test
  void highResolutionKeepsExactIntensities() {
    final var function = new MzatlasGcEiSpectralSimilarity(GcEiMassResolution.HIGH_RESOLUTION, 0d,
        false);
    // intensities that a float cannot hold exactly; query out of m/z order
    final DataPoint[] query = {new SimpleDataPoint(71.0861, 4600.123456789),
        new SimpleDataPoint(43.0184, 1500.987654321), new SimpleDataPoint(57.0704, 6000.111111111)};
    final DataPoint[] library = {new SimpleDataPoint(43.0185, 1000.333333333),
        new SimpleDataPoint(57.0703, 5000.777777777), new SimpleDataPoint(71.0862, 3000.5)};

    final SpectralSimilarity similarity = function.getSimilarity(new MZTolerance(0.001, 0), 3,
        library, query);

    Assertions.assertNotNull(similarity);
    Assertions.assertEquals(signals(query), signals(similarity.getQuery()));
    Assertions.assertEquals(signals(library), signals(similarity.getLibrary()));
    Assertions.assertEquals(signals(query), signals(similarity.getAlignedDataPoints()[1]));
    Assertions.assertEquals(signals(library), signals(similarity.getAlignedDataPoints()[0]));
  }
}
