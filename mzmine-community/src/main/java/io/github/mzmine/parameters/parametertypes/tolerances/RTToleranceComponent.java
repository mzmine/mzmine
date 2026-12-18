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
package io.github.mzmine.parameters.parametertypes.tolerances;

import io.github.mzmine.javafx.components.formatters.FormatDoubleStringConverter;
import io.github.mzmine.javafx.validation.DecorationTargetProvider;
import io.github.mzmine.main.ConfigService;
import java.text.NumberFormat;
import java.text.ParsePosition;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.util.StringConverter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 *
 */
public class RTToleranceComponent extends HBox implements DecorationTargetProvider {

  private final ObservableList<RTTolerance.Unit> toleranceTypes;
  private final NumberFormat rtFormat = ConfigService.getConfiguration().getGuiFormats()
      .rtFormat();
  // keeps every digit like DoubleComponent, a display rounding would turn 0.004 min into 0
  private final FormatDoubleStringConverter display = FormatDoubleStringConverter.forEditing(
      rtFormat);
  private final StringConverter<Double> converter = new StringConverter<>() {
    @Override
    public @NotNull String toString(@Nullable Double value) {
      return display.toString(value);
    }

    @Override
    public @Nullable Double fromString(@Nullable String text) {
      return parse(text);
    }
  };
  private final TextFormatter<Double> textFormatter = new TextFormatter<>(converter);
  private final TextField toleranceField;
  private final ComboBox<RTTolerance.Unit> toleranceType;

  public RTToleranceComponent(ObservableList<RTTolerance.Unit> rtToleranceTypes) {
    this.toleranceTypes = FXCollections.observableArrayList(rtToleranceTypes);

    setSpacing(5);
    toleranceField = new TextField();
    toleranceField.setPrefColumnCount(6);
    toleranceField.setTextFormatter(textFormatter);

    toleranceType = new ComboBox<>(toleranceTypes);
    toleranceType.getSelectionModel().select(0);

    getChildren().addAll(toleranceField, toleranceType);
  }

  public RTTolerance getValue() {
    final RTTolerance.Unit selectedUnit = toleranceType.getValue();
    // the text is shown in the RT format for every unit, so it is parsed the same way
    try {
      final Double tolerance = converter.fromString(toleranceField.getText());
      return tolerance == null ? null : new RTTolerance(tolerance.floatValue(), selectedUnit);
    } catch (RuntimeException e) {
      return null;
    }
  }

  public void setValue(@Nullable RTTolerance value) {
    if (value == null) {
      toleranceField.setText("");
      toleranceType.getSelectionModel().select(0);
      return;
    }

    toleranceType.setValue(value.getUnit());
    // decision: the float's shortest decimal, widening it directly shows 0.0255f as 0.025499999...
    final double tolerance = Double.parseDouble(Float.toString(value.getTolerance()));
    toleranceField.setText(display.toString(tolerance));
  }

  /**
   * Reads the whole text: scientific notation like 1e-2, or the RT format with its decimal
   * separator, e.g., 0,0255. A text that only starts with a number, e.g., 1foo, is invalid.
   *
   * @param text the field text
   * @return the tolerance, null for an empty text
   * @throws IllegalArgumentException if the text is not a finite number
   */
  private @Nullable Double parse(@Nullable String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    final String trimmed = text.trim();
    double value;
    try {
      value = Double.parseDouble(trimmed);
    } catch (NumberFormatException e) {
      final ParsePosition position = new ParsePosition(0);
      final Number number = ((NumberFormat) rtFormat.clone()).parse(trimmed, position);
      if (number == null || position.getIndex() != trimmed.length()) {
        throw new IllegalArgumentException("Not a number: " + text);
      }
      value = number.doubleValue();
    }
    if (!Double.isFinite(value)) {
      throw new IllegalArgumentException("Not a finite number: " + text);
    }
    return value;
  }

  public void setToolTipText(String toolTip) {
    toleranceField.setTooltip(new Tooltip(toolTip));
  }

  @Override
  public @NotNull Node getDecorationTarget() {
    return toleranceField;
  }
}
