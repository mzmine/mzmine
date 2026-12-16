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
import io.github.mzmine.modules.MZmineProcessingStep;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.UserParameter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.logging.Logger;
import javafx.fxml.FXMLLoader;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.Priority;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Element;

/**
 * Batch queue parameter.
 */
public class BatchQueueParameter implements UserParameter<BatchQueue, AnchorPane> {

  private static final Logger logger = Logger.getLogger(BatchQueueParameter.class.getName());
  private BatchQueue value;

  private BatchComponentController controller;
  // last error messages
  private final List<String> lastParsingErrorMessages = new ArrayList<>();

  /**
   * Create the parameter.
   */
  public BatchQueueParameter() {
    this(List.of());
  }

  private BatchQueueParameter(List<String> lastParsingErrorMessages) {
    this.lastParsingErrorMessages.addAll(lastParsingErrorMessages);
    value = null;
  }


  @Override
  public String getName() {
    return "Batch queue";
  }

  @Override
  public String getDescription() {
    return "Please add and configure individual batch steps";
  }

  @Override
  public AnchorPane createEditingComponent() {
    final String fxml = "BatchComponent.fxml";
    FXMLLoader loader = new FXMLLoader(getClass().getResource(fxml));
    try {
      AnchorPane pane = loader.load();
      controller = loader.getController();
      return pane;
    } catch (IOException e) {
      logger.log(java.util.logging.Level.WARNING,
          "Failed to load FXML '" + fxml + "' for editing component.", e);
    }

    return new AnchorPane();
  }

  @Override
  public Priority getComponentVgrowPriority() {
    return Priority.ALWAYS;
  }

  @Override
  public BatchQueue getValue() {
    return value;
  }

  @Override
  public void setValue(final BatchQueue newValue) {
    value = newValue;
  }

  @Override
  public void setValueFromComponent(final AnchorPane component) {
    if (controller == null) {
      return;
    }
    setValue(controller.getValue());
  }

  @Override
  public void setValueToComponent(final AnchorPane component, final BatchQueue newValue) {
    if (controller == null) {
      return;
    }
    controller.setValue(newValue);
  }

  @Override
  public BatchQueueParameter cloneParameter() {
    // copy over parsing errors
    final BatchQueueParameter copy = new BatchQueueParameter(lastParsingErrorMessages);
    copy.setValue(value != null ? value.clone() : null);
    return copy;
  }

  @Override
  public boolean valueEquals(@Nullable final Parameter<?> that) {
    if (!(that instanceof BatchQueueParameter thatParameter)) {
      return false;
    }

    final BatchQueue thatValue = thatParameter.getValue();
    if (value == thatValue) {
      return true;
    }
    if (value == null || thatValue == null || value.size() != thatValue.size()) {
      return false;
    }

    for (int i = 0; i < value.size(); i++) {
      if (!ParameterUtils.equalValues(value.get(i), thatValue.get(i), false, false)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Checks the parameters of all batch steps. This method must not open dialogs because it is also
   * called by the live component validation of the parameter setup pane on every change of the
   * queue, e.g., when steps are moved. Plausibility warnings of
   * {@link BatchUtils#checkBatchParameters(MZmineProject, BatchQueue)} are confirmed by the user in
   * {@link BatchModeParameterSetupDialog} when checking or starting the batch and only logged in
   * headless mode.
   *
   * @param project       other project dependent parameters are checked against this project
   * @param errorMessages collects the error messages
   * @return true if all step parameters are valid
   */
  @Override
  public boolean checkValue(@NotNull final MZmineProject project,
      @NotNull final Collection<String> errorMessages) {

    boolean allParamsOK = true;
    if (value == null) {

      // Parameters not set.
      errorMessages.add(getName() + " is not set");
      allParamsOK = false;

    } else {

      List<String> newErrors = new ArrayList<>();
      // Check each step.
      for (final MZmineProcessingStep<?> batchStep : value) {

        // Check step's parameters.
        final ParameterSet params = batchStep.getParameterSet();
        if (params == null) {
          continue;
        }

        if (!params.checkParameterValues(project, newErrors, true)) {
          allParamsOK = false;
        }

        if (!newErrors.isEmpty()) {
          // add module name and
          errorMessages.add("\n%s (step %d):".formatted(batchStep.getModule().getName(),
              value.indexOf(batchStep) + 1));
          errorMessages.addAll(newErrors);
          newErrors.clear();
        }
      }

      // do meta checks through all parameters
      // check min samples filter
      // decision: plausibility warnings never fail the check. The GUI asks for confirmation in
      // BatchModeParameterSetupDialog, in CLI mode we only log them and continue with the batch
      if (!DesktopService.isGUI()) {
        String warning = BatchUtils.checkBatchParameters(project, value);
        if (warning != null) {
          logger.warning(warning);
          errorMessages.add(warning);
        }
      }
    }

    return allParamsOK;
  }

  @Override
  public void loadValueFromXML(@NotNull MZmineProject project, @NotNull Element xmlElement) {
    lastParsingErrorMessages.clear();
    // if modules are missing (false) fail it and do not set the parameters
    value = BatchQueue.loadFromXml(project, xmlElement, lastParsingErrorMessages, false);
    // do not log warnings here it's called on startup of mzmine
  }

  @Override
  public void saveValueToXML(@NotNull MZmineProject project, @NotNull Element xmlElement) {
    if (value != null) {
      value.saveToXml(project, xmlElement);
    }
  }

  /**
   * The last error messages from parsing
   *
   * @return
   */
  @NotNull
  public List<String> getLastParsingErrorMessages() {
    return lastParsingErrorMessages;
  }

  public BatchComponentController getController() {
    return controller;
  }
}
