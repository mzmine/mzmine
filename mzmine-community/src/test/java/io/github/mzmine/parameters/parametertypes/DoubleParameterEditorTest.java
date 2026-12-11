package io.github.mzmine.parameters.parametertypes;

import io.github.mzmine.javafx.concurrent.threading.FxThread;
import java.awt.GraphicsEnvironment;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DoubleParameterEditorTest {

  @BeforeAll
  static void initFx() {
    if (GraphicsEnvironment.isHeadless() && System.getProperty("glass.platform") == null) {
      System.setProperty("glass.platform", "Headless");
    }
    FxThread.initJavaFx();
  }

  @Test
  void acceptingAnUntouchedFieldPreservesTheThreshold() throws Exception {
    Assertions.assertEquals(175.0, roundTrip("0.0E0", Locale.US, 175.0, null));
  }

  @Test
  void acceptingAnEditedFieldPreservesTheEnteredThreshold() throws Exception {
    Assertions.assertEquals(225.0, roundTrip("0.0E0", Locale.US, 175.0, "225"));
  }

  @Test
  void acceptingALocalizedPercentagePreservesFractionAndUnits() throws Exception {
    Assertions.assertEquals(0.12345, roundTrip("0.0%", Locale.GERMANY, 0.1, "12,345%"));
  }

  @Test
  void acceptingATinyValuePreservesSignificantDigitsWithAFixedDecimalFormat() throws Exception {
    final double value = 1.2345678901234567E-20;
    Assertions.assertEquals(value, roundTrip("0.000", Locale.US, value, null));
  }

  @Test
  void acceptingAPercentagePreservesTheExactDoubleAcrossScaling() throws Exception {
    final double value = 0.9471949176631939;
    Assertions.assertEquals(value, roundTrip("0.0%", Locale.US, value, null));
  }

  /**
   * Populates and accepts a parameter editor as the settings dialog does.
   *
   * @param pattern display format of the parameter
   * @param locale locale used to format and parse the field
   * @param initialValue value prefilled in the editor
   * @param edit text entered by the user, or null to leave the field untouched
   * @return the accepted parameter value
   */
  private static double roundTrip(final @NotNull String pattern, final @NotNull Locale locale,
      final double initialValue, final @Nullable String edit) throws Exception {
    final var task = new FutureTask<Double>(() -> {
      final var format = new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(locale));
      final String displayPattern = format.toPattern();
      final var exactParser = (DecimalFormat) format.clone();
      exactParser.setParseBigDecimal(true);
      final var parameter = new DoubleParameter("Threshold", "", format, 0.0);
      final var editor = parameter.createEditingComponent();
      parameter.setValue(initialValue);
      parameter.setValueToComponent(editor, parameter.getValue());
      final var field = editor.getTextField();
      if (edit != null) {
        field.replaceText(0, field.getLength(), edit);
        parameter.setValueFromComponent(editor);
        Assertions.assertEquals(exactParser.parse(edit).doubleValue(), parameter.getValue(),
            "An immediate OK must read the entered text before the delayed commit");
      }
      field.commitValue();
      parameter.setValueFromComponent(editor);
      Assertions.assertEquals(displayPattern, format.toPattern());
      Assertions.assertEquals(parameter.getValue(), editor.valueProperty().getValue());
      Assertions.assertEquals(parameter.getValue(),
          exactParser.parse(field.getText()).doubleValue(),
          "The editable text must show the value that OK applies");
      return parameter.getValue();
    });
    Platform.runLater(task);
    return task.get(10, TimeUnit.SECONDS);
  }
}
