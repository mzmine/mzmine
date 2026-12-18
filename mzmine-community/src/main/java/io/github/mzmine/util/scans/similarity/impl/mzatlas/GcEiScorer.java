package io.github.mzmine.util.scans.similarity.impl.mzatlas;

import java.util.Arrays;
import org.jetbrains.annotations.NotNull;

/**
 * Computes the GC-EI identity score of mzatlas. Peaks are weighted by {@code m^1 × I^0.5} and
 * paired one to one within the m/z tolerance, starting with the pair of the largest weight
 * product. The score is the cosine of the weights. At nominal mass, the Stein & Scott composite
 * score is also computed, as in NIST MS Search.
 * <p>
 * Query and library spectra are prepared the same way. At nominal mass, peaks are summed to integer
 * m/z. Peaks below the scan start of the query are left out. Intensities are read as {@code float}
 * so that the scores match the mzatlas engine.
 * <p>
 * Not thread safe, use one scorer per thread. Prepare the query once, then score each library
 * spectrum against it.
 */
final class GcEiScorer {

  /**
   * The m/z exponent a of the peak weight {@code m^a × I^b}.
   */
  static final double MZ_POWER = 1d;
  /**
   * The intensity exponent b of the peak weight {@code m^a × I^b}.
   */
  static final double INTENSITY_POWER = 0.5d;

  private final boolean nominal;
  private final double mzPower;
  private final double intensityPower;

  // buffers of the integer m/z sums
  private long[] sortKeys = new long[0];
  private double[] sumMz = new double[0];
  private float[] sumIntensity = new float[0];

  private final Side library = new Side();
  // buffers of the pair search
  private double[] pairContribution = new double[0];
  private int[] pairQuery = new int[0];
  private int[] pairLibrary = new int[0];
  private int[] pairOrder = new int[0];
  private int[] pairOrderScratch = new int[0];
  private boolean[] usedQuery = new boolean[0];
  private boolean[] usedLibrary = new boolean[0];
  // matched pairs, sorted by library m/z for the ratio term
  private int[] matchedQuery = new int[0];
  private int[] matchedLibrary = new int[0];

  /**
   * Creates a scorer with the default peak weights.
   *
   * @param nominal true to sum peaks to integer m/z and compute the composite score
   */
  GcEiScorer(final boolean nominal) {
    this(nominal, MZ_POWER, INTENSITY_POWER);
  }

  /**
   * Creates a scorer with custom peak weights {@code m^a × I^b}.
   *
   * @param nominal        true to sum peaks to integer m/z and compute the composite score
   * @param mzPower        the m/z exponent a
   * @param intensityPower the intensity exponent b
   */
  GcEiScorer(final boolean nominal, final double mzPower, final double intensityPower) {
    this.nominal = nominal;
    this.mzPower = mzPower;
    this.intensityPower = intensityPower;
  }

  boolean isNominal() {
    return nominal;
  }

  /**
   * A prepared spectrum (query or library): the peaks in ascending m/z with their intensities and
   * weights, the norm and the sum of the weights.
   */
  static final class Side {

    double[] mz = new double[0];
    float[] intensity = new float[0];
    double[] weight = new double[0];
    int n;
    double norm;
    double total;

    private void ensure(final int capacity) {
      if (mz.length < capacity) {
        final int size = Math.max(capacity, mz.length * 2);
        mz = new double[size];
        intensity = new float[size];
        weight = new double[size];
      }
    }

    /**
     * @return a copy of the peaks: [0] m/z, [1] intensity
     */
    double[][] peaks() {
      final double[][] peaks = new double[2][n];
      for (int i = 0; i < n; i++) {
        peaks[0][i] = mz[i];
        peaks[1][i] = intensity[i];
      }
      return peaks;
    }
  }

  /**
   * A prepared query spectrum with the m/z tolerance window at each peak.
   */
  static final class PreparedQuery {

    final Side side = new Side();
    double[] window = new double[0];
    /**
     * True if both spectra have integer m/z and all windows are below 1 Da. Then only equal masses
     * pair, and a simple merge finds all pairs.
     */
    boolean integerMerge;
  }

  /**
   * Prepares a query spectrum.
   *
   * @param mz        m/z values, any order
   * @param intensity intensities
   * @param n         number of peaks to read
   * @param minMz     lower m/z bound (scan start), 0 for none
   * @param tolerance m/z tolerance
   * @param query     receives the prepared query
   */
  void prepareQuery(final double[] mz, final double[] intensity, final int n, final double minMz,
      @NotNull final Tolerance tolerance, @NotNull final PreparedQuery query) {
    prepare(mz, intensity, n, minMz, query.side);
    final Side side = query.side;
    if (query.window.length < side.n) {
      query.window = new double[Math.max(side.n, query.window.length * 2)];
    }
    boolean narrow = true;
    for (int i = 0; i < side.n; i++) {
      final double t = tolerance.window(side.mz[i]);
      query.window[i] = t;
      if (!(t >= 0 && t < 1d)) {
        narrow = false;
      }
    }
    query.integerMerge = nominal && narrow;
  }

  /**
   * Prepares a spectrum. At nominal mass, sums the peaks to integer m/z. Then removes peaks below
   * {@code minMz} and computes the weights. Peaks without a positive intensity get weight 0, or are
   * dropped at nominal mass.
   *
   * @param mz        m/z values, any order
   * @param intensity intensities
   * @param n         number of peaks to read
   * @param minMz     lower m/z bound (scan start), 0 for none
   * @param side      receives the prepared spectrum
   */
  void prepare(final double[] mz, final double[] intensity, final int n, final double minMz,
      @NotNull final Side side) {
    side.ensure(n);
    int count = 0;
    if (nominal) {
      count = nominalSums(mz, intensity, n);
      for (int i = 0; i < count; i++) {
        // continue with the integer sums
        side.mz[i] = sumMz[i];
        side.intensity[i] = sumIntensity[i];
      }
    } else {
      // high resolution: sort by m/z, since the ratio term and the matched signals read the
      // library in m/z order
      final boolean ascending = isAscending(mz, n);
      if (ascending) {
        for (int i = 0; i < n; i++) {
          side.mz[i] = mz[i];
          side.intensity[i] = (float) intensity[i];
        }
      } else {
        ensureSortKeys(n);
        final Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
          order[i] = i;
        }
        Arrays.sort(order, (a, b) -> Double.compare(mz[a], mz[b]));
        for (int i = 0; i < n; i++) {
          side.mz[i] = mz[order[i]];
          side.intensity[i] = (float) intensity[order[i]];
        }
      }
      count = n;
    }
    final boolean bounded = minMz > 0 || Double.isNaN(minMz);
    int kept = 0;
    double sumSquares = 0;
    double total = 0;
    for (int i = 0; i < count; i++) {
      final double peakMz = side.mz[i];
      if (bounded && !(peakMz >= minMz)) {
        continue;
      }
      // high resolution keeps peaks without positive intensity, with weight 0
      final double w = weight(peakMz, side.intensity[i]);
      side.mz[kept] = peakMz;
      side.intensity[kept] = side.intensity[i];
      side.weight[kept] = w;
      sumSquares += w * w;
      total += w;
      kept++;
    }
    side.n = kept;
    side.norm = Math.sqrt(sumSquares);
    side.total = total;
  }

  private static boolean isAscending(final double[] mz, final int n) {
    for (int i = 1; i < n; i++) {
      if (!(mz[i - 1] <= mz[i])) {
        return false;
      }
    }
    return true;
  }

  private double weight(final double mz, final float intensity) {
    // a negative or NaN intensity weighs nothing
    final double i = intensity > 0f ? intensity : 0d;
    final double mp = mzPower == 0d ? 1d : (mzPower == 1d ? mz : Math.pow(mz, mzPower));
    final double ip = intensityPower == 1d ? i : Math.pow(i, intensityPower);
    return mp * ip;
  }

  private void ensureSortKeys(final int n) {
    if (sortKeys.length < n) {
      final int size = Math.max(n, sortKeys.length * 2);
      sortKeys = new long[size];
      sumMz = new double[size];
      sumIntensity = new float[size];
    }
  }

  /**
   * Sums peaks to integer m/z. Each m/z is rounded to the nearest integer, and the intensities at
   * the same integer are summed in input order. Peaks without a positive integer m/z or a positive
   * intensity are dropped. Writes the sums in ascending m/z to {@link #sumMz} and
   * {@link #sumIntensity}.
   *
   * @param mz        m/z values, any order
   * @param intensity intensities
   * @param n         number of peaks to read
   * @return the number of integer m/z values
   */
  int nominalSums(final double[] mz, final double[] intensity, final int n) {
    ensureSortKeys(n);
    // key: integer m/z in the high bits, input position in the low 24 bits (stable order)
    int count = 0;
    boolean sorted = true;
    long previous = Long.MIN_VALUE;
    for (int i = 0; i < n; i++) {
      final float value = (float) intensity[i];
      final double rounded = Math.round(mz[i]);
      if (!(rounded > 0 && value > 0f) || !Double.isFinite(mz[i])) {
        continue;
      }
      final long key = (((long) rounded) << 24) | i;
      if (key < previous) {
        sorted = false;
      }
      previous = key;
      sortKeys[count++] = key;
    }
    if (!sorted) {
      Arrays.sort(sortKeys, 0, count);
    }
    int out = -1;
    double sum = 0;
    long current = Long.MIN_VALUE;
    for (int k = 0; k < count; k++) {
      final long key = sortKeys[k];
      final long integer = key >>> 24;
      final float value = (float) intensity[(int) (key & 0xFFFFFF)];
      if (integer == current) {
        sum += value;
      } else {
        if (out >= 0) {
          sumIntensity[out] = (float) sum;
        }
        out++;
        current = integer;
        sumMz[out] = integer;
        sum = value;
      }
    }
    if (out >= 0) {
      sumIntensity[out] = (float) sum;
    }
    return out + 1;
  }

  double[] nominalSumMz() {
    return sumMz;
  }

  float[] nominalSumIntensity() {
    return sumIntensity;
  }

  /**
   * @return the prepared library spectrum of the last {@link #score} call
   */
  Side library() {
    return library;
  }

  /**
   * Scores one library spectrum against the prepared query.
   *
   * @param query     prepared by {@link #prepareQuery}
   * @param mz        library m/z values
   * @param intensity library intensities
   * @param n         number of library peaks
   * @param minMz     lower m/z bound of the query
   * @param pairs     whether to keep the matched pairs for {@link #matchedPairs()}
   * @return the score
   */
  @NotNull
  GcEiScore score(@NotNull final PreparedQuery query, final double[] mz, final double[] intensity,
      final int n, final double minMz, final boolean pairs) {
    prepare(mz, intensity, n, minMz, library);
    return score(query, pairs);
  }

  private int nMatched;

  /**
   * Returns the matched peaks of the last score.
   *
   * @return [0] query and [1] library peak indices in the prepared spectra, sorted by library m/z
   */
  int[][] matchedPairs() {
    return new int[][]{Arrays.copyOf(matchedQuery, nMatched),
        Arrays.copyOf(matchedLibrary, nMatched)};
  }

  @NotNull
  private GcEiScore score(@NotNull final PreparedQuery prepared, final boolean keepPairs) {
    final Side query = prepared.side;
    final Side lib = library;
    nMatched = 0;
    if (query.norm == 0d || lib.norm == 0d) {
      return GcEiScore.unmatched(lib.n, nominal);
    }
    ensureMatched(Math.min(query.n, lib.n));
    double dot = 0, matchedQ = 0, matchedL = 0, matchedQSq = 0;
    int n = 0;
    if (prepared.integerMerge) {
      // integer m/z and windows below 1 Da: only equal masses pair, so the greedy alignment takes
      // every pair. A merge finds them in m/z order.
      int j = 0;
      for (int i = 0; i < query.n && j < lib.n; i++) {
        final double a = query.mz[i];
        while (j < lib.n && lib.mz[j] < a) {
          j++;
        }
        if (j < lib.n && lib.mz[j] == a) {
          final double wq = query.weight[i];
          final double wl = lib.weight[j];
          dot += wq * wl;
          matchedQ += wq;
          matchedL += wl;
          matchedQSq += wq * wq;
          matchedQuery[n] = i;
          matchedLibrary[n] = j;
          n++;
          j++;
        }
      }
    } else {
      final int pairCount = collectPairs(prepared);
      sortPairs(pairCount);
      ensureUsed(query.n, lib.n);
      for (int k = 0; k < pairCount; k++) {
        final int p = pairOrder[k];
        final int i = pairQuery[p];
        final int j = pairLibrary[p];
        if (usedQuery[i] || usedLibrary[j]) {
          continue;
        }
        usedQuery[i] = true;
        usedLibrary[j] = true;
        dot += pairContribution[p];
        final double wq = query.weight[i];
        matchedQ += wq;
        matchedL += lib.weight[j];
        matchedQSq += wq * wq;
        matchedQuery[n] = i;
        matchedLibrary[n] = j;
        n++;
      }
      sortMatchedByLibraryMz(n);
    }
    nMatched = n;

    final double cosine = dot / (query.norm * lib.norm);
    final float score = (float) cosine;
    final double normQMatched = Math.sqrt(matchedQSq);
    final double reverse = normQMatched > 0 ? dot / (normQMatched * lib.norm) : 0d;
    final float composite;
    final float reverseComposite;
    if (nominal) {
      final double dotTerm = cosine * cosine;
      final double reverseTerm = reverse * reverse;
      if (n < 2) {
        composite = (float) dotTerm;
        reverseComposite = (float) reverseTerm;
      } else {
        final double ratio = compositeRatio(query, lib, n);
        final double nq = query.n;
        composite = (float) ((nq * dotTerm + n * ratio) / (nq + n));
        reverseComposite = (float) ((reverseTerm + ratio) / 2d);
      }
    } else {
      composite = score;
      reverseComposite = (float) reverse;
    }
    return new GcEiScore(score, n, (float) (matchedQ / query.total),
        (float) (matchedL / lib.total), (float) reverse, composite, reverseComposite, lib.n,
        nominal);
  }

  /**
   * Computes the ratio term of the Stein & Scott composite score. For each two neighboring matched
   * peaks (in library m/z order), r is the weight ratio in the library divided by the weight ratio
   * in the query. The term is the mean of min(r, 1/r).
   *
   * @param query the prepared query
   * @param lib   the prepared library spectrum
   * @param n     number of matched pairs
   * @return the ratio term in (0, 1], or 1 if no neighboring peaks have positive weights
   */
  private double compositeRatio(final Side query, final Side lib, final int n) {
    double sum = 0;
    int pairs = 0;
    for (int k = 1; k < n; k++) {
      final double prevQ = query.weight[matchedQuery[k - 1]];
      final double curQ = query.weight[matchedQuery[k]];
      final double prevL = lib.weight[matchedLibrary[k - 1]];
      final double curL = lib.weight[matchedLibrary[k]];
      if (prevQ <= 0 || curQ <= 0 || prevL <= 0 || curL <= 0) {
        continue;
      }
      final double base = (curL / prevL) / (curQ / prevQ);
      sum += Math.min(base, 1d / base);
      pairs++;
    }
    return pairs == 0 ? 1d : sum / pairs;
  }

  /**
   * Collects all peak pairs within the tolerance window of the query peak. Pairs are ordered by
   * query peak, then by library peak, both in ascending m/z.
   *
   * @param prepared the prepared query
   * @return the number of pairs
   */
  private int collectPairs(final PreparedQuery prepared) {
    final Side query = prepared.side;
    final Side lib = library;
    int count = 0;
    int start = 0;
    double previousLow = Double.NEGATIVE_INFINITY;
    for (int i = 0; i < query.n; i++) {
      final double a = query.mz[i];
      final double t = prepared.window[i];
      if (Double.isNaN(a) || Double.isNaN(t) || t < 0) {
        continue;
      }
      // the bounds, with a margin for rounding, only limit which library peaks are tested. The
      // library is sorted, so the search resumes at the last start unless the bound decreased.
      final double margin = 1e-9 * (Math.abs(a) + t);
      final double low = a - t - margin;
      if (low < previousLow) {
        start = 0;
      }
      previousLow = low;
      while (start < lib.n && lib.mz[start] < low) {
        start++;
      }
      for (int j = start; j < lib.n; j++) {
        final double b = lib.mz[j];
        if (b > a + t + margin) {
          break;
        }
        if (Math.abs(a - b) <= t) {
          ensurePairs(count + 1);
          pairContribution[count] = query.weight[i] * lib.weight[j];
          pairQuery[count] = i;
          pairLibrary[count] = j;
          count++;
        }
      }
    }
    return count;
  }

  /**
   * Sorts the pairs by contribution (weight product), largest first and NaN last. The sort is
   * stable.
   *
   * @param count number of pairs
   */
  private void sortPairs(final int count) {
    if (pairOrder.length < count) {
      pairOrder = new int[Math.max(count, pairOrder.length * 2)];
      pairOrderScratch = new int[pairOrder.length];
    }
    for (int k = 0; k < count; k++) {
      pairOrder[k] = k;
    }
    mergeSort(pairOrder, pairOrderScratch, 0, count);
  }

  private void mergeSort(final int[] a, final int[] tmp, final int from, final int to) {
    if (to - from < 16) {
      // insertion sort, stable
      for (int i = from + 1; i < to; i++) {
        final int v = a[i];
        int j = i - 1;
        while (j >= from && before(v, a[j])) {
          a[j + 1] = a[j];
          j--;
        }
        a[j + 1] = v;
      }
      return;
    }
    final int mid = (from + to) >>> 1;
    mergeSort(a, tmp, from, mid);
    mergeSort(a, tmp, mid, to);
    int i = from, j = mid, k = from;
    while (i < mid && j < to) {
      // take the right one only when strictly before: stable
      if (before(a[j], a[i])) {
        tmp[k++] = a[j++];
      } else {
        tmp[k++] = a[i++];
      }
    }
    while (i < mid) {
      tmp[k++] = a[i++];
    }
    while (j < to) {
      tmp[k++] = a[j++];
    }
    System.arraycopy(tmp, from, a, from, to - from);
  }

  /**
   * Checks if pair x sorts strictly before pair y: larger contribution first, NaN last.
   *
   * @param x index of the first pair
   * @param y index of the second pair
   * @return true if x sorts before y
   */
  private boolean before(final int x, final int y) {
    final double cx = pairContribution[x];
    final double cy = pairContribution[y];
    final boolean nx = Double.isNaN(cx);
    final boolean ny = Double.isNaN(cy);
    if (nx || ny) {
      return !nx && ny;
    }
    return cx > cy;
  }

  private void sortMatchedByLibraryMz(final int n) {
    // insertion sort by library position = library m/z order (stable for equal m/z)
    for (int i = 1; i < n; i++) {
      final int q = matchedQuery[i];
      final int l = matchedLibrary[i];
      int j = i - 1;
      while (j >= 0 && library.mz[matchedLibrary[j]] > library.mz[l]) {
        matchedQuery[j + 1] = matchedQuery[j];
        matchedLibrary[j + 1] = matchedLibrary[j];
        j--;
      }
      matchedQuery[j + 1] = q;
      matchedLibrary[j + 1] = l;
    }
  }

  private void ensurePairs(final int count) {
    if (pairContribution.length < count) {
      final int size = Math.max(count, Math.max(64, pairContribution.length * 2));
      pairContribution = Arrays.copyOf(pairContribution, size);
      pairQuery = Arrays.copyOf(pairQuery, size);
      pairLibrary = Arrays.copyOf(pairLibrary, size);
    }
  }

  private void ensureUsed(final int nq, final int nl) {
    if (usedQuery.length < nq) {
      usedQuery = new boolean[Math.max(nq, usedQuery.length * 2)];
    } else {
      Arrays.fill(usedQuery, 0, nq, false);
    }
    if (usedLibrary.length < nl) {
      usedLibrary = new boolean[Math.max(nl, usedLibrary.length * 2)];
    } else {
      Arrays.fill(usedLibrary, 0, nl, false);
    }
  }

  private void ensureMatched(final int n) {
    if (matchedQuery.length < n) {
      final int size = Math.max(n, matchedQuery.length * 2);
      matchedQuery = new int[size];
      matchedLibrary = new int[size];
    }
  }

  /**
   * An m/z tolerance that returns the window half-width at an m/z.
   */
  @FunctionalInterface
  interface Tolerance {

    double window(double mz);
  }
}
