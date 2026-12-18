package io.github.mzmine.util.scans.similarity.impl.mzatlas;

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.impl.SimpleDataPoint;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.util.scans.similarity.LibrarySpectralSearch.LibraryMatch;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.GcEiScorer.PreparedQuery;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.NominalGcEiIndex.PeakBuffers;
import io.github.mzmine.util.spectraldb.entry.SpectralDBEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;
import java.util.TreeSet;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * The candidate index against its definition (doc 03 §2 of mzatlas): rows that share enough masses
 * with the query, ranked by the index score, the cap keeping the best of them.
 */
class NominalGcEiIndexTest {

  private static final int ROWS = 3000;
  private static final int QUERIES = 40;

  /**
   * Deterministic integer-mass spectra with 8 to 60 signals.
   */
  private static double[][][] library() {
    final SplittableRandom random = new SplittableRandom(42);
    final double[][][] spectra = new double[ROWS][][];
    for (int row = 0; row < ROWS; row++) {
      final TreeSet<Integer> masses = new TreeSet<>();
      final int n = 8 + random.nextInt(53);
      while (masses.size() < n) {
        masses.add(40 + random.nextInt(360));
      }
      final double[] mz = masses.stream().mapToDouble(Integer::doubleValue).toArray();
      final double[] intensity = new double[n];
      for (int i = 0; i < n; i++) {
        intensity[i] = 1 + random.nextInt(999);
      }
      spectra[row] = new double[][]{mz, intensity};
    }
    return spectra;
  }

  /**
   * A library spectrum with noisy intensities, a few signals dropped and one added.
   */
  private static double[][] query(final double[][] source, final SplittableRandom random) {
    final List<double[]> peaks = new ArrayList<>();
    for (int i = 0; i < source[0].length; i++) {
      if (random.nextInt(8) > 0) {
        peaks.add(new double[]{source[0][i] + random.nextDouble(-0.3, 0.3),
            source[1][i] * random.nextDouble(0.5, 1.5)});
      }
    }
    peaks.add(new double[]{401.2, 500});
    return new double[][]{peaks.stream().mapToDouble(p -> p[0]).toArray(),
        peaks.stream().mapToDouble(p -> p[1]).toArray()};
  }

  private static NominalGcEiIndex index(final double[][][] spectra) {
    return NominalGcEiIndex.build(new NominalGcEiIndex.Spectra() {
      @Override
      public int size() {
        return spectra.length;
      }

      @Override
      public int peaks(final int row, final PeakBuffers buffers) {
        final int n = spectra[row][0].length;
        buffers.ensure(n);
        System.arraycopy(spectra[row][0], 0, buffers.mz, 0, n);
        System.arraycopy(spectra[row][1], 0, buffers.intensity, 0, n);
        return n;
      }
    });
  }

  @Test
  void candidatesShareMassesAndTheCapKeepsTheBest() {
    final double[][][] spectra = library();
    final NominalGcEiIndex index = index(spectra);
    Assertions.assertEquals(ROWS, index.rows());
    final SplittableRandom random = new SplittableRandom(7);
    final GcEiScorer scorer = new GcEiScorer(true);
    final PreparedQuery prepared = new PreparedQuery();
    final NominalGcEiIndex.Scratch scratch = new NominalGcEiIndex.Scratch();
    for (int k = 0; k < QUERIES; k++) {
      final int source = random.nextInt(ROWS);
      final double[][] q = query(spectra[source], random);
      scorer.prepareQuery(q[0], q[1], q[0].length, 0, GcEiScorerTest.HALF_DA, prepared);
      final var side = prepared.side;

      final int[] all = index.candidates(side.mz, side.intensity, side.n, GcEiScorerTest.HALF_DA,
          3, ROWS, row -> true, scratch);
      // exactly the rows sharing at least three nominal masses
      final int[] sharing = IntStream.range(0, ROWS)
          .filter(row -> shared(side.mz, side.n, spectra[row][0]) >= 3).toArray();
      final int[] sorted = all.clone();
      Arrays.sort(sorted);
      Assertions.assertArrayEquals(sharing, sorted, "query " + k);
      Assertions.assertTrue(Arrays.stream(all).anyMatch(row -> row == source), "source row of query " + k);

      // the cap keeps the head of the ranking, and admission is tested before a row takes a place
      final int[] capped = index.candidates(side.mz, side.intensity, side.n,
          GcEiScorerTest.HALF_DA, 3, 25, row -> true, scratch);
      Assertions.assertArrayEquals(Arrays.copyOf(all, Math.min(25, all.length)), capped, "query " + k);
      final int[] odd = index.candidates(side.mz, side.intensity, side.n, GcEiScorerTest.HALF_DA,
          3, 25, row -> row % 2 == 1, scratch);
      final int[] oddOfAll = Arrays.stream(all).filter(row -> row % 2 == 1).limit(25).toArray();
      Assertions.assertArrayEquals(oddOfAll, odd, "query " + k);
    }
  }

  private static int shared(final double[] queryMz, final int n, final double[] libraryMz) {
    int count = 0;
    for (int i = 0; i < n; i++) {
      if (Arrays.binarySearch(libraryMz, queryMz[i]) >= 0) {
        count++;
      }
    }
    return count;
  }

  @Test
  void indexedSearchFindsTheExhaustiveMatches() {
    final double[][][] spectra = library();
    // below the candidate cap the index changes nothing but speed
    final List<SpectralLibraryEntry> entries = new ArrayList<>();
    for (int row = 0; row < 400; row++) {
      entries.add(new SpectralDBEntry(null, spectra[row][0], spectra[row][1]));
    }
    final MzatlasGcEiSpectralSimilarity function = new MzatlasGcEiSpectralSimilarity(
        GcEiMassResolution.NOMINAL, 0, true);
    final MZTolerance tolerance = new MZTolerance(0.5, 0);
    final MzatlasGcEiLibrarySearch indexed = new MzatlasGcEiLibrarySearch(function, entries,
        tolerance, 6, true);
    final MzatlasGcEiLibrarySearch exhaustive = new MzatlasGcEiLibrarySearch(function, entries,
        tolerance, 6, false);
    Assertions.assertTrue(indexed.hasIndex());
    final SplittableRandom random = new SplittableRandom(11);
    int matches = 0;
    for (int k = 0; k < QUERIES; k++) {
      final double[][] q = query(spectra[random.nextInt(400)], random);
      final DataPoint[] query = new DataPoint[q[0].length];
      for (int i = 0; i < query.length; i++) {
        query[i] = new SimpleDataPoint(q[0][i], q[1][i]);
      }
      final List<LibraryMatch> a = indexed.search(query, 50d, row -> row != 3);
      final List<LibraryMatch> b = exhaustive.search(query, 50d, row -> row != 3);
      Assertions.assertEquals(rowsAndScores(b), rowsAndScores(a), "query " + k);
      matches += a.size();
    }
    Assertions.assertTrue(matches > QUERIES, "every query finds at least its source spectrum");
  }

  private static List<String> rowsAndScores(final List<LibraryMatch> matches) {
    return matches.stream()
        .map(m -> m.entryIndex() + ":" + m.similarity().getScore() + ":" + m.similarity()
            .getOverlap()).sorted().toList();
  }
}
