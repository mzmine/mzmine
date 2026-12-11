package io.github.mzmine.javafx.validation;

import io.github.mzmine.javafx.concurrent.threading.FxThread;
import javafx.scene.control.Accordion;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

/**
 * Decorations are added as children of their target and the AccordionSkin casts all children to
 * TitledPane, so an Accordion must never be returned as a decoration target.
 */
@DisabledOnOs(value = OS.LINUX, disabledReason = "JavaFX needs a display; Linux CI is headless.")
class DecorationTargetProviderTest {

  @BeforeAll
  static void toolkit() {
    // creating any Control requires the toolkit to load the default user agent stylesheet
    FxThread.initJavaFx();
  }

  @Test
  void collapsedAccordionTargetsLastPane() {
    final TitledPane first = new TitledPane("first", new Label("first"));
    final TitledPane last = new TitledPane("last", new Label("last"));
    final Accordion accordion = new Accordion(first, last);

    Assertions.assertSame(last, DecorationTargetProvider.findDecorationTarget(accordion));
  }

  @Test
  void expandedAccordionTargetsExpandedPane() {
    final TitledPane first = new TitledPane("first", new Label("first"));
    final TitledPane last = new TitledPane("last", new Label("last"));
    final Accordion accordion = new Accordion(first, last);
    accordion.setExpandedPane(first);

    Assertions.assertSame(first, DecorationTargetProvider.findDecorationTarget(accordion));
  }

  @Test
  void nestedAccordionTargetsPane() {
    final TitledPane pane = new TitledPane("advanced", new Label("advanced"));
    final VBox box = new VBox(new TextField(), new Accordion(pane));

    Assertions.assertSame(pane, DecorationTargetProvider.findDecorationTarget(box));
  }

  @Test
  void emptyAccordionIsNoControl() {
    Assertions.assertNull(DecorationTargetProvider.findLastControl(new Accordion()));
  }
}
