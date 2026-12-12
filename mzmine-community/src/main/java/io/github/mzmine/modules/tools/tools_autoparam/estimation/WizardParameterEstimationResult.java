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

package io.github.mzmine.modules.tools.tools_autoparam.estimation;

import io.github.mzmine.datamodel.AcquisitionMode;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.modules.tools.batchwizard.WizardPart;
import io.github.mzmine.modules.tools.batchwizard.WizardSequence;
import io.github.mzmine.modules.tools.batchwizard.subparameters.MassDetectorWizardOptions;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.IonInterfaceWizardParameterFactory;
import io.github.mzmine.modules.tools.tools_autoparam.preclassification.PreclassificationParameters;
import io.github.mzmine.modules.tools.tools_autoparam.statistics.DataFileStatistics;
import io.github.mzmine.modules.tools.tools_autoparam.statistics.FeatureRecord;
import io.github.mzmine.modules.tools.tools_autoparam.statistics.InterSampleRtStatistics;
import io.github.mzmine.modules.tools.tools_autoparam.statistics.RawDataPreparation;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.util.MemoryMapStorage;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The raw data estimates for a wizard sequence, shared by the wizard's estimate action and the
 * optimizer, see {@link #estimate}.
 */
public record WizardParameterEstimationResult(@NotNull ParameterEstimationContext context,
                                              @NotNull PreparedParameterSet estimates) {

  public static final String UNSUPPORTED_WORKFLOW_MESSAGE =
      "Parameter estimation and optimization do not support imaging workflows. Review the wizard "
          + "settings and proceed to batch review without estimation or optimization for imaging.";

  /**
   * Rejects unsupported workflows before importing files or replacing their mass lists.
   */
  public static void requireSupportedWorkflow(final @NotNull WizardSequence sequence) {
    sequence.get(WizardPart.ION_INTERFACE).ifPresent(step -> {
      if (step.getFactory() instanceof IonInterfaceWizardParameterFactory ionInterface
          && ionInterface.isImaging()) {
        throw new IllegalArgumentException(UNSUPPORTED_WORKFLOW_MESSAGE);
      }
    });
  }

  /**
   * Computes the per-file statistics and the cross-file analysis of the imported files, offers the
   * presets that fit the raw data, and prepares all estimates. No batch is run.
   *
   * @param benchmarkFeatures  additional target features, or null
   * @param sequence           the wizard sequence, is not modified
   * @param preclassification  the settings fixed by the pre-classification, see
   *                           {@link PreclassificationParameters}
   * @param presetConfirmation called with the fitting presets if they differ from the sequence,
   *                           returns true to estimate for them
   * @param canceled           checked between the steps
   * @return the estimates, null if canceled
   * @throws IllegalStateException if no file was imported or no file contains isotope signals
   * @throws IllegalArgumentException if the selected ion interface is unsupported
   */
  public static @Nullable WizardParameterEstimationResult estimate(
      @NotNull List<RawDataFile> importedFiles, @Nullable List<FeatureRecord> benchmarkFeatures,
      @NotNull WizardSequence sequence, @NotNull ParameterSet preclassification,
      @NotNull Predicate<@NotNull PresetSelection> presetConfirmation,
      @Nullable MemoryMapStorage storage, @NotNull BooleanSupplier canceled) {
    requireSupportedWorkflow(sequence);
    if (importedFiles.isEmpty()) {
      throw new IllegalStateException("None of the selected raw data files could be imported.");
    }
    final PolarityType polarity = preclassification.getValue(PreclassificationParameters.polarity)
        .toScanPolaritySelection();
    final List<DataFileStatistics> statistics = RawDataPreparation.computeFileStatistics(
        importedFiles, benchmarkFeatures, storage, polarity);
    if (canceled.getAsBoolean()) {
      return null;
    }

    // There is nothing to rescue if neither pool contains isotope evidence. Avoid offering
    // unrelated preset changes for data that cannot be estimated at all.
    if (statistics.stream().allMatch(
        stat -> stat.featureStatistics().isEmpty() && (stat.rejectedStatistics() == null
            || stat.rejectedStatistics().featureStatistics().isEmpty()))) {
      RawDataPreparation.requireIsotopeSignals(statistics);
    }

    final RawDataAnalysis analysis = RawDataAnalysis.analyze(statistics);
    if (canceled.getAsBoolean()) {
      return null;
    }
    final ParameterEstimationContext presetContext = ParameterEstimationContext.withFittingPresets(
        analysis, sequence, preclassification, presetConfirmation);
    if (canceled.getAsBoolean()) {
      return null;
    }
    final ParameterEstimationContext context = withMs2Noise(presetContext, importedFiles, storage,
        polarity);
    if (canceled.getAsBoolean()) {
      return null;
    }
    // Preset confirmation may select the isotope-supported peaks rejected as too broad for LC.
    RawDataPreparation.requireIsotopeSignals(context.analysis().files());
    return new WizardParameterEstimationResult(context, PreparedParameterSet.prepare(context));
  }

  /**
   * Measures the MS2 noise of narrow sliding window DIA data, e.g., ZT Scan, like the MS1 noise,
   * from the isolation windows with the highest TIC per file.
   * <p>
   * decision: only for absolute noise levels. The factor of the lowest signal is a fixed heuristic
   * for both MS levels, there is nothing to measure.
   *
   * @param context the context with the final presets
   * @return the context with the MS2 edge intensities, or the given context for DDA or wide window
   * DIA data
   */
  private static @NotNull ParameterEstimationContext withMs2Noise(
      @NotNull ParameterEstimationContext context, @NotNull List<RawDataFile> importedFiles,
      @Nullable MemoryMapStorage storage, @NotNull PolarityType polarity) {
    if (!context.isDiaWorkflow()
        || context.massDetectorType() != MassDetectorWizardOptions.ABSOLUTE_NOISE_LEVEL) {
      return context;
    }
    // DDA files have no repeating windows, e.g., when mixed files are kept in the DIA workflow
    final Map<RawDataFile, AcquisitionMode> diaFileModes = new LinkedHashMap<>();
    for (final RawDataFile file : importedFiles) {
      final AcquisitionMode fileMode = PresetSelection.acquisitionMode(file);
      if (PresetSelection.isDia(fileMode)) {
        diaFileModes.put(file, fileMode);
      }
    }
    // decision: only narrow sliding windows, e.g., ZT Scan, are measured. Wide windows, e.g., SWATH
    // or MSe, keep the MS2 noise level derived from MS1, also when mixed with narrow windows
    if (diaFileModes.isEmpty() || diaFileModes.containsValue(AcquisitionMode.DIA)) {
      return context;
    }
    // ZTSCAN and NARROW_WINDOW_DIA share one estimate
    final AcquisitionMode mode = diaFileModes.values().iterator().next();
    final double[] edges = RawDataPreparation.computeMs2WindowStatistics(
            List.copyOf(diaFileModes.keySet()), storage, polarity).stream()
        .map(DataFileStatistics::getEdgeIntensities).flatMapToDouble(Arrays::stream).toArray();
    return context.withMs2EdgeIntensities(edges, mode);
  }

  public @NotNull List<DataFileStatistics> statistics() {
    return context.analysis().files();
  }

  public @NotNull InterSampleRtStatistics interSampleRtStatistics() {
    return ParameterEstimators.interSampleRtStatistics(context.analysis());
  }
}
