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

package io.github.mzmine.modules.tools.tools_autoparam.estimation.domain;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.ParseException;
import java.util.Locale;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * @param pattern a {@link DecimalFormat} pattern for the meaningful precision of the values, used
 *                to round estimates and optimizer candidates, see {@link #round(Double)}. Null keeps
 *                every digit. Values are always shown exactly, so a rounded value is shown as it is
 *                applied.
 */
public record DoubleSearchDomain(double lowerBound, double upperBound,
                                 @NotNull SearchScale searchScale,
                                 @Nullable String pattern) implements SearchDomain<Double> {

  /**
   * Relative precision for intensities, e.g., 2345.67 becomes 2.3E3.
   */
  public static final String INTENSITY_PATTERN = "0.0E0";
  /**
   * Retention times in minutes are rounded to 0.001 min (0.06 s).
   */
  public static final String RT_MINUTES_PATTERN = "0.000";

  public DoubleSearchDomain {
    if (!Double.isFinite(lowerBound) || !Double.isFinite(upperBound) || lowerBound > upperBound || (
        searchScale == SearchScale.LOGARITHMIC && lowerBound <= 0d)) {
      throw new IllegalArgumentException(
          "Invalid search bounds: " + lowerBound + " .. " + upperBound);
    }
    if (pattern != null) {
      // fails fast on an invalid pattern
      new DecimalFormat(pattern);
    }
  }

  /**
   * A domain without a pattern, its values keep every digit.
   */
  public DoubleSearchDomain(double lowerBound, double upperBound,
      @NotNull SearchScale searchScale) {
    this(lowerBound, upperBound, searchScale, null);
  }

  @Override
  public double lower() {
    return lowerBound;
  }

  @Override
  public double upper() {
    return upperBound;
  }

  @Override
  public double encode(@NotNull Double value) {
    return value;
  }

  @Override
  public @NotNull Double decode(double value) {
    return value;
  }

  /**
   * @return the value rounded to the pattern, the value itself without a pattern or if it would be
   * rounded to zero
   */
  @Override
  public @NotNull Double round(@NotNull Double value) {
    return pattern == null ? value : round(value, pattern);
  }

  /**
   * decision: a new format per call, as DecimalFormat is not thread safe and the optimizer evaluates
   * in parallel. Fixed symbols, so estimates do not depend on the locale.
   *
   * @param value   the value to round
   * @param pattern a {@link DecimalFormat} pattern
   * @return the value rounded to the pattern, the value itself if it would be rounded to zero
   */
  public static double round(final double value, @NotNull final String pattern) {
    if (!Double.isFinite(value)) {
      return value;
    }
    final DecimalFormat format = new DecimalFormat(pattern,
        DecimalFormatSymbols.getInstance(Locale.ROOT));
    try {
      final double rounded = format.parse(format.format(value)).doubleValue();
      // decision: a small estimate, e.g., an FWHM of 0.0004 min, never becomes 0
      return rounded == 0d && value != 0d ? value : rounded;
    } catch (ParseException e) {
      return value;
    }
  }
}
