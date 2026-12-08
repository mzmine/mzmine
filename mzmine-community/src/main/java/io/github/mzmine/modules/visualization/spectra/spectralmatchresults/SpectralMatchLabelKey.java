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

package io.github.mzmine.modules.visualization.spectra.spectralmatchresults;

import java.util.List;
import org.jetbrains.annotations.NotNull;

/**
 * Identity of a peak label in the mirror plot of a spectral match. Each key is placed at most
 * once.
 */
sealed interface SpectralMatchLabelKey {

  /**
   * Fragment substructure with the m/z of the peak it points to, shown once for all its peaks.
   *
   * @param atoms sorted atom indices of the substructure in the library structure
   */
  record Structure(@NotNull List<Integer> atoms) implements SpectralMatchLabelKey {

  }

  /**
   * Formatted m/z directly above a peak, or below it in the inverted library half.
   *
   * @param half index of the mirror plot half: query, library
   * @param mz   peak m/z
   */
  record Mz(int half, double mz) implements SpectralMatchLabelKey {

  }
}
