package io.github.mzmine.util.scans.similarity.impl.mzatlas;

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.impl.SimpleDataPoint;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.util.scans.similarity.LibrarySpectralSearch;
import io.github.mzmine.util.scans.similarity.SpectralSimilarity;
import io.github.mzmine.util.scans.similarity.SpectralSimilarityFunction;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.GcEiScorer.PreparedQuery;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.GcEiScorer.Side;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * GC-EI identity matching with the same scores as the mzatlas GC-EI search, so imported libraries
 * and mzatlas databases give the same score for the same spectra.
 * <ul>
 *   <li>At nominal mass, both spectra are summed to integer m/z.</li>
 *   <li>Signals are weighted by {@code m/z * sqrt(intensity)} and matched one to one.</li>
 *   <li>The score is the match factor (0-1): the NIST composite at nominal mass, the squared
 *   cosine at high resolution.</li>
 * </ul>
 * A library search ({@link #prepareLibrarySearch}) at nominal mass uses an index to find the best
 * {@value #CANDIDATE_CAP} candidates with at least {@value #CANDIDATE_MIN_SHARED} shared masses
 * and only scores those. At high resolution, every library spectrum is scored.
 */
public class MzatlasGcEiSpectralSimilarity extends SpectralSimilarityFunction {

  public static final String NAME = "mzatlas GC-EI identity";
  /**
   * Maximum number of candidates scored per query.
   */
  static final int CANDIDATE_CAP = 500;
  /**
   * Minimum shared masses of a candidate, at most the minimum matched signals.
   */
  static final int CANDIDATE_MIN_SHARED = 3;

  private final GcEiMassResolution resolution;
  private final double minSimilarity;
  private final boolean useIndex;
  /**
   * Reusable buffers for pairwise matching. decision: pooled here instead of in a ThreadLocal, so
   * they are released with this function and not kept by the worker threads.
   */
  private final ConcurrentLinkedQueue<Pairwise> pairwise = new ConcurrentLinkedQueue<>();

  /**
   * required default constructor in module for initial instance in config
   */
  public MzatlasGcEiSpectralSimilarity() {
    this(GcEiMassResolution.NOMINAL, MzatlasGcEiSpectralSimilarityParameters.DEFAULT_MIN_SIMILARITY,
        true);
  }

  public MzatlasGcEiSpectralSimilarity(@NotNull final ParameterSet parameters) {
    this(parameters.getValue(MzatlasGcEiSpectralSimilarityParameters.resolution),
        parameters.getValue(MzatlasGcEiSpectralSimilarityParameters.minSimilarity), true);
  }

  /**
   * @param resolution    {@link GcEiMassResolution#NOMINAL} or
   *                      {@link GcEiMassResolution#HIGH_RESOLUTION}. Callers resolve
   *                      {@link GcEiMassResolution#AUTO} first
   * @param minSimilarity the minimum match factor (0-1)
   * @param useIndex      true to use the candidate index at nominal mass, false to score every
   *                      library spectrum
   */
  MzatlasGcEiSpectralSimilarity(@NotNull final GcEiMassResolution resolution,
      final double minSimilarity, final boolean useIndex) {
    this.resolution = resolution;
    this.minSimilarity = minSimilarity;
    this.useIndex = useIndex;
  }

  /**
   * @return false only for {@link GcEiMassResolution#HIGH_RESOLUTION}
   */
  boolean isNominal() {
    // assumption: an unresolved AUTO (only from a hand-edited batch) matches at nominal mass
    return resolution != GcEiMassResolution.HIGH_RESOLUTION;
  }

  /**
   * Scores one pair of spectra. Unlike {@link #prepareLibrarySearch}, this has no scan start of the
   * query file, so library signals below the scan start are not removed and the same pair may
   * score lower.
   */
  @Override
  public @Nullable SpectralSimilarity getSimilarity(final MZTolerance mzTol, final int minMatch,
      final DataPoint[] library, final DataPoint[] query) {
    final Pairwise polled = pairwise.poll();
    final Pairwise state = polled != null ? polled : new Pairwise(new GcEiScorer(isNominal()));
    try {
      final double[][] q = arrays(query);
      final GcEiScorer.Tolerance tolerance = tolerance(mzTol);
      state.scorer.prepareQuery(q[0], q[1], q[0].length, 0d, tolerance, state.query);
      final double[][] lib = arrays(library);
      return match(state.scorer, state.query, q, lib[0], lib[1], library.length, 0d, minMatch);
    } finally {
      // assumption: each pair overwrites the buffers it reads, so buffers of a failed pair can be
      // reused
      pairwise.offer(state);
    }
  }

  @Override
  public @Nullable LibrarySpectralSearch prepareLibrarySearch(
      @NotNull final List<? extends SpectralLibraryEntry> entries, @NotNull final MZTolerance mzTol,
      final int minMatch) {
    return new MzatlasGcEiLibrarySearch(this, entries, mzTol, minMatch,
        useIndex && isNominal());
  }

  /**
   * @param dps a spectrum
   * @return [0] m/z, [1] intensities
   */
  static double @NotNull [][] arrays(@NotNull final DataPoint[] dps) {
    final double[][] arrays = new double[2][dps.length];
    for (int i = 0; i < dps.length; i++) {
      arrays[0][i] = dps[i].getMZ();
      arrays[1][i] = dps[i].getIntensity();
    }
    return arrays;
  }

  /**
   * @param scanStartMz the lowest scanned m/z of the query file, or {@code null}
   * @return the lowest m/z used for matching, rounded at nominal mass. 0 if unknown
   */
  double minMz(@Nullable final Double scanStartMz) {
    if (scanStartMz == null || !Double.isFinite(scanStartMz) || scanStartMz <= 0) {
      return 0d;
    }
    return isNominal() ? Math.round(scanStartMz) : scanStartMz;
  }

  /**
   * @param mzTol the m/z tolerance
   * @return the tolerance for the scorer
   */
  static @NotNull GcEiScorer.Tolerance tolerance(@NotNull final MZTolerance mzTol) {
    return mzTol::getMzToleranceForMass;
  }

  /**
   * Scores a library spectrum against the prepared query.
   *
   * @param scorer    the scorer
   * @param query     the prepared query
   * @param originalQueryPeaks the original query signals the query was prepared from: [0] m/z, [1]
   *                  intensity
   * @param mz        the library m/z values
   * @param intensity the library intensities
   * @param n         the number of library signals
   * @param minMz     the lowest m/z used for matching
   * @param minMatch  the minimum matched signals
   * @return the similarity if the match passes the thresholds, else null
   */
  @Nullable
  SpectralSimilarity match(@NotNull final GcEiScorer scorer, @NotNull final PreparedQuery query,
      final double @NotNull [] @NotNull [] originalQueryPeaks, final double @NotNull [] mz,
      final double @NotNull [] intensity, final int n, final double minMz, final int minMatch) {
    final GcEiScore score = scorer.score(query, mz, intensity, n, minMz, true);
    if (!accepted(score, minMatch)) {
      return null;
    }
    final boolean nominal = isNominal();
    final List<List<DataPoint>> queryOriginals = originalSignals(nominal, query.side,
        originalQueryPeaks[0], originalQueryPeaks[1], originalQueryPeaks[0].length);
    final List<List<DataPoint>> libraryOriginals = originalSignals(nominal, scorer.library(), mz,
        intensity, n);
    return similarity(score, queryOriginals, libraryOriginals, scorer.matchedPairs());
  }

  /**
   * @param score    the score of a library spectrum
   * @param minMatch the minimum matched signals
   * @return true if the score passes the minimum matched signals and the minimum similarity
   */
  boolean accepted(@NotNull final GcEiScore score, final int minMatch) {
    return score.matched() >= minMatch && score.cosine() > 0f && !Float.isNaN(score.cosine())
        // compared in float precision like mzatlas
        && score.matchFactor() >= (float) minSimilarity;
  }

  /**
   * Creates the similarity with the original signals of both spectra, so they show at their own
   * m/z and intensity. A matched pair of prepared signals becomes one aligned pair per combination
   * of their original signals, e.g., two query signals summed into the same integer m/z are both
   * paired with the same library signal.
   *
   * @param score   the score
   * @param query   per prepared query signal, its original signals
   * @param library per prepared library signal, its original signals
   * @param pairs   [0] query indices, [1] library indices of the matched pairs
   * @return the similarity
   */
  @NotNull
  static SpectralSimilarity similarity(@NotNull final GcEiScore score,
      @NotNull final List<List<DataPoint>> query, @NotNull final List<List<DataPoint>> library,
      final int @NotNull [] @NotNull [] pairs) {
    final List<DataPoint[]> aligned = new ArrayList<>(pairs[0].length);
    for (int k = 0; k < pairs[0].length; k++) {
      for (final DataPoint lib : library.get(pairs[1][k])) {
        for (final DataPoint q : query.get(pairs[0][k])) {
          aligned.add(new DataPoint[]{lib, q});
        }
      }
    }
    return new SpectralSimilarity(NAME, score.matchFactor(), score.matched(),
        score.explainedLibrary(), flatten(library), flatten(query), aligned);
  }

  /**
   * Maps the original signals of a spectrum to the prepared signals of {@link GcEiScorer#prepare}.
   * At nominal mass, a prepared signal holds all originals that were summed into its integer m/z.
   * At high resolution, each prepared signal holds the one original it was copied from. Originals
   * that were dropped (below the scan start, or without positive intensity at nominal mass) are in
   * no group.
   *
   * @param nominal   true if the signals were summed to integer m/z
   * @param side      the prepared signals
   * @param mz        the original m/z values
   * @param intensity the original intensities
   * @param n         the number of original signals
   * @return per prepared signal, its original signals in input order
   */
  static @NotNull List<List<DataPoint>> originalSignals(final boolean nominal,
      @NotNull final Side side, final double @NotNull [] mz, final double @NotNull [] intensity,
      final int n) {
    final List<List<DataPoint>> groups = new ArrayList<>(side.n);
    for (int j = 0; j < side.n; j++) {
      groups.add(new ArrayList<>(1));
    }
    for (int i = 0; i < n; i++) {
      final double key;
      if (nominal) {
        // same rule as GcEiScorer.nominalSums: these signals are not part of any sum
        if (!((float) intensity[i] > 0f) || !Double.isFinite(mz[i])) {
          continue;
        }
        key = Math.round(mz[i]);
      } else {
        key = mz[i];
      }
      int j = Arrays.binarySearch(side.mz, 0, side.n, key);
      if (j < 0) {
        // removed below the scan start
        continue;
      }
      if (!nominal) {
        // equal m/z at high resolution: the stable sort in prepare keeps the input order, so take
        // the first equal signal that has no original yet
        while (j > 0 && Double.compare(side.mz[j - 1], key) == 0) {
          j--;
        }
        while (!groups.get(j).isEmpty() && j + 1 < side.n
            && Double.compare(side.mz[j + 1], key) == 0) {
          j++;
        }
      }
      groups.get(j).add(new SimpleDataPoint(mz[i], intensity[i]));
    }
    return groups;
  }

  private static DataPoint @NotNull [] flatten(@NotNull final List<List<DataPoint>> groups) {
    return groups.stream().flatMap(List::stream).toArray(DataPoint[]::new);
  }

  @Override
  public @NotNull String getName() {
    return NAME;
  }

  @Override
  public @Nullable Class<? extends ParameterSet> getParameterSetClass() {
    return MzatlasGcEiSpectralSimilarityParameters.class;
  }

  @Override
  public String toString() {
    return NAME + " (" + resolution + ", similarity >= " + minSimilarity + ", index " + useIndex + ")";
  }

  /**
   * Buffers to match one pair at a time, pooled in {@link #pairwise}.
   */
  private record Pairwise(GcEiScorer scorer, PreparedQuery query) {

    Pairwise(final GcEiScorer scorer) {
      this(scorer, new PreparedQuery());
    }
  }
}
