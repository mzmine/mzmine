package io.github.mzmine.modules.tools.tools_autoparam.estimation.domain;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.ParseException;
import java.util.Locale;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * @param pattern a {@link DecimalFormat} pattern for the meaningful precision of the values, used
 *                to format and to round estimates, see {@link #round(Double)}. Null shows and keeps
 *                every digit.
 */
public record DoubleSearchDomain(double lowerBound, double upperBound,
                                 @NotNull SearchScale searchScale,
                                 @Nullable String pattern) implements SearchDomain<Double> {

  /**
   * Relative precision for intensities, e.g., 2345.67 becomes 2.3E3.
   */
  public static final String INTENSITY_PATTERN = "0.0E0";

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
   * A domain without a format, its values are shown and kept with every digit.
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

  @Override
  public @NotNull String format(@NotNull Double value) {
    final DecimalFormat format = createFormat();
    return format == null ? value.toString() : format.format(value);
  }

  /**
   * @return the value as {@link #format(Double)} shows it, the value itself without a pattern or if
   * it would be rounded to zero
   */
  @Override
  public @NotNull Double round(@NotNull Double value) {
    final DecimalFormat format = createFormat();
    if (format == null || !Double.isFinite(value)) {
      return value;
    }
    try {
      final double rounded = format.parse(format.format(value)).doubleValue();
      // decision: a small estimate, e.g., an FWHM of 0.0004 min, never becomes 0
      return rounded == 0d && value != 0d ? value : rounded;
    } catch (ParseException e) {
      return value;
    }
  }

  /**
   * decision: a new format per call, as DecimalFormat is not thread safe and the optimizer evaluates
   * in parallel. Fixed symbols, so estimates do not depend on the locale.
   *
   * @return the format of the pattern, null without a pattern
   */
  private @Nullable DecimalFormat createFormat() {
    return pattern == null ? null
        : new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.ROOT));
  }
}
