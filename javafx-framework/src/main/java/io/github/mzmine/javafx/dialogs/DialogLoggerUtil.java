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

package io.github.mzmine.javafx.dialogs;

import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.gui.JavaFxDesktop;
import io.github.mzmine.javafx.components.factories.FxTextFlows;
import io.github.mzmine.javafx.components.factories.FxTexts;
import io.github.mzmine.javafx.components.util.FxLayout;
import io.github.mzmine.javafx.concurrent.threading.FxThread;
import io.github.mzmine.javafx.dialogs.NotificationService.NotificationType;
import io.github.mzmine.javafx.properties.PropertyUtils;
import io.github.mzmine.javafx.util.FxTextUtils;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.logging.Logger;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.Region;
import javafx.scene.text.TextFlow;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import javafx.util.Subscription;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class DialogLoggerUtil {

  private static final Logger logger = Logger.getLogger(DialogLoggerUtil.class.getName());

  private static final ScopedValue<AtomicBoolean> confirmationRequested = ScopedValue.newInstance();

  /**
   * @param validation synchronous native parameter validation that may normally ask for approval
   * @return the result of validation with confirmation prompts declined
   */
  public static boolean checkWithoutConfirmation(final @NotNull BooleanSupplier validation) {
    final var requested = new AtomicBoolean();
    return ScopedValue.where(confirmationRequested, requested).call(validation::getAsBoolean) && !requested.get();
  }

  /** @return whether the current synchronous validation must defer this dialog to native review */
  private static boolean deferConfirmation() {
    if (!confirmationRequested.isBound()) return false;
    confirmationRequested.get().set(true);
    return true;
  }

  public static void showErrorDialog(String title, String message) {
    showErrorDialog(null, title, message);
  }

  public static void showWarningDialog(String title, String message) {
    showWarningDialog(null, title, message);
  }

  public static void showErrorDialog(final @Nullable Window owner, String title, String message) {
    showDialog(AlertType.ERROR, owner, title, message, true);
  }

  public static void showWarningDialog(final @Nullable Window owner, String title, String message) {
    showDialog(AlertType.WARNING, owner, title, message, true);
  }

  /**
   * Logs the message and shows a dialog when in GUI mode
   */
  public static void showMessageDialog(String title, String message) {
    showMessageDialog(title, true, message);
  }

  /**
   * Logs the message and shows a dialog when in GUI mode
   */
  public static void showMessageDialog(String title, Node content) {
    showMessageDialog(title, true, content);
  }

  /**
   * Logs the message and shows a dialog when in GUI mode
   */
  public static void showMessageDialog(String title, boolean modal, Node content) {
    // log text content
    String message = FxTextUtils.extractText(content);
    if (!message.isBlank()) {
      logger.info(title + ": " + message);
    }

    if (DesktopService.isHeadLess()) {
      return;
    }
    if (modal) {
      if (Platform.isFxApplicationThread()) {
        // directly call modal show
        // this way the dialog appear on screen even if long
        createAlert(AlertType.INFORMATION, null, title, content).showAndWait();
      } else {
        // calling from a different thread
        // very long dialogs may appear off screen because the thread is blocked right away
        FxThread.runOnFxThreadAndWait(() -> {
          createAlert(AlertType.INFORMATION, null, title, content).showAndWait();
        });
      }
    } else {
      // non blocking
      FxThread.runLater(() -> {
        createAlert(AlertType.INFORMATION, null, title, content).show();
      });
    }
  }

  /**
   * Logs the message and shows a dialog when in GUI mode
   */
  public static void showMessageDialog(String title, boolean modal, String message) {
    logger.info(title + ": " + message);
    if (DesktopService.isHeadLess()) {
      return;
    }

    if (modal) {
      if (Platform.isFxApplicationThread()) {
        // directly call modal show
        // this way the dialog appear on screen even if long
        createAlert(AlertType.INFORMATION, null, title, message).showAndWait();
      } else {
        // calling from a different thread
        // very long dialogs may appear off screen because the thread is blocked right away
        FxThread.runOnFxThreadAndWait(() -> {
          createAlert(AlertType.INFORMATION, null, title, message).showAndWait();
        });
      }
    } else {
      // non blocking
      FxThread.runLater(() -> {
        createAlert(AlertType.INFORMATION, null, title, message).show();
      });
    }
  }

  /**
   * @return main window if desktop is a {@link JavaFxDesktop}
   */
  @Nullable
  public static Stage getMainWindow() {
    if (DesktopService.getDesktop() instanceof JavaFxDesktop fx) {
      return fx.getMainWindow();
    }
    return null;
  }

  /**
   * @return the currently focused window
   */
  public static Optional<Window> getFocusedWindow() {
    return Window.getWindows().stream().filter(Window::isFocused).findFirst();
  }

  /**
   * Set owner to the focused window or if not available to mainWindow. This sets the style sheets,
   * icons, and lets dialogs spawn in the center of that window.
   */
  public static void applyFocusedWindowStyle(final Dialog<?> dialog) {
    final Window parentWindow = getFocusedWindow().orElseGet(DialogLoggerUtil::getMainWindow);
    if (parentWindow == null) {
      return;
    }
    dialog.initOwner(parentWindow);
  }

  /**
   * @return true if yes was clicked, false on No and on cancel
   */
  public static boolean showDialogYesNo(String title, String message) {
    return showDialogYesNo(AlertType.CONFIRMATION, title, message);
  }

  /**
   * @return true if yes was clicked, false on No and on cancel
   */
  public static boolean showDialogYesNo(AlertType type, String title, String message) {
    return showDialog(type, title, message, ButtonType.YES, ButtonType.NO).map(
        res -> res == ButtonType.YES).orElse(false);
  }

  /**
   * @param type    usually uses {@link AlertType#CONFIRMATION}
   * @param title   title of dialog and also repeated in dialog header
   * @param message message in box wrapped
   * @param buttons Either use predefined buttons or define new buttons with
   *                {@link ButtonType#ButtonType(String, ButtonData)} (String, ButtonData)}requires
   *                a {@link ButtonData#CANCEL_CLOSE} or {@link ButtonData#NO} button that will also
   *                trigger on X close button. Otherwise X button will not work
   * @return optional button type. Easy to use the ButtonData or title to match the button
   */
  public static Optional<ButtonType> showDialog(AlertType type, String title, String message,
      @Nullable ButtonType... buttons) {
    return showDialog(type, title, message, true, buttons);
  }

  /**
   * @param type          usually uses {@link AlertType#CONFIRMATION}
   * @param title         title of dialog and also repeated in dialog header
   * @param message       message in box wrapped
   * @param blockingModal open dialog and block
   * @return optional button type. Easy to use the ButtonData or title to match the button
   */
  public static Optional<ButtonType> showDialog(AlertType type, String title, String message,
      boolean blockingModal) {
    return showDialog(type, null, title, message, blockingModal);
  }

  /**
   * @param type          usually uses {@link AlertType#CONFIRMATION}
   * @param title         title of dialog and also repeated in dialog header
   * @param message       message in box wrapped
   * @param blockingModal open dialog and block
   * @return optional button type. Easy to use the ButtonData or title to match the button
   */
  public static Optional<ButtonType> showDialog(AlertType type, final @Nullable Window owner,
      String title, String message, boolean blockingModal) {
    return showDialog(type, owner, title, message, blockingModal, new ButtonType[0]);
  }

  /**
   * @param type          usually uses {@link AlertType#CONFIRMATION}
   * @param title         title of dialog and also repeated in dialog header
   * @param message       message in box wrapped
   * @param blockingModal open dialog and block
   * @param buttons       Either use predefined buttons or define new buttons with
   *                      {@link ButtonType#ButtonType(String, ButtonData)} (String,
   *                      ButtonData)}requires a {@link ButtonData#CANCEL_CLOSE} or
   *                      {@link ButtonData#NO} button that will also trigger on X close button.
   *                      Otherwise X button will not work
   * @return optional button type. Easy to use the ButtonData or title to match the button
   */
  public static Optional<ButtonType> showDialog(AlertType type, String title, String message,
      boolean blockingModal, @Nullable ButtonType... buttons) {
    return showDialog(type, null, title, message, blockingModal, buttons);
  }

  /**
   * @param type          usually uses {@link AlertType#CONFIRMATION}
   * @param title         title of dialog and also repeated in dialog header
   * @param message       message in box wrapped
   * @param blockingModal open dialog and block
   * @param buttons       Either use predefined buttons or define new buttons with
   *                      {@link ButtonType#ButtonType(String, ButtonData)} (String,
   *                      ButtonData)}requires a {@link ButtonData#CANCEL_CLOSE} or
   *                      {@link ButtonData#NO} button that will also trigger on X close button.
   *                      Otherwise X button will not work
   * @return optional button type. Easy to use the ButtonData or title to match the button
   */
  public static Optional<ButtonType> showDialog(AlertType type, final @Nullable Window owner,
      String title, String message, boolean blockingModal, @Nullable ButtonType... buttons) {
    if (blockingModal && deferConfirmation()) return Optional.empty();
    if (DesktopService.isHeadLess()) {
      logger.info(title + ": " + message);
      return Optional.empty();
    }
    if (blockingModal) {
      final AtomicReference<Optional<ButtonType>> result = new AtomicReference<>();
      if (Platform.isFxApplicationThread()) {
        var alert = createAlert(type, owner, title, message, buttons);
        result.set(alert.showAndWait());
      } else {
        FxThread.runOnFxThreadAndWait(() -> {
          var alert = createAlert(type, owner, title, message, buttons);
          result.set(alert.showAndWait());
        });
      }
      return result.get();
    } else {
      // non blocking
      FxThread.runLater(() -> {
        createAlert(type, owner, title, message, buttons).show();
      });
      return Optional.empty();
    }
  }

  /**
   * Internal method to create an alert. use {@link #showDialog}
   */
  private static @NotNull Alert createAlert(final AlertType type, final @Nullable Window owner,
      final String title, final String message, @Nullable final ButtonType... buttons) {

    // inner method will automatically wrap TextFlow in ScrollPane
    final TextFlow node = FxTextFlows.newTextFlow(FxTexts.text(message));

    return createAlert(type, owner, title, node, buttons);
  }

  /**
   * Internal method to create an alert. use {@link #showDialog}.
   * <p>
   * This method will wrap TextFlow and TextArea content nodes into a scroll pane to ensure it fits
   * the maximum sizes
   */
  public static @NotNull Alert createAlert(final @NotNull AlertType type,
      final @Nullable Window owner, final @Nullable String title, final @NotNull Node content,
      @Nullable final ButtonType... buttons) {
    if (content instanceof TextFlow textFlow && Insets.EMPTY.equals(textFlow.getPadding())) {
      textFlow.setPadding(FxLayout.DEFAULT_PADDING_INSETS);
    }

    final Alert alert = new Alert(type, "", buttons);
    if (owner == null) {
      applyFocusedWindowStyle(alert);
    } else {
      alert.initOwner(owner);
    }
    alert.setTitle(title);
    alert.setHeaderText(title);

    final double maxDialogHeight = 800;
    final double maxDialogWidth = 800;
    // seems like a good size for the dialog message when an old batch is loaded into new version
    final double prefDialogWidth = 550;

    alert.getDialogPane().setMaxHeight(maxDialogHeight);
    alert.getDialogPane().setMaxWidth(maxDialogWidth);

    final Region mainPane;
    if (content instanceof Region cregion && (content instanceof TextFlow
        || content instanceof TextArea)) {
      final ScrollPane scrollPane = new ScrollPane(content);
      scrollPane.setFitToWidth(true);
      scrollPane.setFitToHeight(false);
      scrollPane.setPrefViewportWidth(prefDialogWidth);
      scrollPane.setMaxWidth(maxDialogWidth);
      scrollPane.setMaxHeight(maxDialogHeight);
      scrollPane.setPannable(true);
      mainPane = scrollPane;

      cregion.setMaxWidth(Region.USE_PREF_SIZE);
      scrollPane.viewportBoundsProperty().subscribe((_, bounds) -> {
        if (bounds != null && bounds.getWidth() > 0) {
          cregion.setPrefWidth(bounds.getWidth());
        }
      });

    } else {
      mainPane = null;
    }

    alert.getDialogPane().setContent(mainPane);

    // Center on screen after layout is complete
    alert.setOnShown(_ -> {
      if (mainPane instanceof ScrollPane scrollPane) {
        double viewportW = scrollPane.getViewportBounds().getWidth();
        if (viewportW <= 0) {
          viewportW = prefDialogWidth;
        }
        double naturalTextHeight = content.prefHeight(viewportW);
        double targetViewportHeight = Math.min(naturalTextHeight, maxDialogHeight);
        scrollPane.setPrefViewportHeight(targetViewportHeight);

        if (alert.getDialogPane().getScene() != null && alert.getDialogPane().getScene()
            .getWindow() instanceof Stage stage) {
          stage.sizeToScene();
        }
      }

      // sometimes NaN when modal dialog with showAndWait
      if (Double.isNaN(alert.getX())) {
        BooleanProperty onceCenteredOnWindow = new SimpleBooleanProperty(false);
        // use delayed subscription because there are many changes to xy width height
        // in the construction of the layout and within the centering
        final Subscription subscription = PropertyUtils.onChangeDelayedSubscription(() -> {
              boolean centered = centerAlertOnWindow(alert);
              if (centered) {
                onceCenteredOnWindow.set(centered);
              }
            }, Duration.millis(100), alert.xProperty(), alert.yProperty(), alert.widthProperty(),
            alert.heightProperty());
        // remove subscription so that the dialog is not changed all the time
        // otherwise it would be stuck on one screen
        onceCenteredOnWindow.subscribe(state -> {
          if (state) {
            subscription.unsubscribe();
          }
        });
      } else {
        centerAlertOnWindow(alert);
      }
    });

    return alert;
  }

  /**
   * @return true if the alert was already centered or is now centered
   */
  private static boolean centerAlertOnWindow(Alert alert) {
    final Window owner = alert.getOwner();
    final Screen screen = getCurrentScreen(owner);

    if (!definedSizeCoords(alert)) {
      return false;
    }
    if (isOnScreen(screen, alert)) {
      return true;
    }

    if (alert.getWidth() > 800) {
      alert.setWidth(800);
    }
    if (alert.getHeight() > 800) {
      alert.setHeight(800);
    }
    if (owner != null) {
      alert.setX(owner.getX() + (owner.getWidth() - alert.getWidth()) / 2);
      alert.setY(owner.getY() + (owner.getHeight() - alert.getHeight()) / 2);
      return true;
    } else {
      alert.setX(100);
      alert.setY(100);
    }
    // not really centered could mean that width and other xy might not fully be set
    return false;
  }

  /**
   * @return true if alert is fully on screen
   */
  private static boolean isOnScreen(Screen screen, Alert alert) {
    final Rectangle2D bounds = screen.getBounds();
    return definedSizeCoords(alert) && //
        bounds.contains(alert.getX(), alert.getY()) && //
        bounds.contains(alert.getX() + alert.getWidth(), alert.getY() + alert.getHeight());
  }

  private static boolean definedSizeCoords(Alert alert) {
    return !Double.isNaN(alert.getX()) && !Double.isNaN(alert.getY()) && //
        !Double.isNaN(alert.getWidth()) && !Double.isNaN(alert.getHeight());
  }

  /**
   * @return first screen that contains center or the primary screen otherwise
   */
  @NotNull
  public static Screen getCurrentScreen(@Nullable Window stage) {
    if (stage == null) {
      return Screen.getPrimary();
    }
    final ObservableList<Screen> screens = Screen.getScreens();
    for (Screen screen : screens) {
      if (screen.getBounds()
          .contains(stage.getX() + stage.getWidth() / 2, stage.getY() + stage.getHeight() / 2)) {
        return screen;
      }
    }
    return Screen.getPrimary();
  }

  /**
   * shows a message dialog just for a few given milliseconds
   */
  public static void showMessageDialogForTime(String title, String message) {
    showMessageDialogForTime(title, message, 3500);
  }

  public static void showMessageDialogForTime(String title, String message, long timeMillis) {
    showDialogForTime(title, message, timeMillis, AlertType.INFORMATION);
  }

  public static void showDialogForTime(String title, String message, final AlertType type) {
    showDialogForTime(title, message, 3500, type);
  }

  public static void showDialogForTime(String title, String message, long timeMillis,
      final AlertType type) {
    FxThread.runLater(() -> {
      if (type == AlertType.WARNING || type == AlertType.ERROR) {
        logger.warning(title + ": " + message);
      } else {
        logger.info(title + ": " + message);
      }

      if (DesktopService.isHeadLess()) {
        return;
      }
      var alert = createAlert(type, null, title, message);
      alert.show();

      PauseTransition delay = new PauseTransition(Duration.millis(timeMillis));
      delay.setOnFinished(_ -> alert.hide());
      delay.play();
    });
  }


  /**
   * @return the selected option or null if cancelled
   */
  @Nullable
  public static <T> T showAndWaitChoiceDialog(T selected, T[] options, String title,
      String content) {
    return showAndWaitChoiceDialog(selected, List.of(options), title, content);
  }

  /**
   * @return the selected option or null if cancelled
   */
  @Nullable
  public static <T> T showAndWaitChoiceDialog(T selected, List<T> options, String title,
      String content) {
    ChoiceDialog<T> choiceDialog = new ChoiceDialog<>(selected, options);
    // applies style and more
    applyFocusedWindowStyle(choiceDialog);
    choiceDialog.setTitle(title);
    choiceDialog.setContentText(content);
    choiceDialog.showAndWait();
    return choiceDialog.getResult();
  }

  public static TextInputDialog createTextInputDialog(@NotNull String title, @NotNull String header,
      @NotNull String content) {
    return createTextInputDialog(title, header, content, null);
  }

  /**
   *
   * @param title
   * @param header
   * @param content
   * @param defaultInputText The text that will be displayed in the test input field by default.
   * @return
   */
  public static TextInputDialog createTextInputDialog(@NotNull String title, @NotNull String header,
      @NotNull String content, @Nullable String defaultInputText) {
    TextInputDialog dialog = new TextInputDialog();
    // applies style and more
    applyFocusedWindowStyle(dialog);
    dialog.setTitle(title);
    dialog.setHeaderText(header);
    dialog.setContentText(content);
    if (defaultInputText != null) {
      dialog.getEditor().setText(defaultInputText);
    }
    return dialog;
  }

  public static void showNotification(@NotNull NotificationType type, @NotNull String title,
      @NotNull String message) {
    logger.info(() -> title + ": " + message);
    NotificationService.show(type, title, message);
  }

  public static void showInfoNotification(@NotNull String title, @NotNull String message) {
    showNotification(NotificationType.INFO, title, message);
  }

  public static void showWarningNotification(@NotNull String title, @NotNull String message) {
    showNotification(NotificationType.WARNING, title, message);
  }

  public static void showErrorNotification(@NotNull String title, @NotNull String message) {
    showNotification(NotificationType.ERROR, title, message);
  }

  public static void showPlainNotification(@NotNull String title, @NotNull String message) {
    showNotification(NotificationType.PLAIN, title, message);
  }

  public static ButtonType createAlertWithOptOutBlocking(String title, String headerText,
      TextFlow message, String optOutMessage, Consumer<Boolean> optOutAction) {
    if (deferConfirmation()) return ButtonType.NO;
    // Credits: https://stackoverflow.com/questions/36949595/how-do-i-create-a-javafx-alert-with-a-check-box-for-do-not-ask-again

    final AtomicReference<ButtonType> result = new AtomicReference<>(ButtonType.NO);
    final CheckBox optOutCheckbox = new CheckBox();
    FxThread.runOnFxThreadAndWait(() -> {
      Alert alert = new Alert(AlertType.WARNING);
      applyFocusedWindowStyle(alert);

      // Need to force the alert to layout in order to grab the graphic,
      // as we are replacing the dialog pane with a custom pane
      alert.getDialogPane().applyCss();
      Node graphic = alert.getDialogPane().getGraphic();
      // Create a new dialog pane that has a checkbox instead of the hide/show details button
      // Use the supplied callback for the action of the checkbox

      alert.setDialogPane(new DialogPane() {
        @Override
        protected Node createDetailsButton() {
          optOutCheckbox.setText(optOutMessage);
          return optOutCheckbox;
        }
      });
      alert.getDialogPane().getButtonTypes().addAll(ButtonType.YES, ButtonType.NO);

      message.setPadding(new Insets(5));
      alert.getDialogPane().setContent(message);
      // Fool the dialog into thinking there is some expandable content
      // a Group won't take up any space if it has no children
      alert.getDialogPane().setExpandableContent(new Group());
      alert.getDialogPane().setExpanded(true);
      // Reset the dialog graphic using the default style
      alert.getDialogPane().setGraphic(graphic);
      alert.setTitle(title);
      alert.setHeaderText(headerText);

      alert.showAndWait();
      result.set(alert.getResult());
    });

    optOutAction.accept(result.get() == ButtonType.YES && optOutCheckbox.isSelected());
    return result.get();
  }
}
