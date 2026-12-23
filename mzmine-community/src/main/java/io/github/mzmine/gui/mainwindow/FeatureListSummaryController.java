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

package io.github.mzmine.gui.mainwindow;

import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.FeatureList.FeatureListAppliedMethod;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.javafx.mvci.FxController;
import io.github.mzmine.javafx.mvci.FxViewBuilder;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.MZmineProcessingStep;
import io.github.mzmine.modules.batchmode.BatchModeModule;
import io.github.mzmine.modules.batchmode.BatchModeParameters;
import io.github.mzmine.modules.batchmode.BatchQueue;
import io.github.mzmine.modules.dataprocessing.filter_featurelistpreferences.FeatureListPreferencesModule;
import io.github.mzmine.modules.impl.MZmineProcessingStepImpl;
import io.github.mzmine.modules.tools.PlaceholderModule;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.EmbeddedParameterSet;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesParameter;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelection;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelectionType;
import io.github.mzmine.util.ExitCode;
import java.io.BufferedWriter;
import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class FeatureListSummaryController extends FxController<FeatureListSummaryModel> {

  private static final Logger logger = Logger.getLogger(
      FeatureListSummaryController.class.getName());

  private final FeatureListSummaryViewBuilder viewBuilder;

  public FeatureListSummaryController() {
    super(new FeatureListSummaryModel());
    viewBuilder = new FeatureListSummaryViewBuilder(model, this::setFeatureListPreferences,
        this::setAsBatchQueue, this::exportRecord);
  }

  public static @NotNull String parameterToString(@NotNull final Parameter<?> parameter,
      @Nullable final String prefix) {
    String name = parameter.getName();
    Object value = parameter.getValue();
    StringBuilder sb = new StringBuilder();
    if (prefix != null) {
      sb.append(prefix);
    }
    sb.append(name);
    sb.append(":\t");
    if (value == null) {
      sb.append("<not set>");
    } else if (value.getClass().isArray()) {
      sb.append(Arrays.toString((Object[]) value));
    } else {
      sb.append(value.toString());
    }
    if (parameter instanceof EmbeddedParameterSet embedded) {
      final ParameterSet parameterSet = embedded.getEmbeddedParameters();
      // null for a module options combo without a selected option, e.g., an option removed after
      // the project was saved
      if (parameterSet != null) {
        for (Parameter<?> parameter1 : parameterSet.getParameters()) {
          sb.append("\n\t");
          sb.append(parameterToString(parameter1, prefix != null ? prefix + "\t" : "\t"));
        }
      }
    }
    if (parameter instanceof OptionalParameter) {
      sb.append("\t(");
      sb.append(((OptionalParameter<?>) parameter).getEmbeddedParameter().getValue());
      sb.append(")");
    }
    return sb.toString();
  }

  @Override
  protected @NotNull FxViewBuilder<FeatureListSummaryModel> getViewBuilder() {
    return viewBuilder;
  }

  public void setFeatureList(@Nullable ModularFeatureList featureList) {
    onGuiThread(() -> {
      clearModel();
      if (featureList == null) {
        return;
      }

      model.setFeatureList(featureList);
      model.setTitle(featureList.getName());
      model.setNumRowsLabel("Number of Rows");
      model.setNumRows(String.valueOf(featureList.getNumberOfRows()));
      model.setNumAnnotatedLabel("Annotated rows");
      model.setNumAnnotated(String.valueOf(countAnnotatedRows(featureList)));
      model.setCreatedLabel("Date created");
      model.setCreated(featureList.getDateCreated());
      model.getAppliedMethods().setAll(featureList.getAppliedMethods());
    });
  }

  public void setRawDataFile(@Nullable RawDataFile file) {
    onGuiThread(() -> {
      clearModel();
      if (file == null) {
        return;
      }

      model.setTitle(file.getName());
      model.setNumRowsLabel("Number of scans");
      model.setNumRows(String.valueOf(file.getNumOfScans()));
      model.setNumAnnotatedLabel("Number of MSn scans");
      model.setNumAnnotated(String.valueOf(countMsnScans(file)));
      model.setCreatedLabel("File path");
      model.setCreated(file.getAbsolutePath());
      model.getAppliedMethods().setAll(file.getAppliedMethods());
    });
  }

  public void clear() {
    onGuiThread(this::clearModel);
  }

  private void clearModel() {
    // preferences only apply to a feature list, not to a raw data file summary
    model.setFeatureList(null);
    model.setTitle("None selected");
    model.setNumRowsLabel("Number of Rows");
    model.setNumRows("");
    model.setNumAnnotatedLabel("Annotated rows");
    model.setNumAnnotated("");
    model.setCreatedLabel("Date created");
    model.setCreated("");
    model.getAppliedMethods().clear();
  }

  /**
   * @return the number of rows with any annotation, based on the rows themselves and not on a
   * potential compound database table.
   */
  private long countAnnotatedRows(@NotNull ModularFeatureList featureList) {
    return featureList.getRows().stream().filter(FeatureListRow::isIdentified).count();
  }

  /**
   * @return the number of MSn scans (MS level > 1) in the raw data file.
   */
  private long countMsnScans(@NotNull RawDataFile file) {
    return file.stream().filter(scan -> scan.getMSLevel() > 1).count();
  }

  /**
   * Opens the same setup dialog as the feature list context menu, preloaded with the preferences of
   * the shown feature list.
   */
  void setFeatureListPreferences() {
    final ModularFeatureList featureList = model.getFeatureList();
    if (featureList == null) {
      return;
    }
    FeatureListPreferencesModule.showSetupAndApply(List.of(featureList));
  }

  void setAsBatchQueue() {

    BatchQueue queue = new BatchQueue();

    List<String> warnings = new ArrayList<>();
    final List<FeatureListAppliedMethod> appliedMethods = model.getAppliedMethods();
    for (FeatureListAppliedMethod item : appliedMethods) {
      if (item == null) {
        logger.info("Skipping module ???, cannot find module class. Was it renamed?");
        continue;
      }
      if (item.getModule() instanceof MZmineProcessingModule) {
        ParameterSet parameterSet = item.getParameters().cloneParameterSet();
        setSelectionToLastBatchStep(parameterSet);
        MZmineProcessingStep<MZmineProcessingModule> step = new MZmineProcessingStepImpl(
            item.getModule(), parameterSet);
        queue.add(step);
      } else {
        logger.warning(() -> "Cannot add module " + item.getModule() + " as a batch step because "
            + "it is not an instance of MZmineProcessingModule.");
        if (item.getModule() instanceof PlaceholderModule) {
          warnings.add("""
              Module at position %d (%s - %s) does not exist in this mzmine version.
              It may have been replaced by a newer version. Reproducing the previous results with \
              this batch requires manual addition of the replacement module.""".formatted(
              appliedMethods.indexOf(item), item.toString(), item.getDescription()));
        } else {
          warnings.add("""
              Module at position %d (%s) cannot be executed in batch mode.
              Executing this batch will not lead to exactly the same results.
              """.formatted(appliedMethods.indexOf(item), item.getModule().getName()));
        }
      }
    }

    if (!warnings.isEmpty()) {
      final boolean isOk = DialogLoggerUtil.showDialogYesNo("Warning",
          new StringBuilder(warnings.stream().collect(Collectors.joining("\n"))).append(
              "\n\n Do you wish to continue anyway?").toString());
      if (!isOk) {
        return;
      }
    }

    boolean result = DialogLoggerUtil.showDialogYesNo("Overwriting batch?",
        "Warning: This will overwrite the current batch queue.\nDo you wish to continue?");

    if (!result) {
      return;
    }

    BatchModeParameters batchModeParameters = (BatchModeParameters) MZmineCore.getConfiguration()
        .getModuleParameters(BatchModeModule.class);
    batchModeParameters.getParameter(BatchModeParameters.batchQueue).setValue(queue);

    if (batchModeParameters.showSetupDialog(true) == ExitCode.OK) {
      MZmineCore.runMZmineModule(BatchModeModule.class, batchModeParameters.cloneParameterSet());
    }
  }

  private void setSelectionToLastBatchStep(ParameterSet parameters) {
    for (Parameter<?> parameter : parameters.getParameters()) {
      if (parameter instanceof FeatureListsParameter) {
        final FeatureListsSelection featureListsSelection = new FeatureListsSelection();
        featureListsSelection.setSelectionType(FeatureListsSelectionType.BATCH_LAST_FEATURELISTS);
        ((FeatureListsParameter) parameter).setValue(featureListsSelection);
      } else if (parameter instanceof RawDataFilesParameter) {
        final RawDataFilesSelection rawDataFilesSelection = new RawDataFilesSelection(
            RawDataFilesSelectionType.BATCH_LAST_FILES);
        ((RawDataFilesParameter) parameter).setValue(rawDataFilesSelection);
      }
    }
  }

  //Export Record
  void exportRecord() {
    boolean result = DialogLoggerUtil.showDialogYesNo("Export Feature Summary?",
        "Export Feature Summary List\nDo you wish to continue?");
    if (!result) {
      return;
    }
    FileChooser fc = new FileChooser();
    fc.getExtensionFilters()
        .addAll(new FileChooser.ExtensionFilter("comma-separated values", "*.csv"),
            new FileChooser.ExtensionFilter("All File", "*.*"));
    fc.setTitle("Save Feature List Summary");
    File file = fc.showSaveDialog(new Stage());
    try {
      BufferedWriter writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8);
      PrintWriter pw = new PrintWriter(writer);
      for (FeatureListAppliedMethod item : model.getAppliedMethods()) {
        String sb = item.getDescription();
        //StringBuilder sb = new StringBuilder(item.getDescription());
        pw.println(sb);
        ParameterSet parameterSet = item.getParameters();
        for (Parameter<?> parameter : parameterSet.getParameters()) {
          pw.println(parameterToString(parameter, null));
        }
        pw.println();
      }
      pw.flush();
      pw.close();
    } catch (Exception e) {
      logger.info(e.getMessage());
    }
  }
}
