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

import io.github.mzmine.datamodel.impl.masslist.SimpleMassList;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class SortedSpectraMergerTest {

  @Test
  void matchesReferenceForTiesSharedBoundariesAndMissingPeaks() {
    final var random = new Random(7331);
    final var tolerance = new MZTolerance(0.005, 15);
    for (int round = 0; round < 200; round++) {
      final double baseMass = round % 2 == 0 ? 100 : 1500;
      final List<SimpleMassList> scans = new ArrayList<>();
      for (int source = 0; source < 5; source++) {
        final double[] mzs = random.ints(random.nextInt(50), 0, 500)
            .mapToDouble(i -> baseMass + i * 0.0025).sorted().toArray();
        final double[] intensities = random.ints(mzs.length, 1, 11)
            .mapToDouble(i -> i * 1.23456789012345).toArray();
        scans.add(new SimpleMassList(null, mzs, intensities));
      }
      for (int support = 0; support <= 3; support++) {
        assertReference(scans, tolerance, support);
      }
    }
  }

  @Test
  void matchesReferenceForDenseGroupsAndNonpositiveIntensities() {
    final double[] masses = new double[140];
    final double[] intensities = new double[masses.length];
    Arrays.fill(masses, 100);
    Arrays.fill(intensities, 1);
    final var dense = new SimpleMassList(null, masses, intensities);
    final var sparse = new SimpleMassList(null, new double[]{50, 90}, new double[]{-5, 0});
    assertReference(List.of(dense), new MZTolerance(0.005, 15), 1);
    assertReference(List.of(sparse), new MZTolerance(0.005, 15), 1);
  }

  private static void assertReference(final @NotNull List<SimpleMassList> scans,
      final @NotNull MZTolerance tolerance, final int support) {
    for (final SpectraMerging.IntensityMergingType type : SpectraMerging.IntensityMergingType.values()) {
      final double[][] expected = SpectraMerging.calculatedMergedMzsAndIntensitiesGeneral(scans,
          tolerance, type, SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null, support);
      final double[][] actual = SpectraMerging.calculatedMergedMzsAndIntensities(scans, tolerance,
          type, SpectraMerging.DEFAULT_CENTER_FUNCTION, null, null, support);
      for (int i = 0; i < expected.length; i++) {
        Assertions.assertArrayEquals(
            Arrays.stream(expected[i]).mapToLong(Double::doubleToRawLongBits).toArray(),
            Arrays.stream(actual[i]).mapToLong(Double::doubleToRawLongBits).toArray(),
            type.name());
      }
    }
  }
}
