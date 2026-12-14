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
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * GC-EI identity matching as the mzatlas engine searches its GC-EI databases (mzatlas doc 03,
 * profiles {@code gc-ei-lowres-v2} / {@code gc-ei-highres-v2}), so that imported spectral libraries
 * and mzatlas databases give the same scores for the same spectra:
 * <ul>
 *   <li>at nominal mass both spectra are summed to integer m/z; signals below the query file's
 *   scan start are left out of both spectra and their norms, when the caller knows it;</li>
 *   <li>signals are weighted {@code m/z × √intensity} and aligned one to one, best pair first;</li>
 *   <li>a match needs the minimum matched signals and the match factor on the cosine's 0-1
 *   scale: at nominal mass NIST's composite, at high resolution the squared cosine;</li>
 *   <li>the score is the match factor, as mzatlas scores GC-EI matches.</li>
 * </ul>
 * The query is scored as given: the caller filters its signals as it filters queries sent to
 * mzatlas (the query signal filter of {@code RowsSpectralMatchTask}).
 * <p>
 * A library search ({@link #prepareLibrarySearch}) first builds the engine's candidate index at
 * nominal mass and rescores only the best {@value #CANDIDATE_CAP} spectra sharing at least
 * {@value #CANDIDATE_MIN_SHARED} masses with the query, as the engine does. At high resolution
 * every library spectrum is scored.
 */
public class MzatlasGcEiSpectralSimilarity extends SpectralSimilarityFunction {

  public static final String NAME = "mzatlas GC-EI identity";
  /**
   * The engine's candidate cap of GC-EI identity search.
   */
  static final int CANDIDATE_CAP = 500;
  /**
   * Shared masses a candidate needs (the engine's candidate floor; at most the minimum matched
   * signals).
   */
  static final int CANDIDATE_MIN_SHARED = 3;

  private final GcEiMassResolution resolution;
  private final double minSimilarity;
  private final boolean useIndex;
  // decision: scratch of pairwise matching is pooled on this function instead of in a ThreadLocal,
  // so it is released with the function instead of staying in the long-lived worker threads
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
   * @param resolution     {@link GcEiMassResolution#NOMINAL} or
   *                       {@link GcEiMassResolution#HIGH_RESOLUTION}; callers resolve
   *                       {@link GcEiMassResolution#DETECT} first
   * @param minSimilarity  the minimum similarity (0-1) that the score, the match factor, must reach
   * @param useIndex       whether a library search at nominal mass generates candidates with the
   *                       index; otherwise it scores every library spectrum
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
    // assumption: an unresolved DETECT (only from a hand-edited batch) matches at nominal mass,
    // as every GC-EI library mzatlas ships is nominal
    return resolution != GcEiMassResolution.HIGH_RESOLUTION;
  }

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
      return match(state.scorer, state.query, lib[0], lib[1], library.length, 0d, minMatch);
    } finally {
      // assumption: every pair prepares the scratch it reads, so a state left by a failed pair can
      // be reused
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
  static double[][] arrays(@NotNull final DataPoint[] dps) {
    final double[][] arrays = new double[2][dps.length];
    for (int i = 0; i < dps.length; i++) {
      arrays[0][i] = dps[i].getMZ();
      arrays[1][i] = dps[i].getIntensity();
    }
    return arrays;
  }

  /**
   * The lower m/z bound of a query from its scan start: rounded at nominal mass, none when unknown.
   */
  double minMz(@Nullable final Double scanStartMz) {
    if (scanStartMz == null || !Double.isFinite(scanStartMz) || scanStartMz <= 0) {
      return 0d;
    }
    return isNominal() ? Math.round(scanStartMz) : scanStartMz;
  }

  static GcEiScorer.Tolerance tolerance(@NotNull final MZTolerance mzTol) {
    return mzTol::getMzToleranceForMass;
  }

  /**
   * Score the library spectrum against the prepared query.
   *
   * @return the similarity if the match passes the thresholds, else null
   */
  @Nullable
  SpectralSimilarity match(@NotNull final GcEiScorer scorer, @NotNull final PreparedQuery query,
      final double[] mz, final double[] intensity, final int n, final double minMz,
      final int minMatch) {
    final GcEiScore score = scorer.score(query, mz, intensity, n, minMz, true);
    if (!accepted(score, minMatch)) {
      return null;
    }
    return similarity(score, query.side, scorer.library(), scorer.matchedPairs());
  }

  boolean accepted(@NotNull final GcEiScore score, final int minMatch) {
    return score.matched() >= minMatch && score.cosine() > 0f && !Float.isNaN(score.cosine())
        // in float, as the engine compares its f32 match score with the f32 threshold mzmine sends
        && score.matchFactor() >= (float) minSimilarity;
  }

  /**
   * The similarity with the scored signals of both spectra and their pairs.
   */
  @NotNull
  static SpectralSimilarity similarity(@NotNull final GcEiScore score, @NotNull final Side query,
      @NotNull final Side library, final int[][] pairs) {
    final DataPoint[] queryPeaks = dataPoints(query);
    final DataPoint[] libraryPeaks = dataPoints(library);
    final List<DataPoint[]> aligned = new ArrayList<>(pairs[0].length);
    for (int k = 0; k < pairs[0].length; k++) {
      aligned.add(new DataPoint[]{libraryPeaks[pairs[1][k]], queryPeaks[pairs[0][k]]});
    }
    return new SpectralSimilarity(NAME, score.matchFactor(), score.matched(),
        score.explainedLibrary(), libraryPeaks, queryPeaks, aligned);
  }

  private static DataPoint[] dataPoints(@NotNull final Side side) {
    final DataPoint[] dps = new DataPoint[side.n];
    for (int i = 0; i < side.n; i++) {
      dps[i] = new SimpleDataPoint(side.mz[i], side.intensity[i]);
    }
    return dps;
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
   * Scratch of pairwise matching for one pair at a time, pooled in {@link #pairwise}.
   */
  private record Pairwise(GcEiScorer scorer, PreparedQuery query) {

    Pairwise(final GcEiScorer scorer) {
      this(scorer, new PreparedQuery());
    }
  }
}
