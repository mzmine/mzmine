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

package io.github.mzmine.util.files;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.jetbrains.annotations.NotNull;

/**
 * Thrown when no temporary file can be created to store data, e.g., when all temporary directories
 * are full. Data is not moved to RAM instead, because filling the RAM crashes the system, so the
 * running task fails.
 */
public class TempFileCreationException extends UncheckedIOException {

  /**
   * @param cause the reason why no temporary file could be created
   */
  public TempFileCreationException(@NotNull final IOException cause) {
    super("""
        Cannot create a temporary file to store data. Free up space in the temporary directories, \
        configure other temporary directories in the preferences, reduce the dataset size, or filter \
        data during import. Search "Performance options" in the documentation. %s""".formatted(
        cause.getMessage()), cause);
  }
}
