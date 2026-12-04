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
        new double[0], List.of(), list);
    final var batched = new CycleMassograms(scans, Range.closed(0f, 2f), TreeRangeMap.create(),
        new double[0], List.of(), list);
    final var tolerance = new MZTolerance(0.01, 0);
    final var requests = List.of(new double[]{100, 110}, new double[]{60, 99.995});
    batched.prefetch(requests, tolerance, null);
    for (final double[] masses : requests) {
      final var expected = sequential.getTraces(masses, tolerance, null);
      final var actual = batched.getTraces(masses, tolerance, null);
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
