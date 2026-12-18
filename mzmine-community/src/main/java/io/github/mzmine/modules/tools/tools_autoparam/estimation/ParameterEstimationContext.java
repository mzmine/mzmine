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
import io.github.mzmine.modules.tools.batchwizard.WizardPart;
import io.github.mzmine.modules.tools.batchwizard.WizardSequence;
import io.github.mzmine.modules.tools.batchwizard.subparameters.MassDetectorWizardOptions;
import io.github.mzmine.modules.tools.batchwizard.subparameters.MassSpectrometerWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.WizardStepParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.custom_parameters.WizardMassDetectorNoiseLevels;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.MassSpectrometerWizardParameterFactory;
import io.github.mzmine.modules.tools.batchwizard.subparameters.factories.workflows.WorkflowDIA;
import io.github.mzmine.modules.tools.tools_autoparam.preclassification.PreclassificationParameters;
import io.github.mzmine.modules.tools.tools_autoparam.statistics.RawDataParameterEstimation;
import io.github.mzmine.modules.tools.tools_autoparam.statistics.RawDataPreparation;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.UserParameter;
import java.util.Arrays;
import java.util.function.Predicate;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;

/**
 * Wizard context for interpreting measurements. A DI/FI preset selects the retained broad signals
 * and re-derives their aggregate measurements without repeating signal extraction.
 */
public final class ParameterEstimationContext {

  private static final Logger logger = Logger.getLogger(ParameterEstimationContext.class.getName());

  private final @NotNull RawDataAnalysis analysis;
  private final @NotNull WizardSequence sequence;
  private final @NotNull PresetSelection presetSelection;
  /**
   * Wizard settings fixed for the whole run before the statistics were computed, see
   * {@link PreclassificationParameters}.
   */
  private final @NotNull ParameterSet preclassification;
  /**
   * Edge intensities of the isotope traces in the MS2 scans of the DIA isolation windows with the
   * highest TIC, see {@link RawDataPreparation#computeMs2WindowStatistics}. Empty if not measured.
   */
  private final double @NotNull [] ms2EdgeIntensities;
  /**
   * The DIA acquisition mode the MS2 edges were measured in, decides how the MS2 noise level is
   * derived from them. {@link AcquisitionMode#DDA_OR_MS1_ONLY} if not measured.
   */
  private final @NotNull AcquisitionMode ms2AcquisitionMode;

  private ParameterEstimationContext(@NotNull RawDataAnalysis analysis,
      @NotNull WizardSequence sequence, @NotNull PresetSelection presetSelection,
      @NotNull ParameterSet preclassification) {
    this(analysis.forSequence(sequence), sequence, presetSelection, preclassification,
        new double[0], AcquisitionMode.DDA_OR_MS1_ONLY);
  }

  /**
   * @param analysis already adapted to the sequence, see {@link RawDataAnalysis#forSequence}
   */
  private ParameterEstimationContext(@NotNull RawDataAnalysis analysis,
      @NotNull WizardSequence sequence, @NotNull PresetSelection presetSelection,
      @NotNull ParameterSet preclassification, double @NotNull [] ms2EdgeIntensities,
      @NotNull AcquisitionMode ms2AcquisitionMode) {
    this.analysis = analysis;
    this.sequence = sequence;
    this.presetSelection = presetSelection;
    this.preclassification = preclassification;
    this.ms2EdgeIntensities = Arrays.stream(ms2EdgeIntensities).filter(Double::isFinite)
        .filter(value -> value > 0d).sorted().toArray();
    this.ms2AcquisitionMode = ms2AcquisitionMode;
  }

  /**
   * @param ms2EdgeIntensities edge intensities of the isotope traces in the MS2 scans of the DIA
   *                           isolation windows with the highest TIC per file
   * @param ms2AcquisitionMode the DIA acquisition mode of the measured files
   * @return a copy of this context with the MS2 measurements
   */
  public @NotNull ParameterEstimationContext withMs2EdgeIntensities(
      double @NotNull [] ms2EdgeIntensities, @NotNull AcquisitionMode ms2AcquisitionMode) {
    return new ParameterEstimationContext(analysis, sequence, presetSelection, preclassification,
        ms2EdgeIntensities, ms2AcquisitionMode);
  }

  /**
   * @return the sorted positive MS2 edge intensities, empty if the MS2 noise was not measured
   */
  public double @NotNull [] ms2EdgeIntensities() {
    return ms2EdgeIntensities.clone();
  }

  /**
   * @return the DIA acquisition mode the MS2 edges were measured in,
   * {@link AcquisitionMode#DDA_OR_MS1_ONLY} if not measured
   */
  public @NotNull AcquisitionMode ms2AcquisitionMode() {
    return ms2AcquisitionMode;
  }

  /**
   * @return true if the MS2 noise level is measured from the MS2 edges instead of derived from the
   * MS1 noise level, see
   * {@link io.github.mzmine.modules.tools.tools_autoparam.statistics.RawDataParameterEstimation#estimateMs2NoiseLevel}
   */
  public boolean isMs2NoiseMeasured() {
    // the edges are only measured for absolute noise levels, see WizardParameterEstimationResult
    return ms2EdgeIntensities.length > 0 && ms2AcquisitionMode == AcquisitionMode.ZTSCAN;
  }

  /**
   * @return true if the sequence uses the DIA workflow
   */
  public boolean isDiaWorkflow() {
    return sequence.get(WizardPart.WORKFLOW).map(WizardStepParameters::getFactory)
        .filter(WorkflowDIA.class::isInstance).isPresent();
  }

  /**
   * Estimates for the presets selected in the sequence without pre-classified settings, i.e., no
   * polarity filter.
   */
  public ParameterEstimationContext(@NotNull RawDataAnalysis analysis,
      @NotNull WizardSequence sequence) {
    this(analysis, sequence, new PreclassificationParameters().cloneParameterSet());
  }

  /**
   * Estimates for the presets selected in the sequence.
   *
   * @param preclassification the settings the statistics were computed with, see
   *                          {@link PreclassificationParameters}
   */
  public ParameterEstimationContext(@NotNull RawDataAnalysis analysis,
      @NotNull WizardSequence sequence, @NotNull ParameterSet preclassification) {
    this(analysis, sequence, PresetSelection.NONE, preclassification);
  }

  /**
   * Offers the ion interface and mass spectrometer presets that fit the raw data, see
   * {@link PresetSelection}, and estimates for them if confirmed. The context sequence is then a
   * copy with the default parameters of the new presets.
   *
   * @param sequence          the wizard sequence, is not modified
   * @param preclassification the settings the statistics were computed with, see
   *                          {@link PreclassificationParameters}
   * @param confirmation      called with the fitting presets if they differ from the sequence,
   *                          returns true to estimate for them. Usually asks the user and switches
   *                          the wizard.
   */
  public static @NotNull ParameterEstimationContext withFittingPresets(
      @NotNull RawDataAnalysis analysis, @NotNull WizardSequence sequence,
      @NotNull ParameterSet preclassification,
      @NotNull Predicate<@NotNull PresetSelection> confirmation) {
    analysis = analysis.forSequence(sequence);
    final PresetSelection fitting = PresetSelection.select(analysis, sequence);
    // also reaches headless runs, which never confirm
    if (fitting.hasWarnings()) {
      logger.warning("Check the wizard presets for the raw data:\n" + fitting.describeWarnings());
    }
    if (fitting.isEmpty() || !confirmation.test(fitting)) {
      return new ParameterEstimationContext(analysis, sequence, preclassification);
    }
    final WizardSequence estimationSequence = sequence.copy();
    fitting.applyDefaultPresets(estimationSequence);
    return new ParameterEstimationContext(analysis, estimationSequence, fitting, preclassification);
  }

  /**
   * @return the wizard settings fixed before the statistics were computed, see
   * {@link PreclassificationParameters}
   */
  public @NotNull ParameterSet preclassification() {
    return preclassification;
  }

  /**
   * @return the presets that were switched to in {@link #sequence()} to fit the raw data
   */
  public @NotNull PresetSelection presetSelection() {
    return presetSelection;
  }

  public @NotNull MassDetectorWizardOptions massDetectorType() {
    return sequence.get(WizardPart.MS)
        .map(step -> step.getValue(MassSpectrometerWizardParameters.massDetectorOption))
        .map(WizardMassDetectorNoiseLevels::getValueType)
        .orElseGet(() -> RawDataParameterEstimation.inferMassDetectorType(analysis.files()));
  }

  public boolean lowResolution() {
    return sequence.get(WizardPart.MS).map(WizardStepParameters::getFactory)
        .map(MassSpectrometerWizardParameterFactory.LOW_RES::equals).orElse(false);
  }

  public <T> @NotNull T preset(@NotNull WizardPart part, @NotNull UserParameter<T, ?> parameter) {
    return sequence.get(part).map(WizardStepParameters::createDefaultParameterPreset)
        .map(step -> step.getValue(parameter)).orElseThrow(() -> new IllegalArgumentException(
            "No preset default for " + part + ": " + parameter.getName()));
  }

  public @NotNull RawDataAnalysis analysis() {
    return analysis;
  }

  public @NotNull WizardSequence sequence() {
    return sequence;
  }

}
