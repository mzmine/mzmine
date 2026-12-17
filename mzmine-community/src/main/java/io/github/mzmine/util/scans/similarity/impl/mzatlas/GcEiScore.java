package io.github.mzmine.util.scans.similarity.impl.mzatlas;

/**
 * Score of one library spectrum in GC-EI identity search, in float precision like mzatlas. Signals
 * are weighted by {@code m/z * sqrt(intensity)}.
 *
 * @param cosine           the weighted cosine
 * @param matched          number of matched signals
 * @param explainedQuery   matched share of the summed query weights, not of the raw intensity
 * @param explainedLibrary matched share of the summed library weights, not of the raw intensity
 * @param reverse          the reverse cosine: unmatched query signals are left out
 * @param composite        the NIST composite score at nominal mass, else the cosine
 * @param reverseComposite the composite of the reverse match at nominal mass, else the reverse
 *                         cosine
 * @param libraryPeaks     number of library signals in the score
 * @param nominal          true if scored at nominal mass
 */
public record GcEiScore(float cosine, int matched, float explainedQuery, float explainedLibrary,
                        float reverse, float composite, float reverseComposite, int libraryPeaks,
                        boolean nominal) {

  /**
   * Weight of the composite in the rank score.
   */
  static final float RANK_COMPOSITE_WEIGHT = 0.925f;
  /**
   * Weight of the explained library weights in the rank score.
   */
  static final float RANK_EXPLAINED_LIBRARY_WEIGHT = 0.075f;

  static GcEiScore unmatched(final int libraryPeaks, final boolean nominal) {
    return new GcEiScore(0f, 0, 0f, 0f, 0f, 0f, 0f, libraryPeaks, nominal);
  }

  /**
   * @return the match factor (0-1, NIST MS Search shows it times 999): the composite at nominal
   * mass, else the squared cosine
   */
  public float matchFactor() {
    return Math.min(1f, nominal ? composite : cosine * cosine);
  }

  /**
   * @return the reverse match factor (0-1)
   */
  public float reverseMatchFactor() {
    return Math.min(1f, nominal ? reverseComposite : reverse * reverse);
  }

  /**
   * @return the rank score: 0.925 * composite + 0.075 * explained library weights, at least 0
   */
  public float rankScore() {
    return Math.max(0f,
        RANK_COMPOSITE_WEIGHT * composite + RANK_EXPLAINED_LIBRARY_WEIGHT * explainedLibrary);
  }
}
