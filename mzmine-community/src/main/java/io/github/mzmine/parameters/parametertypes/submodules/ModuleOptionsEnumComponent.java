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

package io.github.mzmine.parameters.parametertypes.submodules;

import io.github.mzmine.javafx.components.factories.FxButtons;
import io.github.mzmine.javafx.components.factories.FxComboBox;
import io.github.mzmine.javafx.components.factories.FxLabels;
import io.github.mzmine.parameters.EmbeddedParameterComponentProvider;
import io.github.mzmine.parameters.EstimatedComponentHeightProvider;
import io.github.mzmine.parameters.EstimatedComponentWidthProvider;
import io.github.mzmine.parameters.FullColumnComponent;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.dialogs.ParameterSetupPane;
import io.github.mzmine.util.DescriptionProvider;
import io.github.mzmine.util.StringUtils;
import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.stream.Collectors;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.util.Duration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 *
 */
public class ModuleOptionsEnumComponent<EnumType extends Enum<EnumType> & ModuleOptionsEnum> extends
    BorderPane implements EstimatedComponentHeightProvider, EstimatedComponentWidthProvider,
    FullColumnComponent, EmbeddedParameterComponentProvider {

  private static final double TOOLTIP_MAX_WIDTH = 600;
  // same as the parameter labels in the ParameterGridLayout
  private static final Duration TOOLTIP_SHOW_DURATION = Duration.seconds(300);

  private final ComboBox<EnumType> combo;
  private final Label nameLabel;

  protected final Map<EnumType, ParameterSetupPane> paramPanesMap;
  protected @Nullable ParameterSetupPane paramPane;
  private final BooleanProperty hidden = new SimpleBooleanProperty(false);
  private final DoubleProperty estimatedHeightProperty = new SimpleDoubleProperty(0);
  private final DoubleProperty estimatedWidthProperty = new SimpleDoubleProperty(0);
  private final ObjectProperty<EnumType> selectedValue = new SimpleObjectProperty<>();
  protected final FlowPane topPane;
  @Nullable
  private Runnable onSubParametersChanged = null;

  /**
   * @param name          name of the parameter shown as label
   * @param description   description of the parameter, shown as tooltip together with the
   *                      descriptions of all options that implement {@link DescriptionProvider}
   * @param parametersMap the options and their parameters
   * @param startValue    the initially selected option, null if no option is selected (e.g.,
   *                      after loading a removed option)
   * @param alwaysOpen    if the parameters of the selected option are always shown
   */
  public ModuleOptionsEnumComponent(@NotNull final String name, @Nullable final String description,
      @NotNull final EnumMap<EnumType, ParameterSet> parametersMap,
      @Nullable final EnumType startValue, final boolean alwaysOpen) {
    super();
    this.selectedValue.set(startValue);
    combo = FxComboBox.createComboBox(null, parametersMap.keySet(), this.selectedValue);

    // create all parameter panes - this is important to keep listeners to components alive and stable
    paramPanesMap = parametersMap.entrySet().stream().collect(Collectors.toMap(Entry::getKey,
        e -> ParameterSetupPane.createEmbedded(true, e.getValue(), () -> {
          if (onSubParametersChanged != null) {
            // option to pass change events up the chain
            onSubParametersChanged.run();
          }
        })));

    BorderPane paramHolder = new BorderPane();
    // selection changes creates a new parameter pane
    this.selectedValue.subscribe((newValue) -> {
      if (paramPane != null) {
        // reflect parameters values
        paramPane.updateParameterSetFromComponents();
      }

      // use internal parameter pane
      paramPane = paramPanesMap.get(newValue);
      paramHolder.setCenter(paramPane);

      // parameters have changed already due to change of selected option
      if (onSubParametersChanged != null) {
        onSubParametersChanged.run();
      }

      final boolean visiblePane = paramPane != null && !paramPane.getComponents().isEmpty();
      paramHolder.setVisible(visiblePane);
      paramHolder.setManaged(visiblePane);

      // estimate new height
      var params = visiblePane && !hidden.get() ? paramPane.getParametersAndComponents().size() : 0;
      setEstimatedHeight(params);

      setEstimatedDefaultWidth(params == 0);

      var parent = getParent();
      if (parent != null) {
        parent.layout();
      }
    });

    paramHolder.setBottom(new Separator(Orientation.HORIZONTAL));

    ToggleButton setButton = FxButtons.createToggleButton("Show", "Hide", hidden);
    // not shown if pane has no components
    setButton.visibleProperty().bind(paramHolder.visibleProperty());
    // auto show paramPane
    centerProperty().bind(hidden.map(hidden -> hidden ? null : paramHolder));

    hidden.subscribe(newValue -> {
      var paramPane = getEmbeddedParameterPane();
      if (paramPane == null) {
        return;
      }
      // estimate new height
      var params = newValue ? 0 : paramPane.getParametersAndComponents().size();
      setEstimatedHeight(params);

      setEstimatedDefaultWidth(params == 0);

      onViewStateChange(newValue);
    });

    if (parametersMap.size() == 1 && parametersMap.containsKey(startValue)
        && startValue == selectedValue.get()) {
      nameLabel = FxLabels.newBoldLabel(name + ":");
      topPane = new FlowPane(5, 5, nameLabel,
          FxLabels.newItalicLabel(selectedValue.get().toString()));
    } else {
      nameLabel = FxLabels.newBoldLabel(name);
      topPane = new FlowPane(5, 5, nameLabel, combo);
    }

    setToolTipText(DescriptionProvider.describeWithOptions(description, parametersMap.keySet()));

    if (!alwaysOpen) {
      topPane.getChildren().add(setButton);
    }

    setTop(topPane);
  }

  public void onViewStateChange(final boolean hidden) {

  }

  public ParameterSetupPane getEmbeddedParameterPane() {
    return paramPane;
  }

  public @NotNull Collection<Node> getComponents() {
    return paramPane.getParametersAndComponents().values();
  }

  @Override
  @Nullable
  public Map<String, Node> getParametersAndComponents() {
    return paramPane == null ? null : paramPanesMap.values().stream()
        .flatMap(pane -> pane.getParametersAndComponents().entrySet().stream())
        .collect(Collectors.toMap(Entry::getKey, Entry::getValue));
  }


  /**
   * @return the selected option, null if no option is selected (e.g., after loading a removed
   * option)
   */
  public @Nullable EnumType getValue() {
    return selectedValue.getValue();
  }

  /**
   * @param selected the selected option, null if no option is selected (e.g., after loading a
   *                 removed option)
   * @param embedded the parameters of the selected option
   */
  public void setSelectedValue(@Nullable final EnumType selected,
      @Nullable final ParameterSet embedded) {
    final ParameterSetupPane pane = paramPanesMap.get(selected);
    if (pane != null && embedded != null) {
      pane.setParameterValuesToComponents(embedded);
    }
    selectedValue.setValue(selected);
  }

  /**
   * Sets the tooltip on the name label and the options combo box. A blank text removes the
   * tooltips.
   *
   * @param toolTip the tooltip text
   */
  public void setToolTipText(@Nullable final String toolTip) {
    if (StringUtils.isBlank(toolTip)) {
      nameLabel.setTooltip(null);
      combo.setTooltip(null);
      return;
    }
    nameLabel.setTooltip(createTooltip(toolTip));
    combo.setTooltip(createTooltip(toolTip));
  }

  /**
   * @param text the tooltip text
   * @return a tooltip that wraps long text and stays open long enough to read option descriptions
   */
  private static @NotNull Tooltip createTooltip(@NotNull final String text) {
    final Tooltip tooltip = new Tooltip(text);
    tooltip.setWrapText(true);
    tooltip.setMaxWidth(TOOLTIP_MAX_WIDTH);
    tooltip.setShowDuration(TOOLTIP_SHOW_DURATION);
    return tooltip;
  }

  public void setParameterValuesToComponents() {
    if (paramPane != null) {
      paramPane.setParameterValuesToComponents();
    }
  }

  public void updateParameterSetFromComponents() {
    if (paramPane != null) {
      paramPane.updateParameterSetFromComponents();
    }
  }

  /**
   * Sets the values of the components of the shown option to the parameters
   *
   * @param parameters the parameters of the selected option
   */
  public void updateParameterSetFromComponents(@NotNull final ParameterSet parameters) {
    if (paramPane != null) {
      paramPane.updateParameterSetFromComponents(parameters);
    }
  }

  @Override
  public DoubleProperty estimatedHeightProperty() {
    return estimatedHeightProperty;
  }

  @Override
  public DoubleProperty estimatedWidthProperty() {
    return estimatedWidthProperty;
  }

  public ObjectProperty<EnumType> selectedValueProperty() {
    return selectedValue;
  }

  /**
   * @return the selected option, null if no option is selected (e.g., after loading a removed
   * option)
   */
  public @Nullable EnumType getSelectedValue() {
    return selectedValue.get();
  }

  /**
   * @param onChange is called on parameter changes through the embedded sub parameters
   */
  public void addSubParameterChangedListener(final Runnable onChange) {
    this.onSubParametersChanged = onChange;
  }
}
