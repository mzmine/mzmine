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

package io.github.mzmine.modules.dataprocessing.filter_diams2.auto;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.AcquisitionMode;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.rawfiletypes.AcquisitionModeType;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaCorrelationOptions;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrAdvancedParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrTask;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.DiaSlidingMzModule;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.DiaSlidingMzParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.combowithinput.DefaultOffCustomOption;
import io.github.mzmine.parameters.parametertypes.combowithinput.DefaultOffCustomValue;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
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
import org.junit.jupiter.params.provider.ValueSource;
import testutils.MZmineTestUtil;

/**
 * Classifies real acquisitions for the auto option. The mzML files are metadata-only excerpts of
 * consecutive MS1 cycles from the RT center with all isolation windows, the m/z and intensity
 * arrays are empty.
 */
@TestInstance(Lifecycle.PER_CLASS)
@DisabledOnOs(OS.MAC)
class DiaAutoClassificationTest {

  private static final double USER_MIN_MS1 = 1234d;

  /**
   * The sliding route needs registered logic, it is never executed here.
   */
  private static void registerDummyLogic() {
    DiaSlidingMzModule.registerLogic((flist, mainParam, moduleParam, mainTask) -> {
      throw new IllegalStateException("not executed in this test");
    });
  }

  @BeforeAll
  void initialize() {
    MZmineTestUtil.startMzmineCore();
    registerDummyLogic();
  }

  @AfterAll
  void tearDown() {
    DiaSlidingMzModule.registerLogic(null);
    MZmineTestUtil.cleanProject();
  }

  /**
   * @param file           test resource in rawdatafiles/additional
   * @param sciex          expected vendor check
   * @param slidingWindows expected sliding quadrupole window detection, independent of vendor,
   *                       by the RT correlation check and the window statistics
   * @param route          expected route of the auto option: skip, rt or sliding
   */
  @ParameterizedTest
  @CsvSource({ //
      // ZenoTOF 8600 ZT Scan DIA, exported by mzmine from wiff2
      "dia_classification/sciex_ztscan.mzML, true, true, sliding",
      // ZenoTOF 7600 SWATH with fixed 10 Da windows, msconvert
      "dia_classification/sciex_swath_fixed_10da.mzML, true, false, rt",
      // ZenoTOF 7600 SWATH with variable windows, msconvert
      "dia_classification/sciex_swath_variable.mzML, true, false, rt",
      // ZenoTOF 7600 DDA, msconvert
      "dia_classification/sciex_dda.mzML, true, false, skip",
      // Waters Xevo MRT SONAR, sliding quadrupole of another vendor goes to RT correlation
      "dia_classification/waters_sonar.mzML, false, true, rt",
      // Bruker timsTOF ddaPASEF
      "lc-tims-ms-pasef-a.d, false, false, skip"})
  void classifiesAcquisition(@NotNull final String file, final boolean sciex,
      final boolean slidingWindows, @NotNull final String route) throws InterruptedException {
    MZmineTestUtil.cleanProject();
    MZmineTestUtil.importFiles(List.of("rawdatafiles/additional/" + file), 60);
    final RawDataFile raw = ProjectService.getProject().getDataFiles()[0];

    Assertions.assertEquals(sciex, AcquisitionModeClassifier.isSciex(raw),
        "vendor of " + file);
    // DiaMs2RtCorrTask uses its own per cycle check during processing, both have to agree
    Assertions.assertEquals(slidingWindows, DiaMs2RtCorrTask.isSlidingQuadWindow(raw, null),
        "sliding windows of " + file + " (RT correlation check)");
    final AcquisitionMode mode = AcquisitionModeClassifier.classify(raw, null);
    Assertions.assertEquals(slidingWindows,
        mode == AcquisitionMode.ZTSCAN || mode == AcquisitionMode.NARROW_WINDOW_DIA,
        "sliding windows of " + file + " (acquisition mode classifier)");
    Assertions.assertEquals(slidingWindows && sciex, mode == AcquisitionMode.ZTSCAN,
        "ZT Scan of " + file);
    Assertions.assertEquals(mode, raw.getFileMetadata().get(AcquisitionModeType.class),
        "acquisition mode classified on import of " + file);
    Assertions.assertEquals(route, route(raw), "route of " + file);
  }

  /**
   * An MS2 selection limited to the first third of the RT range counts only the MS1 cycles in that
   * range. Counting all MS1 cycles of the file would make the windows non-repeating.
   *
   * @param file     test resource in rawdatafiles/additional
   * @param expected expected acquisition mode
   */
  @ParameterizedTest
  // assumption: the ZT Scan excerpt has only 3 MS1 cycles, a third has no repeating windows
  @CsvSource({"dia_classification/sciex_swath_fixed_10da.mzML, DIA"})
  void classifiesRtLimitedSelection(@NotNull final String file,
      @NotNull final AcquisitionMode expected) throws InterruptedException {
    MZmineTestUtil.cleanProject();
    MZmineTestUtil.importFiles(List.of("rawdatafiles/additional/" + file), 60);
    final RawDataFile raw = ProjectService.getProject().getDataFiles()[0];

    final Range<Float> rt = raw.getDataRTRange();
    final float end = rt.lowerEndpoint() + (rt.upperEndpoint() - rt.lowerEndpoint()) / 3;
    final ScanSelection firstThird = new ScanSelection(2, Range.closed(rt.lowerEndpoint(), end));
    Assertions.assertEquals(expected, AcquisitionModeClassifier.classify(raw, firstThird),
        "RT limited classification of " + file);
  }

  /**
   * Sliding data uses the fixed sliding correlation if mzmine pro registered the logic, otherwise
   * RT correlation with its default correlation parameters. Both keep the user intensities.
   *
   * @param logicAvailable true to register the sliding logic
   */
  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void slidingFallsBackToRtDefaults(final boolean logicAvailable)
      throws InterruptedException {
    MZmineTestUtil.cleanProject();
    MZmineTestUtil.importFiles(List.of("rawdatafiles/additional/dia_classification/sciex_ztscan.mzML"), 60);
    final RawDataFile raw = ProjectService.getProject().getDataFiles()[0];

    final DiaMs2CorrParameters parameters = (DiaMs2CorrParameters) new DiaMs2CorrParameters().cloneParameterSet();
    parameters.getParameter(DiaMs2CorrParameters.algorithm)
        .setOptionGetParameters(DiaCorrelationOptions.AUTO)
        .setParameter(DiaAutoParameters.minMs1Intensity, USER_MIN_MS1);

    final DiaMs2CorrParameters resolved;
    try {
      if (!logicAvailable) {
        DiaSlidingMzModule.registerLogic(null);
      }
      resolved = DiaAutoModule.resolve(raw, parameters);
    } finally {
      registerDummyLogic();
    }

    Assertions.assertNotNull(resolved);
    final var algorithm = resolved.getParameter(DiaMs2CorrParameters.algorithm);
    if (logicAvailable) {
      Assertions.assertEquals(DiaCorrelationOptions.SLIDING_MZ, algorithm.getValue());
      final ParameterSet pregrouping = algorithm.getEmbeddedParameters()
          .getParameter(DiaSlidingMzParameters.pregrouping).getEmbeddedParameters();
      Assertions.assertEquals(USER_MIN_MS1,
          pregrouping.getValue(DiaMs2RtCorrParameters.minMs1Intensity));
      Assertions.assertEquals(0.6, pregrouping.getValue(DiaMs2RtCorrParameters.minPearson));
      Assertions.assertEquals(3, pregrouping.getValue(DiaMs2RtCorrParameters.numCorrPoints));
      final var advanced = pregrouping.getParameter(DiaMs2RtCorrParameters.advanced);
      Assertions.assertTrue(advanced.getValue(), "advanced parameters on");
      final ParameterSet advancedParameters = advanced.getEmbeddedParameters();
      // min correlation height: relative intensity threshold of 0.01 %
      Assertions.assertTrue(
          advancedParameters.getParameter(DiaMs2RtCorrAdvancedParameters.correlationThreshold)
              .getValue(), "relative intensity threshold on");
      Assertions.assertEquals(0.0001,
          advancedParameters.getEmbeddedParameterValue(
              DiaMs2RtCorrAdvancedParameters.correlationThreshold));
      Assertions.assertEquals(new DefaultOffCustomValue<>(DefaultOffCustomOption.CUSTOM, 1),
          advancedParameters.getValue(DiaMs2RtCorrAdvancedParameters.pointsPerEdge));
    } else {
      Assertions.assertEquals(DiaCorrelationOptions.RT_CORRELATION, algorithm.getValue());
      final ParameterSet rt = algorithm.getEmbeddedParameters();
      Assertions.assertEquals(USER_MIN_MS1, rt.getValue(DiaMs2RtCorrParameters.minMs1Intensity));
      // RT correlation defaults
      Assertions.assertEquals(0.8, rt.getValue(DiaMs2RtCorrParameters.minPearson));
      Assertions.assertEquals(5, rt.getValue(DiaMs2RtCorrParameters.numCorrPoints));
      Assertions.assertFalse(rt.getValue(DiaMs2RtCorrParameters.advanced),
          "advanced parameters off");
    }
  }

  /**
   * @param raw the imported file
   * @return the route the auto option selects for this file
   */
  private static @NotNull String route(@NotNull final RawDataFile raw) {
    final DiaMs2CorrParameters parameters = (DiaMs2CorrParameters) new DiaMs2CorrParameters().cloneParameterSet();
    parameters.getParameter(DiaMs2CorrParameters.algorithm)
        .setOptionGetParameters(DiaCorrelationOptions.AUTO);
    final DiaMs2CorrParameters resolved = DiaAutoModule.resolve(raw, parameters);
    if (resolved == null) {
      return "skip";
    }
    return switch (resolved.getValue(DiaMs2CorrParameters.algorithm)) {
      case SLIDING_MZ -> "sliding";
      case RT_CORRELATION -> "rt";
      case NO_CORRELATION, AUTO -> "unexpected " + resolved.getValue(
          DiaMs2CorrParameters.algorithm);
    };
  }
}
