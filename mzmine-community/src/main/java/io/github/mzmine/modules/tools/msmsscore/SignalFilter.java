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

package io.github.mzmine.modules.tools.msmsscore;

import io.github.mzmine.modules.tools.isotopeprediction.IsotopePatternCalculator;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import org.jetbrains.annotations.NotNull;

/**
 * Precursor exclusion, fraction of the eligible base peak needed for a formula search, and isotope
 * filtering.
 */
public record SignalFilter(@NotNull MZTolerance precursorTolerance, double minRelativeIntensity,
                           double minLoss, boolean skipCarbonIsotopes) {

  public SignalFilter {
    if (!(minRelativeIntensity >= 0 && minRelativeIntensity <= 1) || !(minLoss >= 0)) {
      throw new IllegalArgumentException("Invalid relative intensity or minimum loss");
    }
  }

  /**
   * @param mzs observed peak masses
   * @param intensities observed peak intensities in the same order
   * @param index peak to check
   * @param precursorMz precursor m/z to exclude
   * @param preExplained whether a rule already explains this peak
   * @param tolerance mass tolerance for isotope detection
   * @return whether the peak contributes to the total intensity being scored
   */
  public boolean includesPeak(final double @NotNull [] mzs, final double @NotNull [] intensities,
      final int index, final double precursorMz, final boolean preExplained,
      final @NotNull MZTolerance tolerance) {
    if (precursorTolerance.checkWithinTolerance(mzs[index], precursorMz)) {
      return false;
    }
    return preExplained || (precursorMz - mzs[index] >= minLoss
        && (!skipCarbonIsotopes || !isIsotope(mzs, intensities, index, tolerance)));
  }

  /**
   * Checks whether the peak could be the carbon-13 isotope of a more intense peak.
   *
   * @param mzs         observed m/z values for the spectrum
   * @param intensities observed intensities paired with {@code mzs} by index
   * @param index       index of the possible isotope peak
   * @param tolerance   m/z tolerance around the expected monoisotopic peak position
   * @return true if a more intense peak lies one carbon-13 mass spacing below the indexed peak
   * within tolerance
   */
  private static boolean isIsotope(final double @NotNull [] mzs,
      final double @NotNull [] intensities, final int index, final @NotNull MZTolerance tolerance) {
    final double mono = mzs[index] - IsotopePatternCalculator.THIRTHEEN_C_DISTANCE;
    for (int i = 0; i < mzs.length; i++) {
      if (intensities[i] > intensities[index] && tolerance.checkWithinTolerance(mzs[i], mono)) {
        return true;
      }
    }
    return false;
  }
}
