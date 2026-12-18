package io.github.mzmine.parameters.parametertypes.tolerances;

import io.github.mzmine.javafx.concurrent.threading.FxThread;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance.Unit;
import java.awt.GraphicsEnvironment;
import java.math.BigDecimal;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.control.TextField;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class RTToleranceComponentTest {

  @BeforeAll
  static void initFx() {
    if (GraphicsEnvironment.isHeadless() && System.getProperty("glass.platform") == null) {
      System.setProperty("glass.platform", "Headless");
    }
    FxThread.initJavaFx();
  }

  /**
   * @return the field text and the value read back, after setting and committing the value
   */
  private static @NotNull String roundTrip(@NotNull RTTolerance value) throws Exception {
    final var task = new FutureTask<String>(() -> {
      final var parameter = new RTToleranceParameter("FWHM", "",
          FXCollections.observableArrayList(Unit.MINUTES, Unit.SECONDS, Unit.PERCENT));
      final var component = parameter.createEditingComponent();
      parameter.setValueToComponent(component, value);
      final TextField field = (TextField) component.getDecorationTarget();
      field.commitValue();
      parameter.setValueFromComponent(component);
      // the RT format uses the default locale, e.g., a decimal comma, and may pad zeros
      return new BigDecimal(field.getText().replace(',', '.')).stripTrailingZeros()
          .toPlainString() + "|" + parameter.getValue().getTolerance() + "|"
          + parameter.getValue().getUnit().name();
    });
    Platform.runLater(task);
    return task.get(10, TimeUnit.SECONDS);
  }

  /**
   * @return the value read back directly and after a commit of the typed text, null if invalid
   */
  private static @NotNull String typed(@NotNull String text) throws Exception {
    final var task = new FutureTask<String>(() -> {
      final var component = new RTToleranceComponent(
          FXCollections.observableArrayList(Unit.PERCENT, Unit.MINUTES));
      final TextField field = (TextField) component.getDecorationTarget();
      field.setText(text);
      final RTTolerance direct = component.getValue();
      field.commitValue();
      final RTTolerance committed = component.getValue();
      return (direct == null ? "null" : direct.getTolerance()) + "|" + (committed == null ? "null"
          : committed.getTolerance());
    });
    Platform.runLater(task);
    return task.get(10, TimeUnit.SECONDS);
  }

  @Test
  void scientificNotationIsReadWhole() throws Exception {
    Assertions.assertEquals("0.01|0.01", typed("1e-2"));
  }

  @Test
  void textThatOnlyStartsWithANumberIsInvalid() throws Exception {
    Assertions.assertEquals("null|null", typed("1foo"));
  }

  @Test
  void keepsEveryDigitOfTheFloat() throws Exception {
    Assertions.assertEquals("0.0255|0.0255|MINUTES",
        roundTrip(new RTTolerance(0.0255f, Unit.MINUTES)));
  }

  @Test
  void smallTolerancesAreNotRoundedToZero() throws Exception {
    Assertions.assertEquals("0.004|0.004|SECONDS",
        roundTrip(new RTTolerance(0.004f, Unit.SECONDS)));
  }

  @Test
  void relativeTolerancesKeepTheirUnit() throws Exception {
    Assertions.assertEquals("1.5|1.5|PERCENT", roundTrip(new RTTolerance(1.5f, Unit.PERCENT)));
  }
}
