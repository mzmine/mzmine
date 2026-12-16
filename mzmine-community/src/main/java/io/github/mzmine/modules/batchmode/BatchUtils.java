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

package io.github.mzmine.modules.batchmode;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.modules.MZmineModule;
import io.github.mzmine.modules.MZmineModuleCategory;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.MZmineProcessingStep;
import io.github.mzmine.modules.batchmode.order.BatchModuleOrderValidator;
import io.github.mzmine.modules.dataprocessing.filter_blanksubtraction.FeatureListBlankSubtractionModule;
import io.github.mzmine.modules.dataprocessing.filter_rowsfilter.RowsFilterModule;
import io.github.mzmine.modules.dataprocessing.filter_rowsfilter.RowsFilterParameters;
import io.github.mzmine.modules.impl.MZmineProcessingStepImpl;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.parametertypes.absoluterelative.AbsoluteAndRelativeInt;
import io.github.mzmine.parameters.parametertypes.filenames.FileNamesParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesParameter;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelection;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelectionType;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class BatchUtils {

  private static final Logger logger = Logger.getLogger(BatchUtils.class.getName());

  private static final Set<String> modulesToExculdeInRawFileChecks = Set.of(
      FeatureListBlankSubtractionModule.class.getName());

  private static final Set<String> modulesToExculdeInFlistChecks = Set.of();

  /**
   * While all parameters may be valid, some choices might not make sense.
   *
   * @param project the batch runs on this project, its data files are already imported
   */
  public static @Nullable String checkBatchParameters(@NotNull final MZmineProject project,
      @NotNull final BatchQueue batch) {
    @NotNull final List<@Nullable String> errors = new ArrayList<>();
    errors.add(checkMinSamplesFilter(project, batch));
    errors.add(checkRawAndFlistParameterSettings(batch));
    errors.add(checkModuleOrder(batch));

    final List<@NotNull String> nonNullErrors = errors.stream().filter(Objects::nonNull).toList();
    return nonNullErrors.isEmpty() ? null : String.join("\n", nonNullErrors);
  }

  /**
   * @return grouped module order warnings, or null if all recommendations are satisfied
   */
  public static @Nullable String checkModuleOrder(@NotNull final BatchQueue batch) {
    return BatchModuleOrderValidator.validateAndFormat(batch);
  }

  /**
   * Shows one confirmation before a programmatically started GUI batch. Headless execution logs the
   * warning and continues because no interactive confirmation is possible.
   *
   * @return false only if a GUI user declines to continue
   */
  public static boolean confirmModuleOrderWarnings(@NotNull final BatchQueue batch) {
    return confirmWarning(checkModuleOrder(batch), "Processing order warnings");
  }

  /**
   * Shows one confirmation for all plausibility warnings of {@link #checkBatchParameters} in GUI
   * mode, e.g., when checking or starting a batch from the batch dialog. Headless execution logs
   * the warning and continues because no interactive confirmation is possible.
   *
   * @param batch the batch queue to check
   * @return false only if a GUI user declines to continue
   */
  public static boolean confirmBatchParameterWarnings(@NotNull final MZmineProject project,
      @NotNull final BatchQueue batch) {
    return confirmWarning(checkBatchParameters(project, batch), "Batch parameter warnings");
  }

  /**
   * @param warning the warning or null if there is nothing to confirm
   * @param title   the dialog title
   * @return false only if a GUI user declines to continue
   */
  private static boolean confirmWarning(@Nullable final String warning,
      @NotNull final String title) {
    if (warning == null) {
      return true;
    }

    logger.warning(warning);
    if (!DesktopService.isGUI()) {
      return true;
    }
    return DialogLoggerUtil.showDialogYesNo(title, """
        %s

        Continue with this batch?""".formatted(warning));
  }

  /**
   * @param project the batch runs on this project, its data files are already imported
   * @return error message if imported files >= min samples filter otherwise null on success
   */
  @Nullable
  public static String checkMinSamplesFilter(@NotNull final MZmineProject project,
      @NotNull final BatchQueue batch) {
    var numFilesImported = getTotalNumImportedFiles(batch, project);

    var minSamplesFilter = batch.findFirst(
            RowsFilterModule.class) // find rows filter and then extract optional sample filter
        .map(params -> params.getEmbeddedParameterValueIfSelectedOrElse(
            RowsFilterParameters.MIN_FEATURE_COUNT, null)).orElse(new AbsoluteAndRelativeInt(0, 0));

    var minSamples = minSamplesFilter.getMaximumValue(numFilesImported);
    if (minSamples > numFilesImported) {
      var filterName = RowsFilterParameters.MIN_FEATURE_COUNT.getName();
      var error = """
          The "%s" parameter in the feature list rows filter step requires %d samples, but mzmine \
          detected that after the import only %d samples may be available and this would lead to empty feature lists.
          Check the feature list rows filter or disregard this message if its a wrong alert.""".formatted(
          filterName, minSamples, numFilesImported);
      return error;
    }
    return null;
  }

  /**
   * @param b       batch
   * @param project if not null, the already imported files of this project are added
   * @return total number of files in import steps, optionally adding existing files
   */
  public static int getTotalNumImportedFiles(final @NotNull BatchQueue b,
      final @Nullable MZmineProject project) {

    // total files to be imported
    int total = streamRawDataImportSteps(b).map(MZmineProcessingStep::getParameterSet)
        .map(params -> {
          if (params == null) {
            return null;
          }
          // first file names parameter should be import of files
          return params.streamForClass(FileNamesParameter.class).findFirst().orElse(null);
        }).filter(Objects::nonNull).mapToInt(FileNamesParameter::numFiles).sum();

    // maybe already imported?
    if (project != null) {
      total += project.getNumberOfDataFiles();
    }
    return total;
  }

  /**
   * All steps that are flagged as {@link MZmineModuleCategory#RAWDATAIMPORT}
   *
   * @param b batch
   * @return stream of raw data import steps
   */
  private static @NotNull Stream<MZmineProcessingStep<MZmineProcessingModule>> streamRawDataImportSteps(
      final @NotNull BatchQueue b) {
    return b.stream()
        .filter(step -> step.getModule().getModuleCategory() == MZmineModuleCategory.RAWDATAIMPORT);
  }

  /**
   * @param batch       the batch
   * @param moduleClass filters for all steps of this module
   * @param parameter   defines the parameter in the module
   * @return number of files in all steps of a specific Module class and a parameter
   */
  public static int getNumFiles(final @NotNull BatchQueue batch,
      @NotNull final Class<? extends MZmineModule> moduleClass,
      final FileNamesParameter parameter) {
    return batch.streamStepParameterSets(moduleClass).map(params -> params.getParameter(parameter))
        .filter(Objects::nonNull).mapToInt(FileNamesParameter::numFiles).sum();
  }

  public static @Nullable String checkRawAndFlistParameterSettings(
      final @NotNull BatchQueue batch) {

    final List<String> errorMessages = new ArrayList<>();

    RawDataFilesSelectionType previousRawFileSelection = null;
    FeatureListsSelectionType previousFlistSelection = null;
    for (int i = 0; i < batch.size(); i++) {
      final MZmineProcessingStep<MZmineProcessingModule> step = batch.get(i);
      final ParameterSet parameters = step.getParameterSet();
      final RawDataFilesSelectionType rawSelection = ParameterUtils.streamParametersDeep(parameters,
              RawDataFilesParameter.class).map(RawDataFilesParameter::getValue)
          .filter(Objects::nonNull)
          .map(RawDataFilesSelection::getSelectionType).findFirst().orElse(null);
      if (rawSelection != null && previousRawFileSelection == null) {
        previousRawFileSelection = rawSelection;
      } else if (previousRawFileSelection != null && rawSelection != null) {
        // if the next step is not applied on last files, but the previous was, something is fishy
        if (previousRawFileSelection == RawDataFilesSelectionType.BATCH_LAST_FILES
            && rawSelection != previousRawFileSelection
            && !isModuleExcludedFromRawFileCheck(step, batch.get(i - 1))) {
          errorMessages.add(
              "Warning: Batch step %d (%s) is applied to a different set of files (%s) than step %d (%s, %s).".formatted(
                  i, batch.get(i - 1).getModule().getName(), previousRawFileSelection.toString(),
                  i + 1, step.getModule().getName(), rawSelection.toString()));
        }
        previousRawFileSelection = rawSelection;
      }

      final FeatureListsSelectionType flistSelection = ParameterUtils.streamParametersDeep(
              parameters, FeatureListsParameter.class).map(FeatureListsParameter::getValue)
          .filter(Objects::nonNull)
          .map(FeatureListsSelection::getSelectionType).findFirst().orElse(null);
      if (flistSelection != null && previousFlistSelection == null) {
        previousFlistSelection = flistSelection;
      } else if (previousFlistSelection != null && flistSelection != null) {
        // if the next step is not applied on last files, but the previous was, something is fishy
        if (previousFlistSelection == FeatureListsSelectionType.BATCH_LAST_FEATURELISTS
            && flistSelection != previousFlistSelection
            && !isModuleExcludedFromFlistCheck(step, batch.get(i - 1))) {
          errorMessages.add(
              "Warning: Batch step %d (%s) is applied on a different set of feature lists (%s) than step %d (%s, %s).".formatted(
                  i, batch.get(i - 1).getModule().getName(), previousFlistSelection.toString(),
                  i + 1, step.getModule().getName(), flistSelection.toString()));
        }
        previousFlistSelection = flistSelection;
      }
    }
    return errorMessages.isEmpty() ? null
        : errorMessages.stream().collect(Collectors.joining("\n\n"));
  }

  /**
   * Clone a step, also clones the internal ParameterSet
   */
  @NotNull
  public static MZmineProcessingStep<MZmineProcessingModule> cloneStep(
      @NotNull final MZmineProcessingStep<MZmineProcessingModule> step) {
    final ParameterSet clonedParams = step.getParameterSet().cloneParameterSet();
    return new MZmineProcessingStepImpl<>(step.getModule(), clonedParams);
  }

  private static boolean isModuleExcludedFromFlistCheck(MZmineProcessingStep<?> stepA,
      MZmineProcessingStep<?> stepB) {
    return modulesToExculdeInFlistChecks.contains(stepA.getModule().getClass().getName())
        || modulesToExculdeInFlistChecks.contains(stepB.getModule().getClass().getName());
  }

  private static boolean isModuleExcludedFromRawFileCheck(MZmineProcessingStep<?> stepA,
      MZmineProcessingStep<?> stepB) {
    return modulesToExculdeInRawFileChecks.contains(stepA.getModule().getClass().getName())
        || modulesToExculdeInRawFileChecks.contains(stepB.getModule().getClass().getName());
  }
}
