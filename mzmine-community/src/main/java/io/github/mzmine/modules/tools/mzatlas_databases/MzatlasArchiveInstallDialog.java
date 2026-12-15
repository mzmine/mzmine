package io.github.mzmine.modules.tools.mzatlas_databases;

import io.github.mzmine.javafx.components.factories.FxButtons;
import io.github.mzmine.javafx.components.factories.FxLabels;
import io.github.mzmine.javafx.components.factories.TableColumns;
import io.github.mzmine.javafx.components.util.FxLayout;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.javafx.util.FxColorUtil;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.taskcontrol.TaskPriority;
import io.github.mzmine.taskcontrol.TaskService;
import io.github.mzmine.util.color.SimpleColorPalette;
import java.io.File;
import java.io.IOException;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.DirectoryChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The dialog that opens when mzatlas database files ({@code .mzatlas}, or the compressed
 * {@code .mzatlas.zip} download) are dropped on mzmine: it lists the database release of each
 * file with its date, installed size, and how it relates to the release installed in the configured
 * database folders ({@link MzatlasDatabasesParameters}), all selected
 * at first. The selected releases are installed into one of the configured folders, or into a new
 * folder that is added to them, by a {@link MzatlasArchiveInstallTask}.
 */
public final class MzatlasArchiveInstallDialog {

  private static final Logger logger = Logger.getLogger(
      MzatlasArchiveInstallDialog.class.getName());
  private static final String TITLE = "Install mzatlas databases";

  private final Stage stage = new Stage();
  private final ObservableList<MzatlasArchiveInstallRow> rows = FXCollections.observableArrayList();
  private final List<File> folders;

  private MzatlasArchiveInstallDialog(@NotNull List<MzatlasArchiveRelease> releases,
      @NotNull List<String> archiveErrors) {
    folders = MzatlasDatabasesParameters.configuredDirectories();
    rows.setAll(MzatlasArchiveInstallRow.of(releases, MzatlasInstalledRelease.scan(folders)));

    final BorderPane root = FxLayout.newBorderPane(FxLayout.DEFAULT_PADDING_INSETS,
        createTable());
    root.setTop(createHeader(archiveErrors));
    root.setBottom(createFooter());
    root.setPrefSize(1250, 420);

    final Scene scene = new Scene(root);
    final Stage mainWindow = DialogLoggerUtil.getMainWindow();
    if (mainWindow != null) {
      stage.initOwner(mainWindow);
      stage.initModality(Modality.WINDOW_MODAL);
      stage.getIcons().setAll(mainWindow.getIcons());
      scene.getStylesheets().setAll(mainWindow.getScene().getStylesheets());
    }
    stage.setTitle(TITLE);
    stage.setScene(scene);
  }

  /**
   * Read the dropped files and show the dialog, or an error if none holds a database. Call on the
   * JavaFX thread.
   *
   * @param archives the {@code .mzatlas} and {@code .mzatlas.zip} files
   */
  public static void show(@NotNull List<File> archives) {
    final List<MzatlasArchiveRelease> releases = new ArrayList<>();
    final List<String> errors = new ArrayList<>();
    for (final File archive : archives) {
      try {
        releases.add(MzatlasArchive.read(archive));
      } catch (IOException e) {
        logger.log(Level.WARNING, "cannot read the mzatlas database file " + archive, e);
        errors.add(archive.getName() + ": " + e.getMessage());
      }
    }
    if (releases.isEmpty()) {
      DialogLoggerUtil.showErrorDialog(TITLE, String.join("\n", errors));
      return;
    }
    new MzatlasArchiveInstallDialog(releases, errors).stage.show();
  }

  /**
   * The install buttons above the table: "Install the selected databases into" a new folder or one
   * of the configured database folders, in one flow that wraps.
   */
  private @NotNull VBox createHeader(@NotNull List<String> archiveErrors) {
    final BooleanBinding noneSelected = Bindings.createBooleanBinding(
        () -> rows.stream().noneMatch(row -> row.selectedProperty().get()),
        rows.stream().map(MzatlasArchiveInstallRow::selectedProperty)
            .toArray(Observable[]::new));

    final Button newFolder = FxButtons.createButton("New folder...",
        "Choose a folder, add it to the mzatlas database folders, and install the selected"
            + " databases into it", this::installIntoNewFolder);
    newFolder.disableProperty().bind(noneSelected);
    final FlowPane install = FxLayout.newFlowPane(Pos.CENTER_LEFT,
        FxLabels.newBoldLabel("Install the selected databases into:"), newFolder);
    // a long path must not hold the dialog wide: its button shortens to the header's width
    install.setMinWidth(0);
    for (final File folder : folders) {
      final String path = folder.getAbsolutePath();
      final Button button = FxButtons.createButton(path,
          "Install the selected databases into " + path, () -> install(folder));
      button.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
      button.maxWidthProperty().bind(install.widthProperty());
      if (folder.isDirectory()) {
        button.disableProperty().bind(noneSelected);
      } else {
        button.setDisable(true);
        button.setTooltip(new Tooltip(path + " does not exist (an unplugged drive?)"));
      }
      install.getChildren().add(button);
    }

    final VBox header = FxLayout.newVBox(Pos.CENTER_LEFT,
        new Insets(0, 0, FxLayout.DEFAULT_SPACE, 0), true, install);
    if (!archiveErrors.isEmpty()) {
      final Label errors = FxLabels.newLabel(
          "Not readable: " + String.join("; ", archiveErrors));
      errors.setWrapText(true);
      errors.setStyle("-fx-text-fill: " + FxColorUtil.colorToHex(
          ConfigService.getDefaultColorPalette().getNegativeColor()) + ";");
      header.getChildren().add(errors);
    }
    return header;
  }

  private @NotNull TableView<MzatlasArchiveInstallRow> createTable() {
    final TableView<MzatlasArchiveInstallRow> table = new TableView<>(rows);
    table.setEditable(true);

    final TableColumn<MzatlasArchiveInstallRow, Boolean> select = TableColumns.createColumn("",
        36, 36, row -> row.selectedProperty());
    select.setSortable(false);
    select.setCellFactory(_ -> new TableCell<>() {
      private final CheckBox checkBox = new CheckBox();
      private @Nullable BooleanProperty bound;

      @Override
      protected void updateItem(Boolean item, boolean empty) {
        super.updateItem(item, empty);
        if (bound != null) {
          checkBox.selectedProperty().unbindBidirectional(bound);
          bound = null;
        }
        final MzatlasArchiveInstallRow row = empty ? null : getTableRow().getItem();
        if (row == null) {
          setGraphic(null);
          return;
        }
        bound = row.selectedProperty();
        checkBox.selectedProperty().bindBidirectional(bound);
        checkBox.setDisable(!row.release().isInstallable());
        setGraphic(checkBox);
      }
    });

    // decision: preferred widths fit typical ids, versions, dates, and file names; the
    // installed version with its folder path takes the rest
    final TableColumn<MzatlasArchiveInstallRow, String> database = textColumn("Database", 90, 140,
        row -> row.release().databaseId());
    final TableColumn<MzatlasArchiveInstallRow, String> version = textColumn("Version", 70, 90,
        row -> row.release().databaseVersion());
    final TableColumn<MzatlasArchiveInstallRow, String> date = textColumn("Updated", 115, 125,
        row -> MzatlasArchiveInstallRow.formatDate(row.release().date()));
    final TableColumn<MzatlasArchiveInstallRow, Double> size = TableColumns.createColumn(
        "Size (GB)", 65, row -> new ReadOnlyObjectWrapper<>(
            MzatlasArchiveInstallRow.gigabytes(row.release().sizeBytes())));
    size.setPrefWidth(75);
    TableColumns.setFormattedCellFactory(size, new DecimalFormat("0.00"));
    final TableColumn<MzatlasArchiveInstallRow, MzatlasArchiveInstallRow> status =
        TableColumns.createColumn("Status", 120, row -> new ReadOnlyObjectWrapper<>(row));
    status.setPrefWidth(190);
    status.setComparator(Comparator.comparing(MzatlasArchiveInstallRow::statusText));
    status.setCellFactory(_ -> new StatusCell());
    final TableColumn<MzatlasArchiveInstallRow, String> installed = textColumn(
        "Installed version", 200, 300, MzatlasArchiveInstallRow::installedText);
    final TableColumn<MzatlasArchiveInstallRow, String> archive = textColumn("File", 100, 170,
        row -> row.release().archive().getName());

    table.getColumns().setAll(List.of(select, database, version, date, size, status, installed,
        archive));
    TableColumns.setGrowColumn(table, installed);
    return table;
  }

  /**
   * A text column whose cells show their full text as a tooltip, for text cut off by the width.
   */
  private static @NotNull TableColumn<MzatlasArchiveInstallRow, String> textColumn(
      @NotNull String name, double minWidth, double prefWidth,
      @NotNull Function<MzatlasArchiveInstallRow, String> text) {
    final TableColumn<MzatlasArchiveInstallRow, String> column = TableColumns.createColumn(name,
        minWidth, row -> new ReadOnlyStringWrapper(text.apply(row)));
    column.setPrefWidth(prefWidth);
    column.setCellFactory(_ -> new TableCell<>() {
      @Override
      protected void updateItem(String item, boolean empty) {
        super.updateItem(item, empty);
        final boolean blank = empty || item == null || item.isEmpty();
        setText(blank ? null : item);
        setTooltip(blank ? null : new Tooltip(item));
      }
    });
    return column;
  }

  /**
   * The status of a release, colored by what installing it does: positive for a new or newer
   * release, neutral for the same release, negative for an older or different release or one that
   * cannot be installed. A selected row keeps the theme's text color for contrast.
   */
  private static final class StatusCell extends
      TableCell<MzatlasArchiveInstallRow, MzatlasArchiveInstallRow> {

    private final ChangeListener<Boolean> rowSelection = (_, _, _) -> updateColor();

    private StatusCell() {
      tableRowProperty().addListener((_, oldRow, newRow) -> {
        if (oldRow != null) {
          oldRow.selectedProperty().removeListener(rowSelection);
        }
        if (newRow != null) {
          newRow.selectedProperty().addListener(rowSelection);
        }
        updateColor();
      });
    }

    @Override
    protected void updateItem(MzatlasArchiveInstallRow item, boolean empty) {
      super.updateItem(item, empty);
      setText(empty || item == null ? null : item.statusText());
      setTooltip(empty || item == null ? null : new Tooltip(item.statusText()));
      updateColor();
    }

    private void updateColor() {
      final MzatlasArchiveInstallRow item = isEmpty() ? null : getItem();
      final TableRow<?> row = getTableRow();
      if (item == null || (row != null && row.isSelected())) {
        setStyle(null);
        return;
      }
      final SimpleColorPalette palette = ConfigService.getDefaultColorPalette();
      final Color color = !item.release().isInstallable() ? palette.getNegativeColor()
          : switch (item.status()) {
            case NEW, NEWER -> palette.getPositiveColor();
            case SAME -> palette.getNeutralColor();
            case DIFFERENT, OLDER -> palette.getNegativeColor();
          };
      setStyle("-fx-text-fill: " + FxColorUtil.colorToHex(color) + ";");
    }
  }

  /**
   * Select all and select none below the table, cancel on the right.
   */
  private @NotNull HBox createFooter() {
    final Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    return FxLayout.newHBox(Pos.CENTER_LEFT, FxLayout.DEFAULT_PADDING_INSETS,
        FxButtons.createButton("Select all", "Select every database that can be installed",
            () -> setAllSelected(true)),
        FxButtons.createButton("Select none", "Clear the selection", () -> setAllSelected(false)),
        spacer, FxButtons.createCancelButton(stage::close));
  }

  private void setAllSelected(boolean selected) {
    for (final MzatlasArchiveInstallRow row : rows) {
      row.selectedProperty().set(selected && row.release().isInstallable());
    }
  }

  private void installIntoNewFolder() {
    final DirectoryChooser chooser = new DirectoryChooser();
    chooser.setTitle("Choose a folder for mzatlas databases");
    final File folder = chooser.showDialog(stage);
    if (folder == null) {
      return;
    }
    install(folder);
  }

  /**
   * Install the selected releases into {@code folder}, adding it to the configured folders if it
   * is new.
   */
  private void install(@NotNull File folder) {
    final List<MzatlasArchiveInstallRow> selected = rows.stream()
        .filter(row -> row.selectedProperty().get() && row.release().isInstallable()).toList();
    final Set<String> ids = new HashSet<>();
    final Set<String> duplicates = selected.stream().map(row -> row.release().databaseId())
        .filter(id -> !ids.add(id)).collect(Collectors.toCollection(TreeSet::new));
    if (!duplicates.isEmpty()) {
      DialogLoggerUtil.showErrorDialog(stage, TITLE,
          "Select one release per database. Selected more than once: " + String.join(", ",
              duplicates));
      return;
    }
    if (!confirmOlderReleases(folder, selected)) {
      return;
    }
    if (!MzatlasDatabasesParameters.addDirectory(folder)) {
      DialogLoggerUtil.showErrorDialog(stage, TITLE,
          "Could not add " + folder + " to the mzatlas database folders in the configuration.");
      return;
    }
    stage.close();
    TaskService.getController().addTask(new MzatlasArchiveInstallTask(folder,
        selected.stream().map(MzatlasArchiveInstallRow::release).toList()), TaskPriority.NORMAL);
  }

  /**
   * Ask before a release replaces a newer release of the same database in {@code folder}.
   *
   * @return true to go on
   */
  private boolean confirmOlderReleases(@NotNull File folder,
      @NotNull List<MzatlasArchiveInstallRow> selected) {
    final List<MzatlasInstalledRelease> present = MzatlasInstalledRelease.scan(List.of(folder));
    final List<String> downgrades = new ArrayList<>();
    for (final MzatlasArchiveInstallRow row : selected) {
      final MzatlasArchiveRelease release = row.release();
      present.stream().filter(other -> other.isSameDatabaseFormat(release.manifest()))
          .filter(other -> MzatlasInstallStatus.of(release, other) == MzatlasInstallStatus.OLDER)
          .findFirst().ifPresent(other -> downgrades.add(
              "%s %s (%s) replaces the newer %s (%s)".formatted(release.databaseId(),
                  release.databaseVersion(),
                  MzatlasArchiveInstallRow.formatDate(release.date()), other.databaseVersion(),
                  MzatlasArchiveInstallRow.formatDate(other.date()))));
    }
    return downgrades.isEmpty() || DialogLoggerUtil.showDialogYesNo(TITLE,
        "Install older releases into " + folder + "?\n" + String.join("\n", downgrades));
  }
}
