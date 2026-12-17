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

package io.github.mzmine.modules.tools.mzatlas_databases;

import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import org.jetbrains.annotations.NotNull;

/**
 * How long the mzatlas databases stay loaded after the last search. After that, the next search
 * takes a few seconds longer to load them again.
 */
public enum MzatlasEngineKeepLoaded implements UniqueIdSupplier {
  ONE_MINUTE, TEN_MINUTES, ONE_HOUR,
  /** Keeps the databases loaded until mzmine closes. */
  WHILE_MZMINE_OPEN;

  /** The default setting. */
  public static final MzatlasEngineKeepLoaded DEFAULT = TEN_MINUTES;

  /**
   * Returns the idle time after which the databases are unloaded. For {@link #WHILE_MZMINE_OPEN},
   * this is the time after mzmine closed.
   *
   * @return the idle timeout in seconds
   */
  public long idleTimeoutSeconds() {
    return switch (this) {
      case ONE_MINUTE -> 60;
      case TEN_MINUTES, WHILE_MZMINE_OPEN -> 600;
      case ONE_HOUR -> 3600;
    };
  }

  /**
   * Checks if mzmine sends a regular signal (heartbeat) to keep the databases loaded while it runs.
   *
   * @return true for {@link #WHILE_MZMINE_OPEN}
   */
  public boolean heartbeat() {
    return this == WHILE_MZMINE_OPEN;
  }

  @Override
  public @NotNull String getUniqueID() {
    return switch (this) {
      case ONE_MINUTE -> "1min";
      case TEN_MINUTES -> "10min";
      case ONE_HOUR -> "1h";
      case WHILE_MZMINE_OPEN -> "while_mzmine_open";
    };
  }

  @Override
  public String toString() {
    return switch (this) {
      case ONE_MINUTE -> "1 min after use";
      case TEN_MINUTES -> "10 min after use";
      case ONE_HOUR -> "1 h after use";
      case WHILE_MZMINE_OPEN -> "While mzmine is open";
    };
  }
}
