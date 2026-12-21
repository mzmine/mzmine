package io.github.mzmine.util.scans.similarity.impl.mzatlas;

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.util.scans.similarity.LibrarySpectralSearch;
import io.github.mzmine.util.scans.similarity.SpectralSimilarity;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.GcEiScorer.PreparedQuery;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.NominalGcEiIndex.PeakBuffers;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.IntPredicate;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * GC-EI identity search of {@link MzatlasGcEiSpectralSimilarity} against library entries. At
 * nominal mass, a candidate index is built once for all queries. Otherwise, every library spectrum
 * is scored. Library spectra with a precursor m/z are MS2 spectra and are not matched.
 */
final class MzatlasGcEiLibrarySearch implements LibrarySpectralSearch {

  private static final Logger logger = Logger.getLogger(MzatlasGcEiLibrarySearch.class.getName());

  private final MzatlasGcEiSpectralSimilarity function;
  private final List<? extends SpectralLibraryEntry> entries;
  private final GcEiScorer.Tolerance tolerance;
  private final int minMatch;
  private final @Nullable NominalGcEiIndex index;
  /**
   * Reusable buffers, at most one per query that ran at the same time. decision: pooled here
   * instead of in a ThreadLocal, so they are released with this search and not kept by the worker
   * threads.
   */
  private final ConcurrentLinkedQueue<State> states = new ConcurrentLinkedQueue<>();

  MzatlasGcEiLibrarySearch(@NotNull final MzatlasGcEiSpectralSimilarity function,
      @NotNull final List<? extends SpectralLibraryEntry> entries, @NotNull final MZTolerance mzTol,
      final int minMatch, final boolean useIndex) {
    this.function = function;
    this.entries = entries;
    this.tolerance = MzatlasGcEiSpectralSimilarity.tolerance(mzTol);
    this.minMatch = minMatch;
    if (useIndex) {
      final long start = System.nanoTime();
      index = NominalGcEiIndex.build(new EntrySpectra(entries));
      final long millis = (System.nanoTime() - start) / 1_000_000;
      logger.info(
          () -> "Built the GC-EI candidate index of %d library spectra in %d ms (%.1f MiB)".formatted(
              index.rows(), millis, index.bytes() / (1024d * 1024d)));
    } else {
      index = null;
    }
  }

  boolean hasIndex() {
    return index != null;
  }

  @Override
  public @NotNull List<LibraryMatch> search(@NotNull final DataPoint[] query,
      @Nullable final Double scanStartMz, @NotNull final IntPredicate admitted) {
    final State s = acquire();
    try {
      final double[][] q = MzatlasGcEiSpectralSimilarity.arrays(query);
      final double minMz = function.minMz(scanStartMz);
      s.scorer.prepareQuery(q[0], q[1], q[0].length, minMz, tolerance, s.query);
      if (s.query.side.norm == 0d || s.query.side.n < minMatch) {
        return List.of();
      }
      final List<LibraryMatch> matches = new ArrayList<>();
      if (index != null) {
        final int[] candidates = index.candidates(s.query.side.mz, s.query.side.intensity,
            s.query.side.n, tolerance,
            Math.min(MzatlasGcEiSpectralSimilarity.CANDIDATE_MIN_SHARED, minMatch),
            MzatlasGcEiSpectralSimilarity.CANDIDATE_CAP, admitted, s.indexScratch);
        for (final int row : candidates) {
          score(s, q, row, minMz, matches);
        }
      } else {
        for (int row = 0; row < entries.size(); row++) {
          if (isGcEi(entries.get(row)) && admitted.test(row)) {
            score(s, q, row, minMz, matches);
          }
        }
      }
      return matches;
    } finally {
      // assumption: each query overwrites the buffers it reads, so buffers of a failed query can be
      // reused
      states.offer(s);
    }
  }

  /**
   * Takes buffers from the pool for one query. Return them with {@code states.offer}.
   *
   * @return free buffers, new if all are in use
   */
  private @NotNull State acquire() {
    final State s = states.poll();
    return s != null ? s : new State(new GcEiScorer(function.isNominal()));
  }

  /**
   * @param s          the buffers of this query
   * @param queryPeaks the original query signals: [0] m/z, [1] intensity
   * @param row        the library entry to score
   * @param minMz      the lowest m/z used for matching
   * @param matches    receives the match if it passes the thresholds
   */
  private void score(@NotNull final State s, final double @NotNull [] @NotNull [] queryPeaks,
      final int row, final double minMz, @NotNull final List<LibraryMatch> matches) {
    final int n = EntrySpectra.read(entries.get(row), s.buffers);
    final SpectralSimilarity similarity = function.match(s.scorer, s.query, queryPeaks,
        s.buffers.mz,
        s.buffers.intensity, n, minMz, minMatch);
    if (similarity != null) {
      matches.add(new LibraryMatch(row, similarity));
    }
  }

  /**
   * @param entry a library entry
   * @return true for GC-EI spectra, which have no precursor m/z
   */
  private static boolean isGcEi(@NotNull final SpectralLibraryEntry entry) {
    return entry.getPrecursorMZ() == null;
  }

  /**
   * Buffers for one query at a time, pooled in {@link #states}.
   */
  private static final class State {

    final GcEiScorer scorer;
    final PreparedQuery query = new PreparedQuery();
    final PeakBuffers buffers = new PeakBuffers();
    final NominalGcEiIndex.Scratch indexScratch = new NominalGcEiIndex.Scratch();

    State(final GcEiScorer scorer) {
      this.scorer = scorer;
    }
  }

  /**
   * Library entries as index rows. MS2 entries have no peaks in the index.
   */
  private record EntrySpectra(List<? extends SpectralLibraryEntry> entries) implements
      NominalGcEiIndex.Spectra {

    @Override
    public int size() {
      return entries.size();
    }

    @Override
    public int peaks(final int row, @NotNull final PeakBuffers buffers) {
      final SpectralLibraryEntry entry = entries.get(row);
      return isGcEi(entry) ? read(entry, buffers) : 0;
    }

    static int read(final SpectralLibraryEntry entry, final PeakBuffers buffers) {
      final int n = entry.getNumberOfDataPoints();
      buffers.ensure(n);
      if (n == 0) {
        return 0;
      }
      buffers.mz = entry.getMzValues(buffers.mz);
      buffers.intensity = entry.getIntensityValues(buffers.intensity);
      return n;
    }
  }
}
