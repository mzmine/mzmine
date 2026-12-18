package io.github.mzmine.util.scans.similarity.impl.mzatlas;

import io.github.mzmine.util.scans.similarity.impl.mzatlas.GcEiScorer.PreparedQuery;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * The scorer against values of the mzatlas engine: the expected numbers are the output of the
 * engine's {@code gc-ei-lowres-v2} identity search (mzatlas {@code gc_ei_parity} example) for the
 * same synthetic spectra with scan start 40.
 */
class GcEiScorerTest {

  static final GcEiScorer.Tolerance HALF_DA = mz -> 0.5;

  // ions below the scan start (30), and two that sum into m/z 45
  static final double[] QUERY_MZ = {30.0, 41.04, 43.02, 44.6, 45.4, 55.05, 57.07, 71.09, 85.1,
      99.12, 113.13, 127.15, 142.17};
  static final double[] QUERY_INTENSITY = {500, 1200, 3000, 50, 100, 800, 9999, 4500, 3900, 600,
      450, 300, 1500};

  // a close match with a signal below the scan start
  static final double[] LIB0_MZ = {39.0, 41, 43, 55, 57, 71, 85, 99, 113, 127, 142, 156};
  static final double[] LIB0_INTENSITY = {700, 1000, 3300, 700, 10000, 4000, 4100, 500, 400, 350,
      1300, 80};
  // shares three masses only
  static final double[] LIB1_MZ = {43, 57, 58, 71, 73, 147, 207, 281};
  static final double[] LIB1_INTENSITY = {5000, 2000, 9000, 100, 9999, 3000, 1500, 800};
  // a partial match
  static final double[] LIB2_MZ = {41, 43, 57, 71, 85, 99, 113, 127, 155, 170};
  static final double[] LIB2_INTENSITY = {200, 9999, 5000, 3000, 2000, 1000, 500, 250, 7000,
      2000};
  // accurate masses, two pairs sum into 43 and 57
  static final double[] LIB3_MZ = {41.0391, 43.0184, 43.0548, 55.0548, 57.0704, 57.034, 71.0861,
      85.1017, 99.1174, 142.1722};
  static final double[] LIB3_INTENSITY = {1000, 1500, 1600, 800, 6000, 3000, 4600, 3800, 650,
      1400};

  private static GcEiScore score(final GcEiScorer scorer, final PreparedQuery query,
      final double[] mz, final double[] intensity) {
    return scorer.score(query, mz, intensity, mz.length, 40, true);
  }

  /**
   * A match factor on NIST's 0-999 scale, as the engine's NIST cross-checks report it.
   */
  private static int nistScale(final float matchFactor) {
    return Math.round(999f * matchFactor);
  }

  @Test
  void scoresAsTheEngine() {
    final GcEiScorer scorer = new GcEiScorer(true);
    final PreparedQuery query = new PreparedQuery();
    scorer.prepareQuery(QUERY_MZ, QUERY_INTENSITY, QUERY_MZ.length, 40, HALF_DA, query);

    final GcEiScore s0 = score(scorer, query, LIB0_MZ, LIB0_INTENSITY);
    Assertions.assertEquals(0.99064124f, s0.cosine());
    Assertions.assertEquals(0.94544053f, s0.composite());
    Assertions.assertEquals(944, nistScale(s0.matchFactor()));
    Assertions.assertEquals(944, nistScale(s0.reverseMatchFactor()));
    Assertions.assertEquals(10, s0.matched());
    Assertions.assertEquals(0.9592252f, s0.explainedLibrary());
    Assertions.assertEquals(0.94647443f, s0.rankScore());

    final GcEiScore s3 = score(scorer, query, LIB3_MZ, LIB3_INTENSITY);
    Assertions.assertEquals(0.96003914f, s3.cosine());
    Assertions.assertEquals(0.93190086f, s3.composite());
    Assertions.assertEquals(931, nistScale(s3.matchFactor()));
    Assertions.assertEquals(972, nistScale(s3.reverseMatchFactor()));
    Assertions.assertEquals(8, s3.matched());
    Assertions.assertEquals(1f, s3.explainedLibrary());
    Assertions.assertEquals(0.9370083f, s3.rankScore());

    final GcEiScore s2 = score(scorer, query, LIB2_MZ, LIB2_INTENSITY);
    Assertions.assertEquals(0.43419704f, s2.cosine());
    Assertions.assertEquals(0.3853159f, s2.composite());
    Assertions.assertEquals(385, nistScale(s2.matchFactor()));
    Assertions.assertEquals(451, nistScale(s2.reverseMatchFactor()));
    Assertions.assertEquals(8, s2.matched());
    Assertions.assertEquals(0.5412037f, s2.explainedLibrary());
    Assertions.assertEquals(0.3970075f, s2.rankScore());

    // below the engine's minimum of six matched signals
    Assertions.assertEquals(3, score(scorer, query, LIB1_MZ, LIB1_INTENSITY).matched());
  }

  @Test
  void identicalSpectraScoreFullMatchFactor() {
    final GcEiScorer scorer = new GcEiScorer(true);
    final PreparedQuery query = new PreparedQuery();
    scorer.prepareQuery(LIB2_MZ, LIB2_INTENSITY, LIB2_MZ.length, 0, HALF_DA, query);
    final GcEiScore score = score(scorer, query, LIB2_MZ, LIB2_INTENSITY);
    Assertions.assertEquals(1f, score.cosine(), 1e-6f);
    Assertions.assertEquals(1f, score.matchFactor(), 1e-6f);
    Assertions.assertEquals(LIB2_MZ.length, score.matched());
    Assertions.assertEquals(1f, score.explainedLibrary(), 1e-6f);
  }

  @Test
  void sumsIonsIntoNominalMasses() {
    final GcEiScorer scorer = new GcEiScorer(true);
    // 44.5 rounds half up to 45; 0.4 rounds to 0 and a negative intensity is left out
    final double[] mz = {45.4, 44.5, 43.2, 0.4, 44.6, 60.0};
    final double[] intensity = {1, 2, 4, 8, 16, -1};
    final int n = scorer.nominalSums(mz, intensity, mz.length);
    Assertions.assertEquals(2, n);
    final double[] sumMz = new double[n];
    final float[] sumIntensity = new float[n];
    System.arraycopy(scorer.nominalSumMz(), 0, sumMz, 0, n);
    System.arraycopy(scorer.nominalSumIntensity(), 0, sumIntensity, 0, n);
    Assertions.assertArrayEquals(new double[]{43, 45}, sumMz);
    Assertions.assertArrayEquals(new float[]{4, 19}, sumIntensity);
  }

  @Test
  void accurateMassScoresWithoutComposite() {
    final GcEiScorer scorer = new GcEiScorer(false);
    final PreparedQuery query = new PreparedQuery();
    scorer.prepareQuery(LIB3_MZ, LIB3_INTENSITY, LIB3_MZ.length, 0, mz -> 0.01, query);
    final GcEiScore score = score(scorer, query, LIB3_MZ, LIB3_INTENSITY);
    Assertions.assertEquals(LIB3_MZ.length, score.matched());
    Assertions.assertEquals(1f, score.cosine(), 1e-6f);
    // at accurate mass the match factor is the squared cosine
    Assertions.assertEquals(1f, score.matchFactor(), 1e-6f);
    Assertions.assertTrue(!score.nominal());
  }
}
