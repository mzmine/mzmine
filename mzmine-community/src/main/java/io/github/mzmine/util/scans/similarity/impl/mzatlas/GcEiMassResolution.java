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

package io.github.mzmine.util.scans.similarity.impl.mzatlas;

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import java.util.Collection;
import org.jetbrains.annotations.NotNull;

/**
 * Mass resolution used to match GC-EI spectra: nominal mass (integer m/z) or high resolution.
 * {@link #AUTO} detects the resolution from the data with {@link #isHighResolution(Collection)}.
 */
public enum GcEiMassResolution implements UniqueIdSupplier {

  AUTO, NOMINAL, HIGH_RESOLUTION;

  /**
   * Minimum distance of m/z * 100 from the next integer to count a peak as high resolution.
   */
  private static final double HUNDREDTHS_NOISE = 0.01;

  /**
   * Checks if spectra are matched at high resolution. {@link #AUTO} checks the peaks of all
   * spectra together, as they come from the same data.
   *
   * @param spectra the GC-EI spectra of the data, only read for {@link #AUTO}
   * @return true for high resolution, false for nominal mass
   */
  public boolean isHighResolution(@NotNull final Collection<DataPoint[]> spectra) {
    return switch (this) {
      case NOMINAL -> false;
      case HIGH_RESOLUTION -> true;
      case AUTO -> looksHighResolution(spectra);
    };
  }

  /**
   * True if at least half of all peaks have m/z digits below 0.01. Nominal mass instruments report
   * integer or 0.1-step masses, high-resolution instruments exact masses such as 91.0542.
   * <p>
   * TODO use the mass analyzer from the raw data file metadata instead. The digits only show the
   *  precision of the written m/z: a quadrupole that writes four decimals counts as high
   *  resolution here.
   *
   * @param spectra the spectra whose peaks are pooled
   * @return true if the peaks look high resolution, false without peaks
   */
  public static boolean looksHighResolution(@NotNull final Collection<DataPoint[]> spectra) {
    long peaks = 0;
    long precise = 0;
    for (final DataPoint[] spectrum : spectra) {
      for (final DataPoint peak : spectrum) {
        final double hundredths = peak.getMZ() * 100;
        if (Math.abs(hundredths - Math.rint(hundredths)) > HUNDREDTHS_NOISE) {
          precise++;
        }
        peaks++;
      }
    }
    return peaks > 0 && precise * 2 >= peaks;
  }

  @Override
  public @NotNull String toString() {
    return switch (this) {
      case AUTO -> "Auto";
      case NOMINAL -> "Nominal mass";
      case HIGH_RESOLUTION -> "High resolution";
    };
  }

  @Override
  public @NotNull String getUniqueID() {
    return switch (this) {
      // stable id of saved parameters
      case AUTO -> "auto";
      case NOMINAL -> "nominal";
      case HIGH_RESOLUTION -> "high_resolution";
    };
  }
}
