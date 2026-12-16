package io.github.mzmine.modules.tools.mzatlas_databases;

import io.github.mzmine.javafx.components.factories.FxButtons;
import io.github.mzmine.javafx.components.factories.FxComboBox;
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
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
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
 * Dialog that opens when mzatlas database files ({@code .mzatlas} or {@code .mzatlas.zip}) are
 * dropped on mzmine. Lists the database of each file with date, size and status compared to the
 * installed version. The selected databases are installed into one of the database folders
 * ({@link MzatlasDatabasesParameters}) or into a new folder by a {@link MzatlasArchiveInstallTask}.
 */
public final class MzatlasArchiveInstallDialog {

  private static final Logger logger = Logger.getLogger(
      MzatlasArchiveInstallDialog.class.getName());
  private static final String TITLE = "Install mzatlas databases";

  private final Stage stage = new Stage();
  private final ObservableList<MzatlasArchiveInstallRow> rows = FXCollections.observableArrayList();
  /** Folders to install into: the existing database folders and a chosen new folder. */
  private final ObservableList<File> targetFolders = FXCollections.observableArrayList();
  private final ObjectProperty<File> targetFolder = new SimpleObjectProperty<>();

  private MzatlasArchiveInstallDialog(@NotNull List<MzatlasArchiveRelease> releases,
      @NotNull List<String> archiveErrors) {
    final List<File> folders = MzatlasDatabasesParameters.configuredDirectories();
    rows.setAll(MzatlasArchiveInstallRow.of(releases, MzatlasInstalledDatabase.scan(folders)));
    // folders that do not exist, e.g., on an unplugged drive, cannot be selected
    targetFolders.setAll(folders.stream().filter(File::isDirectory).toList());
    targetFolder.set(targetFolders.isEmpty() ? null : targetFolders.getFirst());

    final BorderPane root = FxLayout.newBorderPane(FxLayout.DEFAULT_PADDING_INSETS,
        createTable());
    if (!archiveErrors.isEmpty()) {
      root.setTop(createErrors(archiveErrors));
    }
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
   * Reads the dropped files and shows the dialog, or an error if no file holds a database. Call on
   * the JavaFX thread.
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
   * @param archiveErrors the files that could not be read, with the reason
   * @return the error label above the table
   */
  private @NotNull Label createErrors(@NotNull List<String> archiveErrors) {
    final Label errors = FxLabels.newLabel("Not readable: " + String.join("; ", archiveErrors));
    errors.setWrapText(true);
    errors.setPadding(new Insets(0, 0, FxLayout.DEFAULT_SPACE, 0));
    errors.setStyle("-fx-text-fill: " + FxColorUtil.colorToHex(
        ConfigService.getDefaultColorPalette().getNegativeColor()) + ";");
    return errors;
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
   * Creates a text column that shows the full text as tooltip.
   *
   * @param name      the column name
   * @param minWidth  the minimum width
   * @param prefWidth the preferred width
   * @param text      the text of a row
   * @return the column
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
   * Status cell colored by the effect of the installation: positive for new or newer databases,
   * neutral for the same version, negative for older, different or not installable ones. Selected
   * rows keep the default text color.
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
   * Creates the footer: the target folder in a combo box and a new folder button, below that
   * select all and select none on the left, install and cancel on the right.
   *
   * @return the footer
   */
  private @NotNull VBox createFooter() {
    final ComboBox<File> folderCombo = FxComboBox.createComboBox(
        "Database folder to install the selected databases into", targetFolders, targetFolder);
    folderCombo.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(folderCombo, Priority.ALWAYS);
    final Button newFolder = FxButtons.createButton("New folder...",
        "Choose a new folder. It is added to the mzatlas database folders on install",
        this::chooseNewFolder);
    final HBox folderRow = FxLayout.newHBox(Pos.CENTER_LEFT, Insets.EMPTY,
        FxLabels.newBoldLabel("Install into:"), folderCombo, newFolder);

    final BooleanBinding noneSelected = Bindings.createBooleanBinding(
        () -> rows.stream().noneMatch(row -> row.selectedProperty().get()),
        rows.stream().map(MzatlasArchiveInstallRow::selectedProperty)
            .toArray(Observable[]::new));
    final Button install = FxButtons.createButton("Install",
        "Install the selected databases into the selected folder",
        () -> install(targetFolder.get()));
    install.disableProperty().bind(noneSelected.or(targetFolder.isNull()));
    install.setDefaultButton(true);

    final Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    final HBox buttonRow = FxLayout.newHBox(Pos.CENTER_LEFT, Insets.EMPTY,
        FxButtons.createButton("Select all", "Select every database that can be installed",
            () -> setAllSelected(true)),
        FxButtons.createButton("Select none", "Clear the selection", () -> setAllSelected(false)),
        spacer, install, FxButtons.createCancelButton(stage::close));
    return FxLayout.newVBox(Pos.CENTER_LEFT, FxLayout.DEFAULT_PADDING_INSETS, true, folderRow,
        buttonRow);
  }

  private void setAllSelected(boolean selected) {
    for (final MzatlasArchiveInstallRow row : rows) {
      row.selectedProperty().set(selected && row.release().isInstallable());
    }
  }

  /**
   * Lets the user choose a new folder and selects it as target folder.
   */
  private void chooseNewFolder() {
    final DirectoryChooser chooser = new DirectoryChooser();
    chooser.setTitle("Choose a folder for mzatlas databases");
    final File folder = chooser.showDialog(stage);
    if (folder == null) {
      return;
    }
    if (!targetFolders.contains(folder)) {
      targetFolders.add(folder);
    }
    targetFolder.set(folder);
  }

  /**
   * Installs the selected databases into a folder and adds the folder to the database folders if
   * it is new.
   *
   * @param folder the target folder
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
   * Asks before an older version replaces a newer version of the same database in the folder.
   *
   * @param folder   the target folder
   * @param selected the selected rows
   * @return true to continue
   */
  private boolean confirmOlderReleases(@NotNull File folder,
      @NotNull List<MzatlasArchiveInstallRow> selected) {
    final List<MzatlasInstalledDatabase> present = MzatlasInstalledDatabase.scan(List.of(folder));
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
