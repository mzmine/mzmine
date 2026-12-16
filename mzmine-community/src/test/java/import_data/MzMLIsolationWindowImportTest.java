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

package import_data;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.msms.MsMsInfo;
import io.github.mzmine.project.ProjectService;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import testutils.MZmineTestUtil;

/**
 * Checks that MS2 scans from SCIEX ZT scan mzML excerpts get an {@link MsMsInfo} with the isolation
 * window, both with and without a selectedIonList in the precursor element.
 */
@TestInstance(Lifecycle.PER_CLASS)
@DisabledOnOs(OS.MAC)
public class MzMLIsolationWindowImportTest {

  @BeforeAll
  void initialize() {
    MZmineTestUtil.startMzmineCore();
  }

  @AfterAll
  void tearDown() {
    MZmineTestUtil.cleanProject();
  }

  /**
   * @param file            test resource
   * @param firstMs2Target  isolation window target of the first MS2 scan
   * @param halfWindowWidth isolation window lower/upper offset
   */
  @ParameterizedTest
  @CsvSource({ //
      // precursor has only an isolationWindow, no selectedIonList
      "rawdatafiles/additional/sciex_ztscan_isolation_window_only.mzML, 53.90445702615618, 0.43",
      // precursor has isolationWindow and selectedIonList
      "rawdatafiles/additional/sciex_ztscan_selected_ion.mzML, 55.955867630625, 0.5"})
  void ms2ScansHaveIsolationWindow(@NotNull final String file, final double firstMs2Target,
      final double halfWindowWidth) throws InterruptedException {
    MZmineTestUtil.cleanProject();
    MZmineTestUtil.importFiles(List.of(file), 60);

    final RawDataFile raw = ProjectService.getProject().getDataFiles()[0];
    final List<Scan> ms2Scans = raw.getScanNumbers(2);
    Assertions.assertFalse(ms2Scans.isEmpty(), "Expected MS2 scans in " + file);

    for (final Scan scan : ms2Scans) {
      final MsMsInfo info = scan.getMsMsInfo();
      Assertions.assertNotNull(info, "MS2 scan " + scan.getScanNumber() + " has no MsMsInfo");
      Assertions.assertNotNull(info.getIsolationWindow(),
          "MS2 scan " + scan.getScanNumber() + " has no isolation window");
    }

    final Range<Double> window = ms2Scans.getFirst().getMsMsInfo().getIsolationWindow();
    Assertions.assertEquals(firstMs2Target - halfWindowWidth, window.lowerEndpoint(), 1e-6);
    Assertions.assertEquals(firstMs2Target + halfWindowWidth, window.upperEndpoint(), 1e-6);
  }
}
