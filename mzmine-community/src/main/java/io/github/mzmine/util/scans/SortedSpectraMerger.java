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
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.NotNull;

/**
 * Fast summed, intensity-weighted merge of a few mass lists sorted by ascending m/z. Yields the
 * same result as {@link SpectraMerging#calculatedMergedMzsAndIntensities} with
 * {@link SpectraMerging.IntensityMergingType#SUMMED} and
 * {@link SpectraMerging#DEFAULT_CENTER_FUNCTION}, and falls back to it for other input.
 * <p>
 * Why two paths: the general merger radix-sorts all peaks and builds a range tree, a fixed cost
 * that dominates for few, small spectra. This class instead merges the already sorted lists
 * directly, about 5-10x faster for 2-5 lists of 50-400 peaks. Its next-peak search scans all
 * lists, so the cost grows with peaks times spectra, which is why it is limited to
 * {@link #MAX_SPECTRA} spectra (e.g., not for merging many mobility scans). It also falls back
 * for unsupported settings (only summed intensities, default center, no noise levels), unsorted
 * or non-positive/non-finite input, and dense chains of more than 128 overlapping peaks, which the
 * recursive grouping would handle poorly. Memory use is similar for both paths.
 */
final class SortedSpectraMerger {

  /**
   * More spectra favor the general merger over a linear search for the next peak.
   */
  static final int MAX_SPECTRA = 8;

  private SortedSpectraMerger() {
  }

  /**
   * @param scans input mass lists in source order
   * @param tol peak grouping tolerance
   * @param minimumSupport minimum number of distinct sources contributing to a peak
   * @return the merged m/z and intensity arrays, in ascending group order
   */
  static double @NotNull [][] merge(final @NotNull List<? extends MassSpectrum> scans,
      final @NotNull MZTolerance tol, final int minimumSupport) {
    final int count = scans.size();
    if (count > MAX_SPECTRA) {
      return reference(scans, tol, minimumSupport);
    }
    final double[][] masses = new double[count][];
    final double[][] signals = new double[count][];
    final int[] lengths = new int[count];
    int total = 0;
    for (int s = 0; s < count; s++) {
      final MassSpectrum scan = scans.get(s);
      final int length = scan.getNumberOfDataPoints();
      lengths[s] = length;
      total += length;
      masses[s] = scan.getMzValues(new double[length]);
      signals[s] = scan.getIntensityValues(new double[length]);
    }
    final double[] mz = new double[total];
    final double[] intensity = new double[total];
    final int[] source = new int[total];
    final int[] position = new int[count];
    final double largestSafeIntensity = Double.MAX_VALUE / Math.max(1, count);
    for (int p = 0; p < total; p++) {
      int next = -1;
      for (int s = 0; s < count; s++) {
        if (position[s] < lengths[s]
            && (next < 0 || masses[s][position[s]] < masses[next][position[next]])) {
          next = s;
        }
      }
      source[p] = next;
      mz[p] = masses[next][position[next]];
      intensity[p] = signals[next][position[next]++];
      if (!(intensity[p] > 0) || !Double.isFinite(intensity[p]) || !(mz[p] > 0)
          || intensity[p] > largestSafeIntensity
          || !Double.isFinite(mz[p] * intensity[p]) || (p > 0 && mz[p] < mz[p - 1])) {
        return reference(scans, tol, minimumSupport);
      }
    }
    final double[][] out = {new double[total], new double[total]};
    final int[] kept = new int[count];
    int written = 0;
    for (int first = 0, end; first < total; first = end) {
      end = first + 1;
      double upper = mz[first] + tol.getMzToleranceForMass(mz[first]);
      while (end < total && mz[end] - tol.getMzToleranceForMass(mz[end]) <= upper) {
        upper = Math.max(upper, mz[end] + tol.getMzToleranceForMass(mz[end]));
        end++;
      }
      // A dense chain can be processed by the general merger without deep recursion.
      if (end - first > 128) {
        return reference(scans, tol, minimumSupport);
      }
      written = emit(mz, intensity, source, kept, first, end, tol, minimumSupport, out, written);
    }
    return new double[][]{Arrays.copyOf(out[0], written), Arrays.copyOf(out[1], written)};
  }

  /**
   * @param mz sorted peak masses
   * @param intensity corresponding intensities
   * @param a candidate index
   * @param b incumbent index
   * @return whether the reference intensity ordering puts a before b
   */
  private static boolean stronger(final double @NotNull [] mz, final double @NotNull [] intensity,
      final int a, final int b) {
    return intensity[a] > intensity[b] || intensity[a] == intensity[b] && mz[a] > mz[b];
  }

  /**
   * The strongest peak owns its closed tolerance interval. The remaining sides are independent.
   *
   * @param mz sorted peak masses
   * @param intensity corresponding intensities
   * @param source spectrum index for each peak
   * @param kept scratch space for the strongest peak per spectrum
   * @param first inclusive first peak
   * @param end exclusive last peak
   * @param tol peak grouping tolerance
   * @param minimumSupport required number of contributing spectra
   * @param out merged peaks in ascending group order
   * @param written next output index
   * @return next output index after this interval
   */
  private static int emit(final double @NotNull [] mz, final double @NotNull [] intensity,
      final int @NotNull [] source, final int @NotNull [] kept, final int first, final int end,
      final @NotNull MZTolerance tol, final int minimumSupport, final double @NotNull [][] out,
      int written) {
    if (first == end) {
      return written;
    }
    if (end == first + 1) {
      if (minimumSupport <= 1) {
        // mz * I / I can differ from mz in the last bit; kept to match the reference exactly.
        out[0][written] = mz[first] * intensity[first] / intensity[first];
        out[1][written++] = intensity[first];
      }
      return written;
    }
    int anchor = first;
    for (int i = first + 1; i < end; i++) {
      if (stronger(mz, intensity, i, anchor)) {
        anchor = i;
      }
    }
    final double delta = tol.getMzToleranceForMass(mz[anchor]);
    int left = anchor;
    int right = anchor + 1;
    while (left > first && mz[left - 1] >= mz[anchor] - delta) {
      left--;
    }
    while (right < end && mz[right] <= mz[anchor] + delta) {
      right++;
    }
    written = emit(mz, intensity, source, kept, first, left, tol, minimumSupport, out, written);
    Arrays.fill(kept, -1);
    for (int i = left; i < right; i++) {
      final int old = kept[source[i]];
      if (old < 0 || stronger(mz, intensity, i, old)) {
        kept[source[i]] = i;
      }
    }
    int support = 0;
    // Match DoubleStream.sum and the weighted center in the general merger, in source order.
    double sum = 0;
    double compensation = 0;
    for (final int peak : kept) {
      if (peak < 0) {
        continue;
      }
      support++;
      final double corrected = intensity[peak] - compensation;
      final double next = sum + corrected;
      compensation = (next - sum) - corrected;
      sum = next;
    }
    if (support >= minimumSupport) {
      sum -= compensation;
      double center = 0;
      for (final int peak : kept) {
        if (peak >= 0) {
          center += mz[peak] * intensity[peak] / sum;
        }
      }
      out[0][written] = center;
      out[1][written++] = sum;
    }
    return emit(mz, intensity, source, kept, right, end, tol, minimumSupport, out, written);
  }

  /**
   * @param scans original mass lists in source order
   * @param tol peak grouping tolerance
   * @param minimumSupport required number of contributing spectra
   * @return the standard summed, intensity-weighted spectrum
   */
  private static double @NotNull [][] reference(final @NotNull List<? extends MassSpectrum> scans,
      final @NotNull MZTolerance tol, final int minimumSupport) {
    return SpectraMerging.calculatedMergedMzsAndIntensitiesGeneral(scans, tol,
        SpectraMerging.IntensityMergingType.SUMMED, SpectraMerging.DEFAULT_CENTER_FUNCTION,
        null, null, minimumSupport);
  }
}
