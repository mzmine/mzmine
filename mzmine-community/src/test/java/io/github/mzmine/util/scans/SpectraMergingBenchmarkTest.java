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

package io.github.mzmine.util.scans;

import io.github.mzmine.datamodel.MassSpectrum;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.impl.masslist.SimpleMassList;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.util.scans.SpectraMerging.IntensityMergingType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import testutils.MZmineTestUtil;
import testutils.TaskResult;

/**
 * Compares the speed of the legacy guava based
 * {@link SpectraMerging#calculatedMergedMzsAndIntensitiesLegacy} and the range map based
 * {@link SpectraMerging#calculatedMergedMzsAndIntensities} by merging increasing numbers of
 * consecutive MS1 scans.
 * <p>
 * gradlew :mzmine-community:benchmark --tests
 * "io.github.mzmine.util.scans.SpectraMergingBenchmarkTest"
 */
@Tag("benchmark")
@TestInstance(Lifecycle.PER_CLASS)
@Disabled
class SpectraMergingBenchmarkTest {

  private static final Logger logger = Logger.getLogger(
      SpectraMergingBenchmarkTest.class.getName());

  private static final List<String> FILES = List.of("rawdatafiles/DOM_a.mzML",
      "rawdatafiles/DOM_b.mzXML");
  private static final int[] NUM_SCANS = {2, 5, 10, 25, 50, 100, Integer.MAX_VALUE};
  private static final MZTolerance TOLERANCE = SpectraMerging.defaultMs1MergeTol;

  private static final int WARMUP_RUNS = 3;
  private static final int MIN_RUNS = 3;
  private static final int MAX_RUNS = 20;
  private static final long MAX_NANOS_PER_CASE = 2_000_000_000L;

  /**
   * @return the sorted run times in nanoseconds
   */
  @NotNull
  private static long[] measure(@NotNull final Runnable merge) {
    for (int i = 0; i < WARMUP_RUNS; i++) {
      merge.run();
    }
    final long[] nanos = new long[MAX_RUNS];
    long total = 0;
    int runs = 0;
    while (runs < MAX_RUNS && (runs < MIN_RUNS || total < MAX_NANOS_PER_CASE)) {
      final long start = System.nanoTime();
      merge.run();
      nanos[runs] = System.nanoTime() - start;
      total += nanos[runs];
      runs++;
    }
    final long[] result = Arrays.copyOf(nanos, runs);
    Arrays.sort(result);
    return result;
  }

  private static double median(@NotNull final long[] sorted) {
    final int mid = sorted.length / 2;
    return sorted.length % 2 == 1 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2d;
  }

  private static double toMs(final double nanos) {
    return nanos / 1_000_000d;
  }

  @BeforeAll
  void importFiles() throws InterruptedException {
    MZmineTestUtil.startMzmineCore();
    MZmineTestUtil.cleanProject();
    final TaskResult result = MZmineTestUtil.importFiles(FILES, 360);
    Assertions.assertInstanceOf(TaskResult.FINISHED.class, result, result.description());
  }

  @SuppressWarnings("deprecation")
  @Test
  void benchmarkMerging() {
    final RawDataFile[] files = ProjectService.getProject().getDataFiles();
    Arrays.sort(files, Comparator.comparing(RawDataFile::getName));
    Assertions.assertEquals(FILES.size(), files.length);

    final List<String> rows = new ArrayList<>();
    rows.add(
        "%-14s %6s %9s %8s | %12s %12s | %12s %12s %8s".formatted("file", "scans", "dps", "signals",
            "legacy med", "legacy min", "map med", "map min", "speedup"));

    for (final RawDataFile file : files) {
      final List<Scan> ms1Scans = file.getScanNumbers(1);
      for (final int requestedScans : NUM_SCANS) {
        final List<Scan> scans = ms1Scans.subList(0, Math.min(requestedScans, ms1Scans.size()));
        final int numDataPoints = scans.stream().mapToInt(Scan::getNumberOfDataPoints).sum();

        final double[][] legacy = SpectraMerging.calculatedMergedMzsAndIntensitiesLegacy(scans,
            TOLERANCE, IntensityMergingType.SUMMED, SpectraMerging.DEFAULT_CENTER_FUNCTION, null,
            null, null);
        final double[][] rangeMap = SpectraMerging.calculatedMergedMzsAndIntensities(scans,
            TOLERANCE, IntensityMergingType.SUMMED, SpectraMerging.DEFAULT_CENTER_FUNCTION, null,
            null, null);
        final String caseName = file.getName() + " " + scans.size() + " scans";
        Assertions.assertArrayEquals(legacy[0], rangeMap[0], caseName + " range map m/z");
        Assertions.assertArrayEquals(legacy[1], rangeMap[1], caseName + " range map intensity");

        final long[] legacyNanos = measure(
            () -> SpectraMerging.calculatedMergedMzsAndIntensitiesLegacy(scans, TOLERANCE,
                IntensityMergingType.SUMMED, SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null,
                null));
        final long[] rangeMapNanos = measure(
            () -> SpectraMerging.calculatedMergedMzsAndIntensities(scans, TOLERANCE,
                IntensityMergingType.SUMMED, SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null,
                null));

        final double legacyMedian = median(legacyNanos);
        final double rangeMapMedian = median(rangeMapNanos);
        rows.add(
            "%-14s %6d %9d %8d | %12.3f %12.3f | %12.3f %12.3f %7.1fx".formatted(file.getName(),
                scans.size(), numDataPoints, legacy[0].length, toMs(legacyMedian),
                toMs(legacyNanos[0]), toMs(rangeMapMedian), toMs(rangeMapNanos[0]),
                legacyMedian / rangeMapMedian));

        if (scans.size() == ms1Scans.size()) {
          break;
        }
      }
    }

    logger.info(
        "SpectraMerging benchmark, times in ms, tolerance " + TOLERANCE + "\n" + String.join("\n",
            rows));
  }

  /**
   * Compares the general merger with {@link SpectraMerging#calculatedMergedMzsAndIntensities},
   * which uses {@link SortedSpectraMerger} for few spectra, for every intensity merging type. The
   * result hash allows comparing the merged spectra between branches.
   */
  @Test
  void benchmarkFastPathByIntensityType() {
    final RawDataFile[] files = ProjectService.getProject().getDataFiles();
    Arrays.sort(files, Comparator.comparing(RawDataFile::getName));

    final List<String> rows = new ArrayList<>();
    rows.add("%-14s %-8s %6s %8s | %12s %12s %8s | %16s".formatted("file", "type", "scans",
        "signals", "general med", "public med", "speedup", "result hash"));

    for (final RawDataFile file : files) {
      final List<Scan> ms1Scans = file.getScanNumbers(1);
      for (final IntensityMergingType type : IntensityMergingType.values()) {
        for (final int requestedScans : new int[]{2, 3, 5, SortedSpectraMerger.MAX_SPECTRA}) {
          final List<Scan> scans = ms1Scans.subList(0, Math.min(requestedScans, ms1Scans.size()));
          final double[][] general = SpectraMerging.calculatedMergedMzsAndIntensitiesGeneral(scans,
              TOLERANCE, type, SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null, null);
          final double[][] merged = SpectraMerging.calculatedMergedMzsAndIntensities(scans,
              TOLERANCE, type, SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null, null);
          final String caseName = file.getName() + " " + type + " " + scans.size() + " scans";
          for (int i = 0; i < general.length; i++) {
            Assertions.assertArrayEquals(rawBits(general[i]), rawBits(merged[i]), caseName);
          }

          final long[] generalNanos = measure(
              () -> SpectraMerging.calculatedMergedMzsAndIntensitiesGeneral(scans, TOLERANCE, type,
                  SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null, null));
          final long[] mergedNanos = measure(
              () -> SpectraMerging.calculatedMergedMzsAndIntensities(scans, TOLERANCE, type,
                  SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null, null));
          final double generalMedian = median(generalNanos);
          final double mergedMedian = median(mergedNanos);
          final int hash = 31 * Arrays.hashCode(rawBits(merged[0])) + Arrays.hashCode(
              rawBits(merged[1]));
          rows.add("%-14s %-8s %6d %8d | %12.3f %12.3f %7.1fx | %16x".formatted(file.getName(),
              type.name(), scans.size(), merged[0].length, toMs(generalMedian), toMs(mergedMedian),
              generalMedian / mergedMedian, hash));
        }
      }
    }

    logger.info("SpectraMerging fast path benchmark, times in ms, tolerance " + TOLERANCE + "\n"
        + String.join("\n", rows));
  }

  /**
   * Tests the assumption behind {@link SortedSpectraMerger#MAX_SPECTRA}: the fast path pays off
   * for few, dense spectra. Sweeps the number of spectra beyond the cutoff for synthetic spectra
   * with a varying fraction of peaks shared between spectra, and for consecutive (dense) and
   * spread out (sparser) MS1 scans of the test files. Peaks per signal = input peaks per merged
   * signal, a measure of density. Max chain = longest chain of overlapping peaks, the fast path
   * falls back to the general merger above 128.
   */
  @Test
  void benchmarkFastPathCrossover() {
    final int[] numSpectra = {2, 4, 8, 12, 16, 24, 32, 48, 64};
    final List<String> rows = new ArrayList<>();
    rows.add("%-22s %7s %7s %10s %9s | %12s %12s %8s".formatted("data", "spectra", "peaks",
        "peaks/sig", "max chain", "general med", "fast med", "speedup"));

    final var random = new Random(42);
    for (final int peaksPerSpectrum : new int[]{100, 1000}) {
      for (final double shared : new double[]{1, 0.5, 0.1, 0}) {
        for (final int count : numSpectra) {
          final List<SimpleMassList> scans = syntheticSpectra(random, count, peaksPerSpectrum,
              shared);
          rows.add(crossoverRow("synthetic shared=%.1f".formatted(shared), scans));
        }
      }
    }

    final RawDataFile[] files = ProjectService.getProject().getDataFiles();
    Arrays.sort(files, Comparator.comparing(RawDataFile::getName));
    for (final RawDataFile file : files) {
      final List<Scan> ms1Scans = file.getScanNumbers(1);
      for (final int count : numSpectra) {
        if (count > ms1Scans.size()) {
          break;
        }
        // consecutive scans share most peaks, scans spread over the run share fewer
        final List<Scan> consecutive = ms1Scans.subList(0, count);
        rows.add(crossoverRow(file.getName() + " consec.", consecutive));
        final int stride = ms1Scans.size() / count;
        final List<Scan> spread = new ArrayList<>();
        for (int i = 0; i < count; i++) {
          spread.add(ms1Scans.get(i * stride));
        }
        rows.add(crossoverRow(file.getName() + " spread", spread));
      }
    }

    logger.info("SpectraMerging fast path crossover, SUMMED, times in ms, tolerance " + TOLERANCE
        + "\n" + String.join("\n", rows));
  }

  /**
   * @param shared fraction of peaks per spectrum that come from a common peak list, the others
   *               have random m/z
   * @return spectra sorted by m/z, 100 - 1000 m/z, log-normal intensities
   */
  private static @NotNull List<SimpleMassList> syntheticSpectra(final @NotNull Random random,
      final int count, final int peaksPerSpectrum, final double shared) {
    final double[] common = random.doubles(peaksPerSpectrum, 100, 1000).toArray();
    final List<SimpleMassList> scans = new ArrayList<>();
    for (int s = 0; s < count; s++) {
      final double[] mzs = new double[peaksPerSpectrum];
      for (int i = 0; i < peaksPerSpectrum; i++) {
        // shared peaks scatter by about 2 ppm, well within the merge tolerance
        mzs[i] = random.nextDouble() < shared ? common[i] * (1 + random.nextGaussian() * 2e-6)
            : random.nextDouble(100, 1000);
      }
      Arrays.sort(mzs);
      final double[] intensities = random.doubles(peaksPerSpectrum)
          .map(i -> 1e4 * Math.exp(random.nextGaussian() * 1.5)).toArray();
      scans.add(new SimpleMassList(null, mzs, intensities));
    }
    return scans;
  }

  /**
   * Measures the fast and the general merger and checks that both yield identical results.
   */
  private static @NotNull String crossoverRow(final @NotNull String name,
      final @NotNull List<? extends MassSpectrum> scans) {
    final double[][] general = SpectraMerging.calculatedMergedMzsAndIntensitiesGeneral(scans,
        TOLERANCE, IntensityMergingType.SUMMED, SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null,
        null);
    final double[][] fast = SortedSpectraMerger.merge(scans, TOLERANCE,
        IntensityMergingType.SUMMED, 0);
    for (int i = 0; i < general.length; i++) {
      Assertions.assertArrayEquals(rawBits(general[i]), rawBits(fast[i]), name);
    }

    final double[] allMzs = scans.stream()
        .flatMapToDouble(s -> Arrays.stream(s.getMzValues(new double[s.getNumberOfDataPoints()])))
        .sorted().toArray();
    // same chain rule as SortedSpectraMerger.merge
    int maxChain = 0;
    for (int first = 0, end; first < allMzs.length; first = end) {
      end = first + 1;
      double upper = allMzs[first] + TOLERANCE.getMzToleranceForMass(allMzs[first]);
      while (end < allMzs.length
          && allMzs[end] - TOLERANCE.getMzToleranceForMass(allMzs[end]) <= upper) {
        upper = Math.max(upper, allMzs[end] + TOLERANCE.getMzToleranceForMass(allMzs[end]));
        end++;
      }
      maxChain = Math.max(maxChain, end - first);
    }

    final long[] generalNanos = measure(
        () -> SpectraMerging.calculatedMergedMzsAndIntensitiesGeneral(scans, TOLERANCE,
            IntensityMergingType.SUMMED, SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null,
            null));
    final long[] fastNanos = measure(
        () -> SortedSpectraMerger.merge(scans, TOLERANCE, IntensityMergingType.SUMMED, 0));
    final double generalMedian = median(generalNanos);
    final double fastMedian = median(fastNanos);
    return "%-22s %7d %7d %10.2f %9s | %12.3f %12.3f %7.2fx".formatted(name, scans.size(),
        allMzs.length, (double) allMzs.length / general[0].length,
        maxChain > 128 ? maxChain + " (fb)" : String.valueOf(maxChain), toMs(generalMedian),
        toMs(fastMedian), generalMedian / fastMedian);
  }

  private static long @NotNull [] rawBits(final double @NotNull [] values) {
    return Arrays.stream(values).mapToLong(Double::doubleToRawLongBits).toArray();
  }
}
