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

package io.github.mzmine.modules.tools.mzatlas_databases;

import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import io.github.mzmine.parameters.parametertypes.combowithinput.ComboWithInputValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * How much of the searched databases the mzatlas engine keeps in memory. Data that does not fit is
 * read from disk for every search. The engine reads this setting on start.
 *
 * @param mode      the mode
 * @param gibibytes the size in GiB, only used by {@link Mode#CUSTOM}. Other modes keep the value
 *                  for the editor.
 */
public record MzatlasSearchMemory(@NotNull Mode mode, @Nullable Double gibibytes) implements
    ComboWithInputValue<MzatlasSearchMemory.Mode, Double> {

  /** The default custom size. */
  public static final double DEFAULT_CUSTOM_GIBIBYTES = 8;
  /** The largest custom size. Larger values are better set with {@link Mode#ALL}. */
  public static final double MAX_CUSTOM_GIBIBYTES = 1024;
  /** The engine's default: an eighth of the computer's RAM. */
  public static final MzatlasSearchMemory AUTO = new MzatlasSearchMemory(Mode.AUTO,
      DEFAULT_CUSTOM_GIBIBYTES);

  private static final double BYTES_PER_GIBIBYTE = 1024d * 1024 * 1024;

  public enum Mode implements UniqueIdSupplier {
    /** The engine default: 1/8 of the computer's RAM (8 GiB of 64 GB). */
    AUTO,
    /** No limit: every searched database stays in memory. */
    ALL,
    /** Every search reads its spectra from disk. */
    OFF,
    /** A size in GiB. */
    CUSTOM;

    @Override
    public @NotNull String getUniqueID() {
      return switch (this) {
        case AUTO -> "auto";
        case ALL -> "all";
        case OFF -> "off";
        case CUSTOM -> "custom";
      };
    }

    @Override
    public String toString() {
      return switch (this) {
        case AUTO -> "Auto (1/8 of RAM)";
        case ALL -> "All in memory";
        case OFF -> "Off (read from disk)";
        case CUSTOM -> "Custom (GB)";
      };
    }
  }

  /**
   * @return true if the engine can use this setting: a custom size must be in
   * {@code (0, MAX_CUSTOM_GIBIBYTES]}
   */
  public boolean isValid() {
    return mode != Mode.CUSTOM || (gibibytes != null && gibibytes > 0
        && gibibytes <= MAX_CUSTOM_GIBIBYTES);
  }

  /**
   * @return the engine argument: {@code auto}, {@code off}, or a size in bytes. {@link Mode#ALL}
   * is the largest size. An invalid custom size falls back to {@code auto}.
   */
  public @NotNull String engineArgument() {
    return switch (mode) {
      case AUTO -> "auto";
      case OFF -> "off";
      case ALL -> Long.toString(Long.MAX_VALUE);
      case CUSTOM -> isValid() ? Long.toString((long) (gibibytes * BYTES_PER_GIBIBYTE)) : "auto";
    };
  }

  /**
   * Compares the engine arguments. The custom size counts only if {@link Mode#CUSTOM} is
   * selected, other modes ignore it.
   *
   * @param other the other setting
   * @return true if the engine runs the same way with both settings
   */
  public boolean sameEngineSetting(@Nullable MzatlasSearchMemory other) {
    return other != null && engineArgument().equals(other.engineArgument());
  }

  @Override
  public @NotNull Mode getSelectedOption() {
    return mode;
  }

  @Override
  public @Nullable Double getEmbeddedValue() {
    return gibibytes;
  }
}
