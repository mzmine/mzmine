/*
 * Copyright (c) 2004-2026 The mzmine Development Team
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software
 * is furnished to do so, subject to the following conditions:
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

package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import io.github.mzmine.parameters.parametertypes.DoubleParameter;
import io.github.mzmine.parameters.parametertypes.combowithinput.ComboWithInputParameter;
import io.github.mzmine.parameters.parametertypes.combowithinput.ComboWithInputValue;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.Locale;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Match threshold that is a preset, shown with its value, e.g. "Strict (0.80)", or a manual value.
 * Presets are saved by level, not by value, so they follow later changes of the preset values.
 */
public class MzatlasThresholdParameter extends
    ComboWithInputParameter<MzatlasThresholdParameter.Option, MzatlasThresholdParameter.Value, DoubleParameter> {

  /** Threshold levels. The unique ids are saved in batch files and must not change. */
  public enum Level implements UniqueIdSupplier {
    STRICT("Strict"), DEFAULT("Default"), OPEN("Open"), MANUAL("Manual");

    private final String label;

    Level(@NotNull String label) {
      this.label = label;
    }

    @Override
    public @NotNull String getUniqueID() {
      return name().toLowerCase(Locale.ROOT);
    }

    @Override
    public @NotNull String toString() {
      return label;
    }
  }

  /**
   * Combo box entry.
   *
   * @param level  the threshold level
   * @param preset the preset value, {@code null} for {@link Level#MANUAL}
   * @param label  the label with the preset value
   */
  public record Option(@NotNull Level level, @Nullable Double preset,
                       @NotNull String label) implements UniqueIdSupplier {

    @Override
    public @NotNull String getUniqueID() {
      return level.getUniqueID();
    }

    @Override
    public @NotNull String toString() {
      return label;
    }
  }

  /**
   * Value of the parameter.
   *
   * @param option the selected option
   * @param manual the manual value, kept while a preset is selected
   */
  public record Value(@NotNull Option option, double manual) implements
      ComboWithInputValue<Option, Double> {

    /**
     * @return the preset value, or the manual value for {@link Level#MANUAL}
     */
    public double threshold() {
      return option.preset() != null ? option.preset() : manual;
    }

    @Override
    public @NotNull Option getSelectedOption() {
      return option;
    }

    @Override
    public @NotNull Double getEmbeddedValue() {
      return manual;
    }
  }

  private MzatlasThresholdParameter(@NotNull DoubleParameter manual, @NotNull Option[] options) {
    super(manual, options, options[options.length - 1],
        new Value(options[1], options[1].preset()));
  }

  /**
   * Creates a similarity threshold (0-1) with the strict, default and open presets.
   *
   * @param name         the parameter name
   * @param description  the parameter description
   * @param strict       the strict preset
   * @param defaultValue the default preset, also the default manual value
   * @param open         the open preset
   * @return the parameter, set to the default preset
   */
  static @NotNull MzatlasThresholdParameter similarity(@NotNull String name,
      @NotNull String description, double strict, double defaultValue, double open) {
    final NumberFormat format = new DecimalFormat("0.00");
    final DoubleParameter manual = new DoubleParameter(name, description, format, defaultValue, 0d,
        1d);
    return new MzatlasThresholdParameter(manual,
        new Option[]{presetOption(Level.STRICT, strict, format),
            presetOption(Level.DEFAULT, defaultValue, format),
            presetOption(Level.OPEN, open, format),
            new Option(Level.MANUAL, null, Level.MANUAL.label)});
  }

  private static @NotNull Option presetOption(@NotNull Level level, double value,
      @NotNull NumberFormat format) {
    return new Option(level, value, level.label + " (" + format.format(value) + ")");
  }

  /**
   * @param level the threshold level
   * @return the option of the level
   */
  public @NotNull Option option(@NotNull Level level) {
    return choices.stream().filter(option -> option.level() == level).findFirst().orElseThrow();
  }

  /**
   * Creates a value that selects a preset and keeps the current manual value.
   *
   * @param level the preset level
   * @return the new value
   */
  public @NotNull Value preset(@NotNull Level level) {
    return new Value(option(level), value.manual());
  }

  /**
   * Creates a value that selects a manual threshold.
   *
   * @param threshold the manual threshold
   * @return the new value
   */
  public @NotNull Value manual(double threshold) {
    return new Value(option(Level.MANUAL), threshold);
  }

  @Override
  public @NotNull Value createValue(@NotNull Option option,
      @NotNull DoubleParameter embeddedParameter) {
    final Double manual = embeddedParameter.getValue();
    return new Value(option,
        manual != null ? manual : option(Level.DEFAULT).preset());
  }

  @Override
  public @NotNull MzatlasThresholdParameter cloneParameter() {
    final MzatlasThresholdParameter clone = new MzatlasThresholdParameter(
        embeddedParameter.cloneParameter(), choices.toArray(Option[]::new));
    clone.setValue(value);
    return clone;
  }

}
