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

package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

import com.google.common.collect.Range;
import com.google.common.collect.TreeRangeMap;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.datamodel.impl.masslist.ScanPointerMassList;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.project.impl.RawDataFileImpl;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class CycleMassogramsTest {

  @Test
  void batchedExtractionPreservesFirstRequestOwnershipAndTraceValues() {
    final var file = new RawDataFileImpl("massogram test", null, null);
    final var list = new ModularFeatureList("massograms", null, file);
    final List<Scan> scans = new ArrayList<>();
    for (int i = 0; i < 3; i++) {
      final double[] mz = i == 1 ? new double[]{60} : new double[]{60, 99.995, 100.001, 110};
      final double[] intensity = i == 1 ? new double[]{7} : new double[]{3, 5, 11, 13};
      final var scan = new SimpleScan(file, i + 1, 2, i, null, mz, intensity,
          MassSpectrumType.CENTROIDED, PolarityType.POSITIVE, "", null);
      scan.addMassList(new ScanPointerMassList(scan));
      file.addScan(scan);
      scans.add(scan);
    }
    final var sequential = new CycleMassograms(scans, Range.closed(0f, 2f), TreeRangeMap.create(),
        new double[0], List.of(), list, null);
    final var batched = new CycleMassograms(scans, Range.closed(0f, 2f), TreeRangeMap.create(),
        new double[0], List.of(), list, null);
    final var tolerance = new MZTolerance(0.01, 0);
    final var requests = List.of(new double[]{100, 110}, new double[]{60, 99.995});
    batched.prefetch(requests, tolerance);
    for (final double[] masses : requests) {
      final var expected = sequential.getTraces(masses, tolerance);
      final var actual = batched.getTraces(masses, tolerance);
      for (final double mz : masses) {
        final var reference = expected.get(mz).getFeatureData();
        final var trace = actual.get(mz).getFeatureData();
        Assertions.assertEquals(scans.size(), trace.getNumberOfValues());
        for (int i = 0; i < scans.size(); i++) {
          Assertions.assertEquals(reference.getMZ(i), trace.getMZ(i));
          Assertions.assertEquals(reference.getIntensity(i), trace.getIntensity(i));
        }
      }
    }
    Assertions.assertSame(batched.massograms().get(100d), batched.massograms().get(99.995));
    Assertions.assertEquals(sequential.massograms().asMapOfRanges().keySet(),
        batched.massograms().asMapOfRanges().keySet());
  }
}
