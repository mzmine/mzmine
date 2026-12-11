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

import io.github.mzmine.datamodel.AcquisitionMode;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.rawfiletypes.AcquisitionModeType;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaCorrelationModule;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaCorrelationOptions;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrTask;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrAdvancedParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.DiaSlidingMzModule;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.DiaSlidingMzParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.FragmentRescue;
import io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz.SlidingRtPregroupingParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.combowithinput.DefaultOffCustomOption;
import io.github.mzmine.parameters.parametertypes.combowithinput.DefaultOffCustomValue;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.taskcontrol.operations.TaskSubProcessor;
import io.github.mzmine.util.AcquisitionModeClassifier;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Auto option of the DIA pseudo MS2 builder. Selects the algorithm per file when the task runs:
 * sliding m/z window for SCIEX data with sliding quadrupole windows if mzmine pro registered the
 * logic, otherwise RT correlation with its default correlation parameters. Both use the intensity
 * thresholds and m/z tolerance of this option. The parameters of the selected algorithm replace
 * this option in the applied method, so auto never shows up there.
 */
public class DiaAutoModule implements DiaCorrelationModule {

  private static final Logger logger = Logger.getLogger(DiaAutoModule.class.getName());

  /**
   * Fragment rescue of the sliding route. decision: off for now, may be enabled together with lipid
   * annotation later.
   */
  public static final FragmentRescue SLIDING_FRAGMENT_RESCUE = FragmentRescue.OFF;
  public static final int SLIDING_CORRELATED_POINTS = 3;
  public static final double SLIDING_MIN_PEARSON = 0.6;
  /**
   * 0.01 % of the feature height
   */
  public static final double SLIDING_CORRELATION_THRESHOLD = 0.0001;
  public static final int SLIDING_POINTS_PER_EDGE = 1;

  @Override
  public @NotNull String getName() {
    return "DIA pseudo MS2 builder (auto)";
  }

  @Override
  public @Nullable Class<? extends ParameterSet> getParameterSetClass() {
    return DiaAutoParameters.class;
  }

  @Override
  public TaskSubProcessor createLogicTask(@NotNull final ModularFeatureList flist,
      @NotNull final DiaMs2CorrParameters mainParam, @NotNull final ParameterSet moduleParam,
      @NotNull final DiaMs2CorrTask mainTask) {
    throw new IllegalStateException(
        "The auto option is resolved per file with DiaAutoModule.resolve before processing.");
  }

  /**
   * Selects the algorithm for this file if auto is selected.
   *
   * @param file       the raw data file of the feature list
   * @param parameters the parameters of the DIA pseudo MS2 builder
   * @return the parameters as given if auto is not selected, otherwise a copy with the selected
   * algorithm and its parameters. Never contains the auto option. Null if auto is selected and the
   * file is no DIA data, e.g., DDA, then the file is skipped.
   */
  public static @Nullable DiaMs2CorrParameters resolve(@NotNull final RawDataFile file,
      @NotNull final DiaMs2CorrParameters parameters) {
    final var algorithm = parameters.getParameter(DiaMs2CorrParameters.algorithm);
    if (algorithm.getValue() != DiaCorrelationOptions.AUTO) {
      return parameters;
    }

    final AcquisitionMode mode = getAcquisitionMode(file,
        parameters.getValue(DiaMs2CorrParameters.ms2ScanSelection));
    if (mode == AcquisitionMode.DDA_OR_MS1_ONLY) {
      logger.info(
          "%s: no isolation windows repeating every cycle, no DIA data. Skipping the DIA pseudo MS2 builder for this file.".formatted(
              file.getName()));
      return null;
    }
    // decision: sliding m/z window logic is only for SCIEX, e.g., Waters SONAR goes to RT correlation
    final boolean slidingData = switch (mode) {
      case DDA_OR_MS1_ONLY, DIA, NARROW_WINDOW_DIA -> false;
      case ZTSCAN -> true;
    };
    final boolean useSliding = slidingData && DiaSlidingMzModule.isLogicAvailable();
    if (slidingData && !useSliding) {
      logger.warning(
          "%s: sliding quadrupole windows detected but sliding m/z window DIA requires mzmine pro. Using RT correlation instead.".formatted(
              file.getName()));
    }
    return createResolvedParameters(parameters, algorithm.getEmbeddedParameters(), useSliding);
  }

  /**
   * @param file             the raw data file
   * @param ms2ScanSelection the MS2 scans of the DIA pseudo MS2 builder
   * @return the acquisition mode classified on import for the default selection of all MS2 scans,
   * otherwise classified on the selected scans. Also classifies files imported before the mode was
   * stored.
   */
  private static @NotNull AcquisitionMode getAcquisitionMode(@NotNull final RawDataFile file,
      @NotNull final ScanSelection ms2ScanSelection) {
    final AcquisitionMode stored = file.getFileMetadata().get(AcquisitionModeType.class);
    if (stored != null && new ScanSelection(2).equals(ms2ScanSelection)) {
      return stored;
    }
    return AcquisitionModeClassifier.classify(file, ms2ScanSelection);
  }

  /**
   * @param parameters   the parameters of the DIA pseudo MS2 builder with auto selected
   * @param autoParameters the {@link DiaAutoParameters} of the auto option
   * @param sliding        true to select the sliding m/z window, false for RT correlation
   * @return a copy of the parameters with the selected algorithm
   */
  static @NotNull DiaMs2CorrParameters createResolvedParameters(
      @NotNull final DiaMs2CorrParameters parameters, @NotNull final ParameterSet autoParameters,
      final boolean sliding) {
    // factories set every parameter, a new parameter breaks compilation here
    final FeatureListsSelection flists = parameters.getValue(DiaMs2CorrParameters.flists);
    final ScanSelection ms2ScanSelection = parameters.getValue(
        DiaMs2CorrParameters.ms2ScanSelection);
    final double minMs1Intensity = autoParameters.getValue(DiaAutoParameters.minMs1Intensity);
    final double minMs2Intensity = autoParameters.getValue(DiaAutoParameters.minMs2Intensity);
    final MZTolerance mzTolerance = autoParameters.getValue(
        DiaAutoParameters.ms2ScanToScanAccuracy);
    if (!sliding) {
      // decision: RT correlation defaults, auto has no correlation parameters
      final DiaMs2RtCorrParameters defaults = (DiaMs2RtCorrParameters) new DiaMs2RtCorrParameters().cloneParameterSet();
      final DiaMs2RtCorrParameters rt = DiaMs2RtCorrParameters.create(minMs1Intensity,
          minMs2Intensity, defaults.getValue(DiaMs2RtCorrParameters.numCorrPoints),
          defaults.getValue(DiaMs2RtCorrParameters.minPearson), mzTolerance, null);
      return DiaMs2CorrParameters.create(flists, ms2ScanSelection,
          DiaCorrelationOptions.RT_CORRELATION, rt);
    }

    // decision: fixed for sliding windows
    final DiaMs2RtCorrParameters slidingRt = DiaMs2RtCorrParameters.create(minMs1Intensity,
        minMs2Intensity, SLIDING_CORRELATED_POINTS, SLIDING_MIN_PEARSON, mzTolerance,
        DiaMs2RtCorrAdvancedParameters.create(SLIDING_CORRELATION_THRESHOLD,
            new DefaultOffCustomValue<>(DefaultOffCustomOption.CUSTOM, SLIDING_POINTS_PER_EDGE)));
    return DiaMs2CorrParameters.create(flists, ms2ScanSelection, DiaCorrelationOptions.SLIDING_MZ,
        DiaSlidingMzParameters.create(
            SlidingRtPregroupingParameters.create(slidingRt, SLIDING_FRAGMENT_RESCUE)));
  }
}
