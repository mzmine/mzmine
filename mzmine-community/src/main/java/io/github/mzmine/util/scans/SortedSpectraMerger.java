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
import io.github.mzmine.util.scans.SpectraMerging.IntensityMergingType;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.NotNull;

/**
 * Fast intensity-weighted merge of a few mass lists sorted by ascending m/z. Yields the same result
 * as {@link SpectraMerging#calculatedMergedMzsAndIntensities} with
 * {@link SpectraMerging#DEFAULT_CENTER_FUNCTION} for every {@link IntensityMergingType}, and falls
 * back to it for other input.
 * <p>
 * Why two paths: the general merger radix-sorts all peaks and builds a range tree, a fixed cost
 * that dominates for few, small spectra. This class instead merges the already sorted lists
 * directly, about 5-10x faster for 2-5 lists of 50-400 peaks. Its next-peak search scans all
 * lists, so the cost grows with peaks times spectra, which is why it is limited to
 * {@link #MAX_SPECTRA} spectra (e.g., not for merging many mobility scans). It also falls back
 * for unsupported settings (only the default center, no noise levels), unsorted or
 * non-positive/non-finite input, and dense chains of more than 128 overlapping peaks, which the
 * recursive grouping would handle poorly. Memory use is similar for both paths.
 */
final class SortedSpectraMerger {

  /**
   * Cutoff measured with SpectraMergingBenchmarkTest#benchmarkFastPathCrossover; at 16 spectra the
   * fast path was still about 3x faster on dense MS1 scans and 3-7x on synthetic spectra.
   * The fast path stayed faster for sparse and dense spectra, but its gain shrinks with the number
   * of spectra: about 10-25x for 2, 3-7x for 16 and 1.4-4x for 64 synthetic spectra. Dense spectra
   * gain least, because long chains of overlapping peaks cost more in the recursive grouping. The
   * actual loss is a chain of more than 128 peaks: it falls back to the general merger after the
   * fast merge already ran, about 1.5x slower than the general merger alone. In dense MS1 scans
   * this happened from 24 spectra on.
   */
  static final int MAX_SPECTRA = 16;

  private SortedSpectraMerger() {
  }

  /**
   * Callers limit the input to {@link #MAX_SPECTRA} spectra, this method does not check it.
   *
   * @param scans                input mass lists in source order
   * @param tol                  peak grouping tolerance
   * @param intensityMergingType how the intensities of a group are combined
   * @param minimumSupport       minimum number of distinct sources contributing to a peak
   * @return the merged m/z and intensity arrays, in ascending group order
   */
  static double @NotNull [][] merge(final @NotNull List<? extends MassSpectrum> scans,
      final @NotNull MZTolerance tol, final @NotNull IntensityMergingType intensityMergingType,
      final int minimumSupport) {
    final int count = scans.size();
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
        return mergeWithGeneralMerger(scans, tol, intensityMergingType, minimumSupport);
      }
    }
    final double[][] out = {new double[total], new double[total]};
    final int[] strongestPeakOfSpectrum = new int[count];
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
        return mergeWithGeneralMerger(scans, tol, intensityMergingType, minimumSupport);
      }
      written = mergeOverlapChain(mz, intensity, source, strongestPeakOfSpectrum, first, end, tol,
          intensityMergingType, minimumSupport, out, written);
    }
    return new double[][]{Arrays.copyOf(out[0], written), Arrays.copyOf(out[1], written)};
  }

  /**
   * The general merger processes peaks by descending intensity, and higher m/z first on ties.
   *
   * @param mz        sorted peak masses
   * @param intensity corresponding intensities
   * @param a         candidate index
   * @param b         incumbent index
   * @return whether the general merger processes peak a before peak b
   */
  private static boolean isMoreIntense(final double @NotNull [] mz,
      final double @NotNull [] intensity, final int a, final int b) {
    return intensity[a] > intensity[b] || intensity[a] == intensity[b] && mz[a] > mz[b];
  }

  /**
   * Merges a chain of overlapping peaks like the general merger: the most intense peak owns its
   * closed tolerance interval and becomes one merged peak, the remaining sides of the chain are
   * merged independently.
   *
   * @param mz                      sorted peak masses
   * @param intensity               corresponding intensities
   * @param source                  spectrum index for each peak
   * @param strongestPeakOfSpectrum scratch space for the most intense peak of each spectrum
   * @param first                   inclusive first peak
   * @param end                     exclusive last peak
   * @param tol                     peak grouping tolerance
   * @param intensityMergingType    how the intensities of a group are combined
   * @param minimumSupport          required number of contributing spectra
   * @param out                     merged peaks in ascending group order
   * @param written                 next output index
   * @return next output index after this chain
   */
  private static int mergeOverlapChain(final double @NotNull [] mz,
      final double @NotNull [] intensity, final int @NotNull [] source,
      final int @NotNull [] strongestPeakOfSpectrum, final int first, final int end,
      final @NotNull MZTolerance tol, final @NotNull IntensityMergingType intensityMergingType,
      final int minimumSupport, final double @NotNull [][] out, int written) {
    if (first == end) {
      return written;
    }
    if (end == first + 1) {
      if (minimumSupport <= 1) {
        // mz * I / I can differ from mz in the last bit; kept to match the general merger exactly.
        out[0][written] = mz[first] * intensity[first] / intensity[first];
        // sum, maximum and average of a single peak are its intensity
        out[1][written++] = intensity[first];
      }
      return written;
    }
    int mostIntensePeak = first;
    for (int i = first + 1; i < end; i++) {
      if (isMoreIntense(mz, intensity, i, mostIntensePeak)) {
        mostIntensePeak = i;
      }
    }
    final double delta = tol.getMzToleranceForMass(mz[mostIntensePeak]);
    int left = mostIntensePeak;
    int right = mostIntensePeak + 1;
    while (left > first && mz[left - 1] >= mz[mostIntensePeak] - delta) {
      left--;
    }
    while (right < end && mz[right] <= mz[mostIntensePeak] + delta) {
      right++;
    }
    written = mergeOverlapChain(mz, intensity, source, strongestPeakOfSpectrum, first, left, tol,
        intensityMergingType, minimumSupport, out, written);
    Arrays.fill(strongestPeakOfSpectrum, -1);
    for (int i = left; i < right; i++) {
      final int old = strongestPeakOfSpectrum[source[i]];
      if (old < 0 || isMoreIntense(mz, intensity, i, old)) {
        strongestPeakOfSpectrum[source[i]] = i;
      }
    }
    int support = 0;
    double maximum = 0;
    // Match DoubleStream.sum and the weighted center in the general merger, in source order.
    double sum = 0;
    double compensation = 0;
    for (final int peak : strongestPeakOfSpectrum) {
      if (peak < 0) {
        continue;
      }
      support++;
      maximum = Math.max(maximum, intensity[peak]);
      final double corrected = intensity[peak] - compensation;
      final double next = sum + corrected;
      compensation = (next - sum) - corrected;
      sum = next;
    }
    if (support >= minimumSupport) {
      sum -= compensation;
      // the center is weighted by intensity for every merging type
      double center = 0;
      for (final int peak : strongestPeakOfSpectrum) {
        if (peak >= 0) {
          center += mz[peak] * intensity[peak] / sum;
        }
      }
      out[0][written] = center;
      // DoubleStream.average divides the same compensated sum by the count
      out[1][written++] = switch (intensityMergingType) {
        case SUMMED -> sum;
        case MAXIMUM -> maximum;
        case AVERAGE -> sum / support;
      };
    }
    return mergeOverlapChain(mz, intensity, source, strongestPeakOfSpectrum, right, end, tol,
        intensityMergingType, minimumSupport, out, written);
  }

  /**
   * @param scans                original mass lists in source order
   * @param tol                  peak grouping tolerance
   * @param intensityMergingType how the intensities of a group are combined
   * @param minimumSupport       required number of contributing spectra
   * @return the spectrum merged by the general merger with the default center function
   */
  private static double @NotNull [][] mergeWithGeneralMerger(
      final @NotNull List<? extends MassSpectrum> scans, final @NotNull MZTolerance tol,
      final @NotNull IntensityMergingType intensityMergingType, final int minimumSupport) {
    return SpectraMerging.calculatedMergedMzsAndIntensitiesGeneral(scans, tol,
        intensityMergingType, SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null, minimumSupport);
  }
}
