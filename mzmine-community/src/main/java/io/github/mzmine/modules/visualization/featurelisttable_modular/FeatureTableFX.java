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

package io.github.mzmine.modules.visualization.featurelisttable_modular;

import io.github.mzmine.datamodel.AbundanceMeasure;
import io.github.mzmine.datamodel.IMSRawDataFile;
import io.github.mzmine.datamodel.ImagingRawDataFile;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.DataTypesChangedListener;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularFeature;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.datamodel.features.compoundlist.CompoundFeatureMember;
import io.github.mzmine.datamodel.features.compoundlist.CompoundList;
import io.github.mzmine.datamodel.features.compoundlist.CompoundRowSelection;
import io.github.mzmine.datamodel.features.compoundlist.ModularCompoundRow;
import io.github.mzmine.datamodel.features.types.AbstractBoxPlotType;
import io.github.mzmine.datamodel.features.types.AreaBoxPlotType;
import io.github.mzmine.datamodel.features.types.AreaShareType;
import io.github.mzmine.datamodel.features.types.DataType;
import io.github.mzmine.datamodel.features.types.DataTypes;
import io.github.mzmine.datamodel.features.types.DetectionType;
import io.github.mzmine.datamodel.features.types.FeatureShapeIonMobilityRetentionTimeHeatMapType;
import io.github.mzmine.datamodel.features.types.FeatureShapeMobilogramType;
import io.github.mzmine.datamodel.features.types.FeatureShapeType;
import io.github.mzmine.datamodel.features.types.ImageType;
import io.github.mzmine.datamodel.features.types.alignment.AlignmentMainType;
import io.github.mzmine.datamodel.features.types.annotations.AnnotationSummaryType;
import io.github.mzmine.datamodel.features.types.annotations.CompoundDatabaseMatchesType;
import io.github.mzmine.datamodel.features.types.annotations.LipidMatchListType;
import io.github.mzmine.datamodel.features.types.annotations.LipidSpectrumType;
import io.github.mzmine.datamodel.features.types.annotations.MolecularStructureType;
import io.github.mzmine.datamodel.features.types.annotations.PreferredAnnotationType;
import io.github.mzmine.datamodel.features.types.annotations.RdbeType;
import io.github.mzmine.datamodel.features.types.annotations.SpectralLibraryMatchesType;
import io.github.mzmine.datamodel.features.types.annotations.formula.ConsensusFormulaListType;
import io.github.mzmine.datamodel.features.types.annotations.formula.FormulaMassType;
import io.github.mzmine.datamodel.features.types.annotations.formula.FormulaType;
import io.github.mzmine.datamodel.features.types.annotations.formula.SimpleFormulaListType;
import io.github.mzmine.datamodel.features.types.annotations.iin.IonAdductType;
import io.github.mzmine.datamodel.features.types.annotations.iin.IonIdentityListType;
import io.github.mzmine.datamodel.features.types.annotations.iin.IonNetworkIDType;
import io.github.mzmine.datamodel.features.types.annotations.iin.IonTypeType;
import io.github.mzmine.datamodel.features.types.compoundlist.CompoundIdType;
import io.github.mzmine.datamodel.features.types.fx.ColumnID;
import io.github.mzmine.datamodel.features.types.fx.ColumnType;
import io.github.mzmine.datamodel.features.types.fx.MetadataHeaderColumn;
import io.github.mzmine.datamodel.features.types.graphicalnodes.CompoundHierarchyTreeTableRow;
import io.github.mzmine.datamodel.features.types.modifiers.ExpandableType;
import io.github.mzmine.datamodel.features.types.modifiers.MinSamplesRequirement;
import io.github.mzmine.datamodel.features.types.modifiers.SubColumnsFactory;
import io.github.mzmine.datamodel.features.types.numbers.AreaType;
import io.github.mzmine.datamodel.features.types.numbers.HeightType;
import io.github.mzmine.datamodel.features.types.numbers.MZType;
import io.github.mzmine.datamodel.features.types.numbers.MzAbsoluteDifferenceType;
import io.github.mzmine.datamodel.features.types.numbers.MzPpmDifferenceType;
import io.github.mzmine.datamodel.features.types.numbers.NeutralMassType;
import io.github.mzmine.datamodel.features.types.numbers.NormalizedAreaType;
import io.github.mzmine.datamodel.features.types.numbers.NormalizedHeightType;
import io.github.mzmine.datamodel.features.types.numbers.SizeType;
import io.github.mzmine.datamodel.features.types.numbers.abstr.DoubleRangeType;
import io.github.mzmine.datamodel.features.types.numbers.abstr.DoubleType;
import io.github.mzmine.datamodel.features.types.numbers.abstr.FloatRangeType;
import io.github.mzmine.datamodel.features.types.numbers.abstr.FloatType;
import io.github.mzmine.datamodel.features.types.numbers.abstr.IntegerType;
import io.github.mzmine.datamodel.features.types.numbers.abstr.NumberRangeType;
import io.github.mzmine.datamodel.features.types.numbers.abstr.ScoreType;
import io.github.mzmine.datamodel.features.types.numbers.scores.CombinedScoreType;
import io.github.mzmine.datamodel.features.types.numbers.scores.CompoundAnnotationScoreType;
import io.github.mzmine.datamodel.features.types.numbers.scores.IsotopePatternScoreType;
import io.github.mzmine.datamodel.features.types.numbers.scores.MsMsScoreType;
import io.github.mzmine.datamodel.features.types.numbers.scores.SimilarityType;
import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.javafx.components.factories.FxButtons;
import io.github.mzmine.javafx.components.factories.FxLabels;
import io.github.mzmine.javafx.components.factories.FxTextFlows;
import io.github.mzmine.javafx.components.factories.FxTexts;
import io.github.mzmine.javafx.components.util.FxLayout;
import io.github.mzmine.javafx.concurrent.threading.FxThread;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.javafx.properties.DelayedListChangeListener;
import io.github.mzmine.javafx.util.FxIconUtil;
import io.github.mzmine.javafx.util.FxIcons;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.dataprocessing.filter_deleterows.DeleteRowsModule;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.datatype.DataTypeCheckListParameter;
import io.github.mzmine.util.FeatureTableFXUtil;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeTableCell;
import javafx.scene.control.TreeTableColumn;
import javafx.scene.control.TreeTablePosition;
import javafx.scene.control.TreeTableView;
import javafx.scene.control.TreeTableView.TreeTableViewSelectionModel;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;
import org.controlsfx.control.NotificationPane;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * JavaFX FeatureTable based on {@link FeatureListRow} and {@link DataType}
 *
 * @author Robin Schmid (robinschmid@uni-muenster.de)
 */
public class FeatureTableFX extends BorderPane {

  private final TreeTableView<ModularFeatureListRow> table = new TreeTableView<>();

  private static final Logger logger = Logger.getLogger(FeatureTableFX.class.getName());
  private final FilteredList<TreeItem<ModularFeatureListRow>> filteredRowItems;
  private final ObservableList<TreeItem<ModularFeatureListRow>> rowItems;
  // One per compound tree row: the filtered view of that row's member children. Rebuilt by
  // updateRows() and re-predicated by applyCurrentRowFilter() so children can be hidden when
  // "filter children" is on.
  private final List<FilteredList<TreeItem<ModularFeatureListRow>>> childFilteredLists = new ArrayList<>();
  // last applied row filter and child-filtering flag; re-applied after the tree is rebuilt so a new
  // tree picks up the active filter without the user re-typing.
  private @Nullable TableFeatureListRowFilter currentRowFilter = null;
  private boolean filterChildren = false;
  // parameters
  private final ParameterSet parameters;
  private final DataTypeCheckListParameter rowTypesParameter;
  private final DataTypeCheckListParameter featureTypesParameter;

  // option to set an owner so that actions might know if this feature table is in the
  // stats dashboard or compound dashboard
  private final ObjectProperty<FeatureTableOwner> tableOwner = new SimpleObjectProperty<>(
      FeatureTableOwner.UNDEFINED);


  // column map to keep track of columns
  private final Map<TreeTableColumn<ModularFeatureListRow, ?>, ColumnID> newColumnMap;
  private final ObjectProperty<ModularFeatureList> featureListProperty = new SimpleObjectProperty<>();
  private final NotificationPane dataChangedNotification;
  private final BooleanProperty sampleColVisibleParameter = new SimpleBooleanProperty();
  // null = use feature list rows; non-null = use compound list with the given selection level
  private final ObjectProperty<@Nullable CompoundRowSelection> compoundRowSelection = new SimpleObjectProperty<>(
      null);
  private final List<TreeTableColumn<ModularFeatureListRow, String>> rawColumns = new ArrayList<>();
  private final FeatureTableContextMenu contextMenu;
  private final FeatureTableColumnMenuHelper contextMenuHelper;
  private final int SAMPLE_COLUMNS_THRESHOLD = 30;
  /**
   * Rows are changed in the feature list on any thread. Those changes are accumulated in the
   * listener and rows in table updated later.
   */
  private final DelayedListChangeListener<FeatureListRow> rowsChangedListener = new DelayedListChangeListener<>(
      Duration.millis(500), this::updateRows);
  // The compound list keeps its rows in a separate observable list from the flat feature-list rows.
  // Track which compound list we currently listen to so compound-row deletions/edits (which mutate
  // CompoundList.getRows() via setRows) refresh the table. Rewired whenever the compound list changes.
  private @Nullable CompoundList listenedCompoundList = null;

  /**
   * Package private to centralize creation in {@link FxFeatureTableController}
   */
  FeatureTableFX(@NotNull ParameterSet parameters) {
    this(parameters, FeatureTableOwner.UNDEFINED);
  }

  FeatureTableFX(@NotNull ParameterSet parameters, FeatureTableOwner tableOwner) {
    FeatureTableFXUtil.addInstance(this);
    setTableOwner(tableOwner);
    dataChangedNotification = new NotificationPane(table);
    setCenter(dataChangedNotification);

    initDataChangedNotification();

    initTableF1Help();

    // add dummy root
    TreeItem<ModularFeatureListRow> root = new TreeItem<>();
    root.setExpanded(true);
    table.setRoot(root);
    table.setShowRoot(false);
    // colored compound-hierarchy stripe drawn in the disclosure (indent) area; only visible when
    // the table is showing compound rows so plain feature tables look unchanged.
    table.setRowFactory(tv -> new CompoundHierarchyTreeTableRow(
        compoundRowSelection.isEqualTo(CompoundRowSelection.COMPOUNDS)));
    // simple plus button over the scroll bar
    // hard to change layout and add more components as layout is hard coded
    // still use it to show the context menu from there
    table.setTableMenuButtonVisible(true);

    table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
    table.getSelectionModel().setCellSelectionEnabled(true);
    table.setEditable(true);

    initFeatureListListener();

    this.parameters = parameters;
    rowTypesParameter = this.parameters.getParameter(FeatureTableFXParameters.showRowTypeColumns);
    featureTypesParameter = this.parameters.getParameter(
        FeatureTableFXParameters.showFeatureTypeColumns);

    rowItems = FXCollections.observableArrayList();
    filteredRowItems = new FilteredList<>(rowItems);
    // auto reflect filtered items to table
    Bindings.bindContent(root.getChildren(), filteredRowItems);

    // re-populate rows when the display mode is changed by the user
    compoundRowSelection.subscribe(_ -> updateRows());

    newColumnMap = new HashMap<>();
    initHandleDoubleClicks();
    contextMenu = new FeatureTableContextMenu(this);
    table.setContextMenu(contextMenu);

    // create custom button context menu to select columns
    contextMenuHelper = new FeatureTableColumnMenuHelper(this);
    // Adding additional menu options
    addContextMenuItem(contextMenuHelper, "Compact table", _ -> showCompactChromatographyColumns());
    addContextMenuItem(contextMenuHelper, "Toggle sample columns", _ -> toggleSampleColumns());
    addContextMenuItem(contextMenuHelper, "Toggle shape columns", _ -> toggleShapeColumns());
    addContextMenuItem(contextMenuHelper, "Toggle alignment columns",
        _ -> toggleAlignmentColumns());
    addContextMenuItem(contextMenuHelper, "Toggle ion identities", _ -> toggleIonIdentities());
    addContextMenuItem(contextMenuHelper, "Toggle library matches", _ -> toggleAnnotations());
    addContextMenuItem(contextMenuHelper, "Toggle lipid annotations",
        _ -> toggleLipidAnnotations(true));
    addContextMenuItem(contextMenuHelper, "Show only preferred annotation",
        _ -> showPreferredAnnotationOnly());

    final KeyCodeCombination keyCodeCopy = new KeyCodeCombination(KeyCode.C,
        KeyCombination.CONTROL_ANY);

    table.setOnKeyPressed(event -> {
      if (keyCodeCopy.match(event)) {
        copySelectionToClipboard(table);
        event.consume();
      }
    });

    table.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
      if (event.isControlDown() && event.getCode() == KeyCode.A) {
        // selecting everything causes feature table to freeze
        event.consume();
      } else {
        handleTableNavigationKey(event);
      }
    });

    table.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
      if (event.getCode() == KeyCode.DELETE) {
        final List<ModularFeatureListRow> rows = getSelectedRows();
        table.getSelectionModel().clearSelection();
        DeleteRowsModule.deleteWithConfirmationThisThread(featureListProperty.get(), rows);
      }
    });
  }

  private void initTableF1Help() {
    table.addEventHandler(KeyEvent.KEY_RELEASED, e -> {
      if (e.getCode() != KeyCode.F1) {
        return;
      }
      final DataType<?> selectedDataType = getSelectionModel().getSelectedCells().stream()
          .findFirst().map(TreeTablePosition::getTableColumn).map(c -> getNewColumnMap().get(c))
          .map(ColumnID::getDataType).orElse(null);
      switch (selectedDataType) {
        case PreferredAnnotationType _ -> DesktopService.getDesktop().openWebPage(
            "https://mzmine.github.io/mzmine_documentation/terminology/annotations.html#preferred-annotation");
        case null, default -> DesktopService.getDesktop().openWebPage(
            "https://mzmine.github.io/mzmine_documentation/module_docs/lc-ms_featdet/featdet_results/featdet_results.html");
      }
    });
  }

  /**
   * Opens quick column selection menu at the top + button over the scroll bar
   */
  public void showQuickColumnSelectionContextMenu() {
    contextMenuHelper.showContextMenu();
  }

  private void initDataChangedNotification() {
    final Button btnUpdateTable = FxButtons.createButton("Update table", null,
        FxIconUtil.getFontIcon(FxIcons.RELOAD), () -> {
          logger.finest("Rebuilding table");
          rebuild();
          dataChangedNotification.hide();
        });
    final Button closeTable = FxButtons.createButton("Hide", null,
        FxIconUtil.getFontIcon(FxIcons.X), () -> {
          logger.finest("Hiding notification");
          dataChangedNotification.hide();
        });

    final BorderPane notificationContent = new BorderPane(
        FxTextFlows.newTextFlow(TextAlignment.LEFT, FxTexts.text(
            "The data of this feature table seems to have changed. Do you want to update the table?")),
        null, FxLayout.newHBox(new Insets(0, FxLayout.DEFAULT_SPACE, 0, FxLayout.DEFAULT_SPACE),
        btnUpdateTable, closeTable), null, FxIconUtil.getFontIcon(FxIcons.EXCLAMATION_CIRCLE));
    dataChangedNotification.setGraphic(notificationContent);
    setTop(notificationContent);
    dataChangedNotification.hide();
  }

  /**
   * @return the default height or area DataType to show in the table
   */
  public Class<? extends HeightType> getDefaultAbundanceMeasureType() {
    return switch (parameters.getValue(FeatureTableFXParameters.defaultAbundanceMeasure)) {
      case Height -> HeightType.class;
      case Area -> AreaType.class;
      case NORMALIZED_HEIGHT -> {
        if (getFeatureList() != null && getFeatureList().hasRowType(NormalizedHeightType.class)
            && getFeatureList().hasFeatureType(NormalizedHeightType.class)) {
          yield NormalizedHeightType.class;
        }
        yield HeightType.class;
      }
      case NORMALIZED_AREA -> {
        if (getFeatureList() != null && getFeatureList().hasRowType(NormalizedAreaType.class)
            && getFeatureList().hasFeatureType(NormalizedHeightType.class)) {
          yield NormalizedAreaType.class;
        }
        yield AreaType.class;
      }
    };
  }

  /**
   * Applies when a new FeatureTableFX is created
   *
   * @return default visibility of shapes
   */
  public boolean getDefaultVisibilityOfShapes() {
    return parameters.getValue(FeatureTableFXParameters.defaultVisibilityOfShapes);
  }

  /**
   * Applies when a new FeatureTableFX is created
   *
   * @return default visibility of images in features
   */
  public boolean getDefaultVisibilityOfImages() {
    return parameters.getValue(FeatureTableFXParameters.defaultVisibilityOfImages);
  }

  /**
   * Applies when a new FeatureTableFX is created
   *
   * @return default visibility of ims charts in features
   */
  public boolean getDefaultVisibilityOfImsFeature() {
    return parameters.getValue(FeatureTableFXParameters.defaultVisibilityOfImsFeature);
  }

  /**
   * @return the maximum samples before deactivating the shapes columns
   */
  public int getMaximumSamplesForVisibleShapes() {
    return parameters.getValue(FeatureTableFXParameters.deactivateShapesGreaterNSamples);
  }

  private void setShapeColumnsVisible(boolean state) {
    setVisible(ColumnType.ROW_TYPE, FeatureShapeType.class, null, state);
    setVisible(ColumnType.ROW_TYPE, FeatureShapeMobilogramType.class, null, state);
    applyVisibilityParametersToAllColumns();
  }

  /**
   * toggle visibility of column and all sub columns
   */
  private void toggleColumnAndAllSubColumns(final Class<? extends DataType<?>> dataTypeClass) {
    final var columnEntry = getMainColumnEntry(dataTypeClass);
    toggleColumnVisibilityAndAllSubColumns(columnEntry);
  }

  private void toggleColumnVisibilityAndAllSubColumns(
      final Entry<TreeTableColumn<ModularFeatureListRow, ?>, ColumnID> columnEntry) {
    if (columnEntry == null) {
      return;
    }
    final ColumnID mainColumn = columnEntry.getValue();
    final boolean toggledState = !rowTypesParameter.isDataTypeVisible(mainColumn);
    setColumnVisibilityAndSubColumns(mainColumn, toggledState);
  }

  private void setColumnVisibilityAndSubColumns(final ColumnID mainColumn, final boolean visible) {
    setColumnVisibilityAndSubColumns(mainColumn, visible, true);
  }

  private void setColumnVisibilityAndSubColumns(final ColumnID mainColumn, final boolean visible,
      boolean applyVisibility) {

    // apply to all sub columns
    rowTypesParameter.setDataTypeVisible(mainColumn, visible);
    if (mainColumn.getDataType() instanceof SubColumnsFactory subFact) {
      for (int i = 0; i < subFact.getNumberOfSubColumns(); i++) {
        setVisible(ColumnType.ROW_TYPE, mainColumn.getDataType(), subFact.getType(i), visible);
      }
    }

    if (applyVisibility) {
      applyVisibilityParametersToAllColumns();
    }
  }

  private void toggleShapeColumns() {
    final var columnEntry = getMainColumnEntry(FeatureShapeType.class);
    if (columnEntry == null) {
      return;
    }

    final boolean toggledState = !rowTypesParameter.isDataTypeVisible(columnEntry.getValue());
    // set visibility of all types to the same
    setShapeColumnsVisible(toggledState);
  }


  private void toggleAlignmentColumns() {
    toggleColumnAndAllSubColumns(AlignmentMainType.class);
  }


  private void toggleIonIdentities() {
    final var columnEntry = getMainColumnEntry(IonIdentityListType.class);
    if (columnEntry == null) {
      return;
    }
    final ColumnID mainColumn = columnEntry.getValue();
    final boolean toggledState = !rowTypesParameter.isDataTypeVisible(mainColumn);

    setColumnVisibilityAndSubColumns(mainColumn, false, false);

    rowTypesParameter.setDataTypeVisible(mainColumn, toggledState);
    final String parentHeader = mainColumn.getUniqueIdString();
    final Class<? extends DataType<?>> parentType = (Class<? extends DataType<?>>) mainColumn.getDataType()
        .getClass();
    // basic
    setVisible(ColumnType.ROW_TYPE, parentType, IonNetworkIDType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, parentType, IonIdentityListType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, parentType, SizeType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, parentType, NeutralMassType.class, toggledState);

    // formula
    final ModularFeatureList flist = getFeatureList();
    boolean hasFormula =
        flist != null && flist.stream().flatMap(row -> row.getIonIdentities().stream())
            .anyMatch(ion -> ion.getMolFormulas().size() > 0);
    setVisible(ColumnType.ROW_TYPE, parentType, ConsensusFormulaListType.class,
        toggledState && hasFormula);
    setVisible(ColumnType.ROW_TYPE, parentType, SimpleFormulaListType.class,
        toggledState && hasFormula);
    setVisible(ColumnType.ROW_TYPE, parentType, FormulaMassType.class, toggledState && hasFormula);
    setVisible(ColumnType.ROW_TYPE, parentType, RdbeType.class, toggledState && hasFormula);
    setVisible(ColumnType.ROW_TYPE, parentType, MZType.class, toggledState && hasFormula);
    setVisible(ColumnType.ROW_TYPE, parentType, MzPpmDifferenceType.class,
        toggledState && hasFormula);
    setVisible(ColumnType.ROW_TYPE, parentType, MzAbsoluteDifferenceType.class,
        toggledState && hasFormula);
    setVisible(ColumnType.ROW_TYPE, parentType, IsotopePatternScoreType.class,
        toggledState && hasFormula);
    setVisible(ColumnType.ROW_TYPE, parentType, MsMsScoreType.class, toggledState && hasFormula);
    setVisible(ColumnType.ROW_TYPE, parentType, CombinedScoreType.class,
        toggledState && hasFormula);
    // keep states of all row types but check graphical columns
    applyVisibilityParametersToAllColumns();
  }

  private void toggleAnnotations() {
    Boolean visible = toggleSpectralLibAnnotations(false);
    visible = toggleLocalCsvLibAnnotations(visible, false);

    applyVisibilityParametersToAllColumns();
  }

  private void toggleLipidAnnotations(boolean applyVisibility) {
    final var lipidMatches = getMainColumnEntry(LipidMatchListType.class);
    if (lipidMatches == null) {
      return;
    }
    final boolean visible = !rowTypesParameter.isDataTypeVisible(lipidMatches.getValue());

    setColumnVisibilityAndSubColumns(lipidMatches.getValue(), false, false);

    setVisible(ColumnType.ROW_TYPE, LipidMatchListType.class, null, visible);
    setVisible(ColumnType.ROW_TYPE, LipidMatchListType.class, LipidMatchListType.class, visible);
    setVisible(ColumnType.ROW_TYPE, LipidMatchListType.class, AnnotationSummaryType.class, visible);
    setVisible(ColumnType.ROW_TYPE, LipidMatchListType.class, LipidSpectrumType.class, visible);
    setVisible(ColumnType.ROW_TYPE, LipidMatchListType.class, IonAdductType.class, visible);

    if (applyVisibility) {
      applyVisibilityParametersToAllColumns();
    }
  }

  private Boolean toggleSpectralLibAnnotations(boolean applyVisibility) {
    final var columnEntry = getMainColumnEntry(SpectralLibraryMatchesType.class);
    if (columnEntry == null) {
      return null;
    }

    final ColumnID mainColumn = columnEntry.getValue();
    final boolean toggledState = !rowTypesParameter.isDataTypeVisible(mainColumn);
    // first all invisible
    setColumnVisibilityAndSubColumns(mainColumn, false, false);

    rowTypesParameter.setDataTypeVisible(mainColumn, toggledState);
    final var parentType = (Class<? extends DataType<?>>) mainColumn.getDataType().getClass();

    // basic
    setVisible(ColumnType.ROW_TYPE, parentType, SpectralLibraryMatchesType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, parentType, IonAdductType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, parentType, MolecularStructureType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, parentType, SimilarityType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, parentType, AnnotationSummaryType.class, toggledState);

    if (applyVisibility) {
      applyVisibilityParametersToAllColumns();
    }
    return toggledState;
  }

  /**
   * @param masterState this state comes from other annotation columns that were already toggled
   *                    might be null if there was none
   */
  private Boolean toggleLocalCsvLibAnnotations(Boolean masterState, boolean applyVisibility) {
    final var columnEntry = getMainColumnEntry(CompoundDatabaseMatchesType.class);
    if (columnEntry == null) {
      return null;
    }

    final ColumnID mainColumn = columnEntry.getValue();
    final boolean toggledState = Objects.requireNonNullElse(masterState,
        !rowTypesParameter.isDataTypeVisible(mainColumn));
    // first all invisible
    setColumnVisibilityAndSubColumns(mainColumn, false, false);

    rowTypesParameter.setDataTypeVisible(mainColumn, toggledState);
    final var mainType = (Class<? extends DataType<?>>) mainColumn.getDataType().getClass();

    // csv compound database
    setVisible(ColumnType.ROW_TYPE, mainType, CompoundDatabaseMatchesType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, mainType, CompoundAnnotationScoreType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, mainType, FormulaType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, mainType, IonTypeType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, mainType, MolecularStructureType.class, toggledState);
    setVisible(ColumnType.ROW_TYPE, mainType, MzPpmDifferenceType.class, toggledState);

    if (applyVisibility) {
      applyVisibilityParametersToAllColumns();
    }
    return toggledState;
  }

  public void showPreferredAnnotationOnly() {
    final var dbMatches = getMainColumnEntry(CompoundDatabaseMatchesType.class);
    if (dbMatches != null) {
      setColumnVisibilityAndSubColumns(dbMatches.getValue(), false, false);
    }
    final var specMatches = getMainColumnEntry(SpectralLibraryMatchesType.class);
    if (specMatches != null) {
      setColumnVisibilityAndSubColumns(specMatches.getValue(), false, false);
    }
    final var lipidMatches = getMainColumnEntry(LipidMatchListType.class);
    if (lipidMatches != null) {
      setColumnVisibilityAndSubColumns(lipidMatches.getValue(), false, false);
    }
    final var preferredAnnotations = getMainColumnEntry(PreferredAnnotationType.class);
    if (preferredAnnotations != null) {
      setColumnVisibilityAndSubColumns(preferredAnnotations.getValue(), false);
      setVisible(ColumnType.ROW_TYPE, PreferredAnnotationType.class, null, true);
      setVisible(ColumnType.ROW_TYPE, PreferredAnnotationType.class, PreferredAnnotationType.class,
          true);
      setVisible(ColumnType.ROW_TYPE, PreferredAnnotationType.class, AnnotationSummaryType.class,
          true);
      setVisible(ColumnType.ROW_TYPE, PreferredAnnotationType.class, FormulaType.class, true);
      setVisible(ColumnType.ROW_TYPE, PreferredAnnotationType.class, IonTypeType.class, true);
      setVisible(ColumnType.ROW_TYPE, PreferredAnnotationType.class, MolecularStructureType.class,
          true);
      setVisible(ColumnType.ROW_TYPE, PreferredAnnotationType.class, ScoreType.class, true);
    }

    applyVisibilityParametersToAllColumns();
  }

  private void addContextMenuItem(FeatureTableColumnMenuHelper contextMenuHelper, String title,
      EventHandler<ActionEvent> action) {
    MenuItem item = new MenuItem(title);
    item.setOnAction(action);
    contextMenuHelper.getAdditionalMenuItems().add(item);
  }

  /**
   * Navigate between cells and parent rows, and handle the focused row's disclosure shortcuts.
   *
   * @param event key press dispatched to the table
   */
  private void handleTableNavigationKey(@NotNull final KeyEvent event) {
    final KeyCode code = event.getCode();
    final boolean left = code == KeyCode.LEFT || code == KeyCode.KP_LEFT;
    final boolean right = code == KeyCode.RIGHT || code == KeyCode.KP_RIGHT;
    final boolean enter = code == KeyCode.ENTER;
    if ((!left && !right && !enter) || event.getTarget() != table || event.isShiftDown()
        || event.isControlDown() || event.isAltDown() || event.isMetaDown()) {
      return;
    }

    final TreeTablePosition<ModularFeatureListRow, ?> focused = table.getFocusModel()
        .getFocusedCell();
    final TreeTableColumn<ModularFeatureListRow, ?> focusedColumn = focused.getTableColumn();
    final TreeItem<ModularFeatureListRow> item = focused.getTreeItem();
    if (enter) {
      if (focusedColumn == getDisclosureColumn() && item != null && !item.isLeaf()) {
        item.setExpanded(!item.isExpanded());
        event.consume();
      }
      return;
    }

    event.consume();
    final int columnIndex = table.getVisibleLeafIndex(focusedColumn);
    if (focused.getRow() < 0 || columnIndex < 0) {
      return;
    }

    final boolean rtl = table.getEffectiveNodeOrientation() == NodeOrientation.RIGHT_TO_LEFT;
    final boolean towardFirstColumn = left != rtl;
    final TreeTableColumn<ModularFeatureListRow, ?> nextColumn = table.getVisibleLeafColumn(
        columnIndex + (towardFirstColumn ? -1 : 1));
    if (nextColumn != null) {
      table.getSelectionModel().clearAndSelect(focused.getRow(), nextColumn);
      table.scrollToColumn(nextColumn);
      return;
    }

    if (!towardFirstColumn || item == null) {
      return;
    }

    if (!item.isLeaf() && item.isExpanded()) {
      item.setExpanded(false);
      return;
    }

    final int parentRow = table.getRow(item.getParent());
    if (parentRow >= 0) {
      table.getSelectionModel().clearAndSelect(parentRow, focusedColumn);
      table.scrollTo(parentRow);
    }
  }


  /**
   * Listens to update the table if a row is added/removed to/from the feature list.
   */
  public void updateRows() {
    FxThread.runLater(() -> {
      final TreeItem<ModularFeatureListRow> selectedRow = table.getSelectionModel()
          .getSelectedItem();
      table.getSelectionModel().clearSelection(); // leads to npe or index out of bound
      // discard child filtered lists of the previous tree before rebuilding
      childFilteredLists.clear();
      // make sure we are listening to the active compound list's rows (it may have been created or
      // replaced after the feature list was first shown)
      rewireCompoundListRowsListener();
      final ModularFeatureList flist = getFeatureList();
      if (flist == null) {
        rowItems.clear();
        return;
      }
      final List<TreeItem<ModularFeatureListRow>> newRows;

      final CompoundRowSelection selection = compoundRowSelection.get();
      final CompoundList compoundList = flist.getCompoundList();
      if (selection != null && compoundList != null) {
        if (selection == CompoundRowSelection.COMPOUNDS) {
          newRows = compoundList.getRowsCopy().stream().map(this::createTreeRow).toList();
        } else {
          // ALL_MAJOR_IONS or ALL_ISOTOPES: flat list of member rows
          // TODO check if we want to show isotopes again as tree
          newRows = compoundList.getRowsCopy(selection).stream()
              .map(row -> new TreeItem<>((ModularFeatureListRow) row)).toList();
        }
      } else {
        // create new list - filtering is applied automatically and table items updated
        // work with copy of rows as rows may change during stream throwing exception
        final List<FeatureListRow> rows = flist.getRowsCopy();
        newRows = rows.stream().map(row -> new TreeItem<>((ModularFeatureListRow) row)).toList();
      }

      rowItems.setAll(newRows);

      // a freshly built tree has new (unfiltered) child lists; re-apply the active filter so the
      // new rows immediately reflect it (children hidden / parents expanded as needed).
      applyCurrentRowFilter();

      if (selectedRow != null) {
        FeatureTableFXUtil.selectAndScrollTo(selectedRow.getValue(), this);
      }

      // this applies the last sorting the the new rows
      table.sort();
    });
  }

  /**
   * Collapse every expandable row so only the top-level (compound) rows remain visible. No-op for
   * flat feature tables that have no member children.
   */
  public void collapseAllRows() {
    FxThread.runLater(() -> {
      for (final TreeItem<ModularFeatureListRow> item : rowItems) {
        item.setExpanded(false);
      }
    });
  }

  /**
   * Expand every top-level row so all member children become visible.
   */
  public void expandAllRows() {
    FxThread.runLater(() -> {
      for (final TreeItem<ModularFeatureListRow> item : rowItems) {
        item.setExpanded(true);
      }
    });
  }

  /**
   * Keep {@link #rowsChangedListener} attached to the active compound list's rows so compound-row
   * deletions / edits (which mutate {@link CompoundList#getRows()} rather than the flat
   * feature-list rows) refresh the table. Idempotent: only re-attaches when the compound list
   * reference actually changed (including becoming null).
   */
  private void rewireCompoundListRowsListener() {
    final ModularFeatureList flist = getFeatureList();
    final CompoundList current = flist == null ? null : flist.getCompoundList();
    if (current == listenedCompoundList) {
      return;
    }
    if (listenedCompoundList != null) {
      listenedCompoundList.getRows().removeListener(rowsChangedListener);
    }
    listenedCompoundList = current;
    if (current != null) {
      current.getRows().addListener(rowsChangedListener);
    }
  }

  private TreeItem<ModularFeatureListRow> createTreeRow(ModularCompoundRow compound) {
    final TreeItem<ModularFeatureListRow> root = new TreeItem<>(compound);

    // back the children by a filtered list so "filter children" can hide non-matching members
    // while keeping TreeItem identity (selection / expansion) stable.
    final ObservableList<TreeItem<ModularFeatureListRow>> members = FXCollections.observableArrayList();
    for (CompoundFeatureMember member : compound.getCompoundMembers()) {
      members.add(new TreeItem<>((ModularFeatureListRow) member.row()));
    }
    final FilteredList<TreeItem<ModularFeatureListRow>> filteredMembers = new FilteredList<>(
        members);
    Bindings.bindContent(root.getChildren(), filteredMembers);
    childFilteredLists.add(filteredMembers);
    return root;
  }

  /**
   * Apply a row filter to the tree. The non-RT filters are evaluated on both the top-level rows and
   * their member children: a compound row is kept when it matches itself or when any of its members
   * match (in which case it is expanded so the match is visible). RT is special and only ever
   * filters the top-level rows.
   *
   * @param filter         the filter to apply, or null to clear filtering
   * @param filterChildren when true, non-matching member rows are hidden; otherwise all members of
   *                       a retained compound stay visible
   */
  public void applyTreeRowFilter(@Nullable final TableFeatureListRowFilter filter,
      final boolean filterChildren) {
    this.currentRowFilter = filter;
    this.filterChildren = filterChildren;
    applyCurrentRowFilter();
    // changing the filter predicate re-populates the filtered list but does not re-trigger the
    // TreeTableView's active column sort — re-apply it so rows stay sorted by the active sorter.
    table.sort();
  }

  /**
   * (Re)apply {@link #currentRowFilter} / {@link #filterChildren} to the current tree. Child
   * predicates are set first so that the top-level predicate sees the already-filtered children.
   */
  private void applyCurrentRowFilter() {
    final TableFeatureListRowFilter filter = currentRowFilter;

    // 1) children: hidden only when filtering children is on and a filter is present
    final Predicate<TreeItem<ModularFeatureListRow>> childPredicate;
    if (filter == null || !filterChildren) {
      childPredicate = _ -> true;
    } else {
      childPredicate = child -> {
        final ModularFeatureListRow row = child.getValue();
        return row != null && filter.matchesAllExceptRT(row);
      };
    }
    for (final FilteredList<TreeItem<ModularFeatureListRow>> children : childFilteredLists) {
      children.setPredicate(childPredicate);
    }

    // 2) top level: RT on the top row, plus self-or-any-child match for the non-RT filters
    filteredRowItems.setPredicate(item -> {
      if (filter == null) {
        return true;
      }
      final ModularFeatureListRow row = item.getValue();
      if (row == null) {
        return false;
      }
      if (!filter.matchesRT(row)) {
        return false;
      }
      return filter.matchesAllExceptRT(row) || anyChildMatchesNonRt(item, filter);
    });

    // 3) expand compounds that are kept only because a member matched, so the match is visible
    if (filter != null) {
      for (final TreeItem<ModularFeatureListRow> item : rowItems) {
        final ModularFeatureListRow row = item.getValue();
        if (row == null) {
          continue;
        }
        if (filter.matchesRT(row) && !filter.matchesAllExceptRT(row) && anyChildMatchesNonRt(item,
            filter)) {
          item.setExpanded(true);
        }
      }
    }
  }

  /**
   * @return true if any (currently visible) member of {@code item} passes the non-RT filters. When
   * "filter children" is on the non-matching members are already hidden, so a match still implies a
   * visible member; when off all members are present and searched.
   */
  private static boolean anyChildMatchesNonRt(@NotNull final TreeItem<ModularFeatureListRow> item,
      @NotNull final TableFeatureListRowFilter filter) {
    for (final TreeItem<ModularFeatureListRow> child : item.getChildren()) {
      final ModularFeatureListRow row = child.getValue();
      if (row != null && filter.matchesAllExceptRT(row)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Add all columns of {@link FeatureListRow} data
   *
   * @param flist a summary RowData instance with all present {@link DataType}
   */
  public void addColumns(FeatureList flist) {
    if (flist == null) {
      return;
    }

    // useful for debugging and seeing how many cells are empty / full
//    logTableFillingRatios(flist);

    //    logger.info("Adding columns to table");
    // for all data columns available in "data"
    assert flist instanceof ModularFeatureList : "Feature list is not modular";
    ModularFeatureList featureList = (ModularFeatureList) flist;

    // add main column for row types to show name of feature list
    TreeTableColumn<ModularFeatureListRow, String> rowCol = new TreeTableColumn<>();

    String totalRowsStr;
    if (flist.getCompoundList() != null) {
      totalRowsStr = String.format("%d compound rows; %d total rows",
          flist.getCompoundList().size(), flist.getRows().size());
    } else {
      totalRowsStr = String.format("%d total rows", flist.getRows().size());
    }

    // Add raw data file label
    final ObservableValue<String> title = Bindings.size(getFilteredRowItems()).map(
        nrows -> "%d filtered rows (%s) in %s".formatted(nrows.intValue(), totalRowsStr,
            flist.getName()));
    Label headerLabel = FxLabels.newLabel(title);

    if (flist.getRawDataFiles().size() == 1) {
      RawDataFile raw = flist.getRawDataFiles().get(0);
      headerLabel.setTextFill(raw.getColor());
      headerLabel.setGraphic(FxIconUtil.getFileIconNode(raw.getColor()));
    }
    rowCol.setGraphic(headerLabel);

    if (flist.getCompoundList() != null) {
      addColumn(rowCol, DataTypes.get(CompoundIdType.class));
    }

    // add row types
    featureList.getRowTypes().forEach(dataType -> addColumn(rowCol, dataType));

    sortColumn(rowCol);

    // finally add row column to table
    table.getColumns().add(rowCol);

    // set the default sorting to the previous column or if none selected to the HeightType column
    if (table.getSortOrder().isEmpty()) {
      // Find the HeightType column and set it as the default sort column
      for (TreeTableColumn<ModularFeatureListRow, ?> column : rowCol.getColumns()) {
        ColumnID columnId = newColumnMap.get(column);
        if (columnId != null && columnId.getDataType() instanceof HeightType) {
          column.setSortType(TreeTableColumn.SortType.DESCENDING);
          table.getSortOrder().add(column);
          break;
        }
      }
    }

    // add features
    addFeaturesColumns();
  }

  private static void logTableFillingRatios(final FeatureList flist) {
    long rowValues = flist.getRowTypes().stream().mapToLong(
        type -> flist.stream().map(row -> row.get(type)).filter(Objects::nonNull).count()).sum();
    long featureValues = flist.getFeatureTypes().stream().mapToLong(
            type -> flist.streamFeatures().map(f -> f.get(type)).filter(Objects::nonNull).count())
        .sum();

    long totalRowCells = (long) flist.getRowTypes().size() * flist.getNumberOfRows();
    long totalFeatureCells = (long) flist.getFeatureTypes().size() * flist.streamFeatures().count();

    // Just logging to see how full a table is
    final Predicate<DataType> inMemoryColumns = type -> switch (type) {
      case IntegerType _, DoubleType _, FloatType _, FloatRangeType _, DoubleRangeType _,
           AlignmentMainType _, DetectionType _ -> false;
      default -> true;
    };
    logger.fine("""
        Types:
        Row types: %s
        Feature types: %s
        Rows: %d
        Fill stats:
        Row cells (%d types): %d / %d (%.1f)
        Feature cells (%d types): %d / %d (%.1f)""".formatted( //
        flist.getRowTypes().stream() //
            .filter(inMemoryColumns)//
            .map(t -> "%s (%s)".formatted(t.getUniqueID(), t.getClass().getSimpleName()))
            .collect(Collectors.joining(", ")),//
        flist.getFeatureTypes().stream()//
            .filter(inMemoryColumns)//
            .map(t -> "%s (%s)".formatted(t.getUniqueID(), t.getClass().getSimpleName()))
            .collect(Collectors.joining(", ")),//
        flist.getNumberOfRows(), //
        flist.getRowTypes().size(), rowValues, totalRowCells,
        (rowValues / (double) totalRowCells) * 100, //
        flist.getFeatureTypes().size(), featureValues, totalFeatureCells,
        (featureValues / (double) totalFeatureCells) * 100));
  }

  private void sortColumn(final TreeTableColumn<ModularFeatureListRow, String> parentColumn) {
    // list order of most important columns
    Map<DataType, Integer> prioMap = DataTypes.getDataTypeOrderFeatureTable();
    parentColumn.getColumns().sort(
        Comparator.comparingInt(col -> Math.min(((TreeTableColumn) col).getColumns().size(), 1))
            .thenComparingInt(col -> {
              var dataType = newColumnMap.get(col).getDataType();
              // only the important columns are listed. put rest at end
              return prioMap.getOrDefault(dataType, 99999999);
            }));
  }


  /**
   * Add a new column to the table
   *
   * @param rowCol   the row column where all rowTypes are added
   * @param dataType the new data type
   */
  public void addColumn(final TreeTableColumn<ModularFeatureListRow, String> rowCol,
      DataType dataType) {
    if (getFeatureList() == null) {
      return;
    }
    if (dataType instanceof MinSamplesRequirement req
        && req.getMinSamples() > getFeatureList().getNumberOfRawDataFiles()) {
      return;
    }

    // Is feature type?
    var col = dataType.createColumn(null, null);
    if (col == null) {
      return;
    }

    if (dataType instanceof ExpandableType) {
      setupExpandableColumn(dataType, col, ColumnType.ROW_TYPE, null);
    }

    // only offer the normalized option in the box plot header if this feature list has the
    // normalized feature type - the box plots use the per sample feature values
    if (col instanceof MetadataHeaderColumn<?, ?> metadataHeader
        && dataType instanceof AbstractBoxPlotType boxPlotType) {
      final AbundanceMeasure normalized = boxPlotType.getNormalizedAbundanceMeasure();
      metadataHeader.setNormVisible(getFeatureList().hasFeatureType(normalized.type()));
    }

    // Add row column
    rowCol.getColumns().add(col);

    registerColumn(col, ColumnType.ROW_TYPE, dataType, null);
    if (!(dataType instanceof ExpandableType)) {
      // Hide area bars and area share columns, if there is only one raw data file in the feature list
      if ((dataType instanceof AreaBoxPlotType || dataType instanceof AreaShareType)
          && getFeatureList().getNumberOfRawDataFiles() == 1) {
        col.setVisible(false);
      } else {
        recursivelyApplyVisibilityParameterToColumn(col);
      }
    }
  }

  private Entry<TreeTableColumn<ModularFeatureListRow, ?>, ColumnID> getMainColumnEntry(
      Class<? extends DataType> dtClass) {
    DataType type = DataTypes.get(dtClass);
    for (var col : newColumnMap.entrySet()) {
      var colID = col.getValue();
      if (type.equals(colID.getDataType()) && colID.getSubColIndex() == -1
          && colID.getType() == ColumnType.ROW_TYPE) {
        return col;
      }
    }
    return null;
  }

  /**
   * Registers a data type column and all it's sub colums to the
   * {@link FeatureTableFX#newColumnMap}.
   */
  private void registerColumn(@NotNull TreeTableColumn<ModularFeatureListRow, ?> column,
      @NotNull ColumnType type, @NotNull DataType<?> dataType, @Nullable RawDataFile file) {
    newColumnMap.put(column, new ColumnID(dataType, type, file, -1));

    // add all sub columns to the list (not for range types - no need to only show one)
    // the main data type is set to subcolumns as data type.
    if (dataType instanceof SubColumnsFactory && !column.getColumns().isEmpty()
        && !(dataType instanceof NumberRangeType)) {
      int i = 0;
      for (TreeTableColumn<ModularFeatureListRow, ?> subCol : column.getColumns()) {
        newColumnMap.put(subCol, new ColumnID(dataType, type, file, i));
        i++;
      }
    }
  }

  private void setupExpandableColumn(DataType<?> dataType,
      TreeTableColumn<ModularFeatureListRow, ?> col, ColumnType colType, RawDataFile dataFile) {
    // Initialize buddy(expanded/hidden for hidden/expanded respectively) column and it's data type
    TreeTableColumn<ModularFeatureListRow, ?> buddyCol = null;
    DataType<?> buddyDataType = null;
    // Find column's buddy
    for (Entry<TreeTableColumn<ModularFeatureListRow, ?>, ColumnID> entry : newColumnMap.entrySet()) {
      if (Objects.equals(entry.getValue().getDataType().getClass(),
          ((ExpandableType) dataType).getBuddyTypeClass()) && Objects.equals(
          entry.getValue().getType(), colType) && Objects.equals(entry.getValue().getRaw(),
          dataFile)) {
        buddyCol = entry.getKey();
        buddyDataType = entry.getValue().getDataType();
      }
    }

    // If buddyCol == null, then only one of the two buddy columns was initialized(so, do nothing)
    if (buddyCol == null) {
      return;
    }

    // Set expanding headers
    col.setGraphic(createExpandableHeader(dataType, col, buddyCol));
    buddyCol.setGraphic(createExpandableHeader(buddyDataType, buddyCol, col));

    // Set columns visibility state
    if (((ExpandableType) dataType).isExpandedType()) {
      col.setVisible(false);
    } else {
      buddyCol.setVisible(false);
    }
  }

  Node createExpandableHeader(DataType<?> dataType, TreeTableColumn<ModularFeatureListRow, ?> col,
      TreeTableColumn<ModularFeatureListRow, ?> buddyCol) {
    // Create labels to process mouse click event(text for sorting, button for expanding)
    Label headerText = new Label(dataType.getHeaderString());

    Label headerButton = new Label(" " + ((ExpandableType) dataType).getSymbol() + " ");
    headerButton.setTextFill(Color.rgb(80, 80, 80));

    HBox headerLabel = new HBox(headerButton, headerText);
    headerLabel.setAlignment(Pos.CENTER);

    // Define mouse click behaviour
    headerButton.setOnMousePressed(event -> {
      boolean visible = col.isVisible();
      col.setVisible(!visible);
      buddyCol.setVisible(visible);
    });

    // Add labels to the column headers
    col.setGraphic(headerLabel);
    col.setText("");

    return headerLabel;
  }

  @NotNull
  public FilteredList<TreeItem<ModularFeatureListRow>> getFilteredRowItems() {
    return filteredRowItems;
  }

  /**
   * Sets visibility of all data type columns.
   *
   * @param rowVisibilityMap     Map containing row types names and their visibility values
   * @param featureVisibilityMap Map containing feature types names and their visibility values
   */
  protected void updateColumnsVisibilityParameters(Map<String, Boolean> rowVisibilityMap,
      Map<String, Boolean> featureVisibilityMap) {
    if (getFeatureList() == null) {
      return;
    }

    // Update visibility parameters
    rowTypesParameter.setDataTypesAndVisibility(rowVisibilityMap);
    featureTypesParameter.setDataTypesAndVisibility(featureVisibilityMap);
    applyVisibilityParametersToAllColumns();
  }

  /**
   * Applies visibility settings to the column and it's child columns.
   *
   * @param column
   */
  private void recursivelyApplyVisibilityParameterToColumn(TreeTableColumn column) {
    ColumnID id = newColumnMap.get(column);

    final boolean sampleColsVisible = sampleColVisibleParameter.getValue();

    if (id == null) {
      column.getColumns()
          .forEach(col -> recursivelyApplyVisibilityParameterToColumn((TreeTableColumn) col));
      return;
    }

    boolean visible;
    if (id.getType() == ColumnType.FEATURE_TYPE) {
      // for large datasets sampleColsVisible is false
      visible = sampleColsVisible && featureTypesParameter.isDataTypeVisible(id);
    } else {
      visible = rowTypesParameter.isDataTypeVisible(id);
    }
    column.setVisible(visible);
    // always hide sub columns if parent is invisible
    if (!visible) {
      for (final var sub : column.getColumns()) {
        if (sub instanceof TreeTableColumn<?, ?> subCol) {
          subCol.setVisible(false);
        }
      }
    } else {
      column.getColumns()
          .forEach(col -> recursivelyApplyVisibilityParameterToColumn((TreeTableColumn) col));
    }
  }

  private void toggleSampleColumns() {
    // flip
    sampleColVisibleParameter.setValue(!sampleColVisibleParameter.getValue());
    // sample specific columns are only created if needed
    if (rawColumns.isEmpty()) {
      // add features
      addFeaturesColumns();
    }

    applyVisibilityParametersToAllColumns();
  }

  public void applyVisibilityParametersToAllColumns() {
    // do not show raw file columns if hidden
    for (TreeTableColumn<ModularFeatureListRow, String> col : rawColumns) {
      col.setVisible(sampleColVisibleParameter.get());
    }

    table.getColumns().forEach(this::recursivelyApplyVisibilityParameterToColumn);
  }

  private void addFeaturesColumns() {
    // only create feature columns if they are visible
    rawColumns.clear();
    if (getFeatureList() == null || !sampleColVisibleParameter.get()) {
      return;
    }

    final int numSamples = getFeatureList().getNumberOfRawDataFiles();
    if (numSamples > SAMPLE_COLUMNS_THRESHOLD) {
      if (!DialogLoggerUtil.showDialogYesNo("Show sample columns?", """
          Showing sample columns for %d samples may take time and slow down mzmine. \
          Consider using the statistics dashboard and box plot columns instead for an overview.""".formatted(
          numSamples))) {
        return;
      }
    }

    // Add feature columns for each raw file
    for (RawDataFile dataFile : getFeatureList().getRawDataFiles()) {
      TreeTableColumn<ModularFeatureListRow, String> sampleCol = new TreeTableColumn<>();

      // Add raw data file label
      Label headerLabel = new Label(dataFile.getName());
      headerLabel.setTextFill(dataFile.getColor());
      headerLabel.setGraphic(FxIconUtil.getFileIconNode(dataFile.getColor()));
      sampleCol.setGraphic(headerLabel);

      // Add sub columns of feature
      for (DataType ftype : getFeatureList().getFeatureTypes()) {
        if (ftype instanceof ImageType && !(dataFile instanceof ImagingRawDataFile)) {
          // non-imaging files don't need a image column
          continue;
        } else if (ftype instanceof FeatureShapeIonMobilityRetentionTimeHeatMapType && (
            !(dataFile instanceof IMSRawDataFile) || dataFile instanceof ImagingRawDataFile)) {
          // non ims files or ims-imaging files don't need a ims trace column
          continue;
        }

        TreeTableColumn<ModularFeatureListRow, ?> subCol = ftype.createColumn(dataFile, null);
        if (subCol != null) {
          if (ftype instanceof ExpandableType) {
            setupExpandableColumn(ftype, subCol, ColumnType.FEATURE_TYPE, dataFile);
          }
          sampleCol.getColumns().add(subCol);
          registerColumn(subCol, ColumnType.FEATURE_TYPE, ftype, dataFile);
          //          newColumnMap.put(subCol, new ColumnID(ftype, ColumnType.FEATURE_TYPE, dataFile));
          if (!(ftype instanceof ExpandableType)) {
            recursivelyApplyVisibilityParameterToColumn(subCol);
          }
        }
      }
      // Add sample column
      // NOTE: sample column is not added to the columnMap
      sortColumn(sampleCol);
      rawColumns.add(sampleCol);
    }
    // bulk add columns
    table.getColumns().addAll(rawColumns);
  }

  /**
   * Keep cell actions on the click event and restrict JavaFX's branch toggle to the disclosure
   * column.
   */
  private void initHandleDoubleClicks() {
    table.addEventFilter(MouseEvent.MOUSE_PRESSED, this::suppressBranchDoubleClick);
    table.addEventFilter(MouseEvent.MOUSE_RELEASED, this::suppressBranchDoubleClick);
    table.setOnMouseClicked(this::handleClickOnCell);
  }

  /**
   * Suppress JavaFX's branch toggle outside the disclosure column.
   *
   * @param event mouse press or release
   */
  private void suppressBranchDoubleClick(@NotNull final MouseEvent event) {
    // decision: JavaFX toggles on even click counts, including the fourth click.
    if (event.getButton() != MouseButton.PRIMARY || event.getClickCount() < 2
        || event.getClickCount() % 2 != 0) {
      return;
    }

    final TreeTableCell<ModularFeatureListRow, ?> cell = getClickedCell(event);
    if (cell != null && !cell.getTableRow().getTreeItem().isLeaf()
        && cell.getTableColumn() != getDisclosureColumn()) {
      event.consume();
    }
  }

  /**
   * Resolve the live table cell from the picked node, which can be a cell graphic.
   *
   * @param event mouse event in the table
   * @return the picked cell if its row has an item, otherwise null
   */
  @SuppressWarnings("unchecked")
  private @Nullable TreeTableCell<ModularFeatureListRow, ?> getClickedCell(
      @NotNull final MouseEvent event) {
    for (Node node = event.getPickResult().getIntersectedNode(); node != null && node != table;
        node = node.getParent()) {
      if (node instanceof TreeTableCell<?, ?> cell) {
        if (cell.getTreeTableView() == table && cell.getTableRow() != null
            && cell.getTableRow().getTreeItem() != null) {
          return (TreeTableCell<ModularFeatureListRow, ?>) cell;
        }
        return null;
      }
    }
    return null;
  }

  /**
   * Find the column where JavaFX displays row disclosure.
   *
   * @return the configured tree column or the first visible column, if available
   */
  private @Nullable TreeTableColumn<ModularFeatureListRow, ?> getDisclosureColumn() {
    final TreeTableColumn<ModularFeatureListRow, ?> treeColumn = table.getTreeColumn();
    return treeColumn == null ? table.getVisibleLeafColumn(0) : treeColumn;
  }

  /**
   * Run the double-click action associated with the picked row and column.
   *
   * @param event mouse click in the table
   */
  private void handleClickOnCell(@NotNull final MouseEvent event) {
    if (event.getClickCount() != 2 || event.getButton() != MouseButton.PRIMARY) {
      return;
    }

    final ModularFeatureList featureList = getFeatureList();
    final TreeTableCell<ModularFeatureListRow, ?> cell = getClickedCell(event);
    if (featureList == null || cell == null) {
      return;
    }

    final TreeTableColumn<ModularFeatureListRow, ?> column = cell.getTableColumn();
    final TreeItem<ModularFeatureListRow> treeItem = cell.getTableRow().getTreeItem();
    final ModularFeatureListRow row = treeItem.getValue();
    if (row == null || !(column.getUserData() instanceof DataType<?> dataType)) {
      return;
    }

    // decision: JavaFX handles expansion in the disclosure cell before the click event arrives.
    if (column == getDisclosureColumn() && (!treeItem.isLeaf()
        || dataType instanceof CompoundIdType)) {
      event.consume();
      return;
    }

    final ColumnID id = newColumnMap.get(column);
    final ObservableValue<?> value = column.getCellObservableValue(treeItem);
    if (id == null || value == null) {
      return;
    }

    final List<RawDataFile> files = new ArrayList<>();
    if (id.getType() == ColumnType.ROW_TYPE) {
      files.addAll(featureList.getRawDataFiles());
    } else if (id.getRaw() != null) {
      files.add(id.getRaw());
    }

    // Only subcolumns have a parent data type.
    final DataType<?> superDataType = id.getDataType().equals(dataType) ? null : id.getDataType();
    final Runnable action = dataType.getDoubleClickAction(this, row, files, superDataType,
        value.getValue());
    if (action != null) {
      event.consume();
      MZmineCore.getTaskController()
          .addTask(new FeatureTableDoubleClickTask(action, featureList, dataType));
    }
  }

  public List<ModularFeatureListRow> getSelectedRows() {
    return table.getSelectionModel().getSelectedItems().stream().map(TreeItem::getValue)
        .collect(Collectors.toList());
  }

  public ObservableList<TreeItem<ModularFeatureListRow>> getSelectedTableRows() {
    return table.getSelectionModel().getSelectedItems();
  }

  @Nullable
  public ModularFeatureListRow getSelectedRow() {
    return table.getSelectionModel().getSelectedItem() != null ? table.getSelectionModel()
        .getSelectedItem().getValue() : null;
  }

  /**
   * @return A set of selected data types. Does not contain duplicates if multiple cells of the same
   * type were selected. Does not contain null.
   */
  public Set<DataType<?>> getSelectedDataTypes(@NotNull ColumnType columnType) {
    ObservableList<TreeTablePosition<ModularFeatureListRow, ?>> selectedCells = table.getSelectionModel()
        .getSelectedCells();

    // HashSet so we don't have to bother with duplicates.
    Set<DataType<?>> dataTypes = new HashSet<>();
    selectedCells.forEach(cell -> {
      ColumnID columnID = newColumnMap.get(cell.getTableColumn());
      if (columnID != null && columnID.getType() == columnType) {
        dataTypes.add(columnID.getDataType());
      }
    });
    return Collections.unmodifiableSet(dataTypes);
  }

  /**
   * @return A set of selected data types. Does not contain duplicates if multiple cells of the same
   * file were selected. Does not contain null.
   */
  public Set<RawDataFile> getSelectedRawDataFiles() {
    ObservableList<TreeTablePosition<ModularFeatureListRow, ?>> selectedCells = table.getSelectionModel()
        .getSelectedCells();

    // HashSet so we don't have to bother with duplicates.
    Set<RawDataFile> rawDataFiles = new HashSet<>();
    selectedCells.forEach(cell -> {
      ColumnID columnID = newColumnMap.get(cell.getTableColumn());
      if (columnID != null && columnID.getType() == ColumnType.FEATURE_TYPE) {
        rawDataFiles.add(columnID.getRaw());
      }
    });
    return Collections.unmodifiableSet(rawDataFiles);
  }

  /**
   * @return A list of the selected features.
   */
  public List<ModularFeature> getSelectedFeatures() {
    ObservableList<TreeTablePosition<ModularFeatureListRow, ?>> selectedCells = table.getSelectionModel()
        .getSelectedCells();

    // HashSet so we don't have to bother with duplicates.
    Set<ModularFeature> features = new LinkedHashSet<>();
    selectedCells.forEach(cell -> {
      // get file of the selected column
      if (cell == null) {
        return;
      }
      ColumnID id = newColumnMap.get(cell.getTableColumn());
      if (id != null) {
        RawDataFile file = id.getRaw();
        ModularFeature feature = cell.getTreeItem().getValue().getFeature(file);
        if (feature != null) {
          features.add(feature);
        }
      }
    });
    return List.copyOf(features);
  }

  @Nullable
  public ModularFeature getSelectedFeature() {
    TreeTablePosition<ModularFeatureListRow, ?> focusedCell = table.getFocusModel()
        .getFocusedCell();
    if (focusedCell == null) {
      return null;
    }
    ColumnID id = newColumnMap.get(focusedCell.getTableColumn());
    if (id != null && id.getRaw() != null) {
      return focusedCell.getTreeItem().getValue().getFeature(id.getRaw());
    }
    return null;
  }

  @Nullable
  public ModularFeatureList getFeatureList() {
    return featureListProperty.get();
  }

  public void setFeatureList(ModularFeatureList featureList) {
    featureListProperty.set(featureList);
  }

  public ObjectProperty<ModularFeatureList> featureListProperty() {
    return featureListProperty;
  }

  public ObjectProperty<@Nullable CompoundRowSelection> compoundRowSelectionProperty() {
    return compoundRowSelection;
  }

  public @Nullable CompoundRowSelection getCompoundRowSelection() {
    return compoundRowSelection.get();
  }

  public void setCompoundRowSelection(@Nullable CompoundRowSelection selection) {
    compoundRowSelection.set(selection);
  }

  /**
   * Initialises a listener to update the tables' contents to the current feature list. Also adds
   * and removes the row changed listener.
   */
  private void initFeatureListListener() {
    final DataTypesChangedListener listener = (_, _) -> {
      dataChangedNotification.show();
    };

    featureListProperty().addListener((_, oldValue, newValue) -> {
      FxThread.runLater(() -> {
        updateFeatureList(oldValue, newValue);
      });
      if (newValue != null) {
        newValue.addRowDataTypesChangedListener(listener);
        newValue.addFeaturesDataTypesChangedListener(listener);
      }
      if (oldValue != null) {
        oldValue.removeRowDataTypesChangedListener(listener);
        oldValue.addFeaturesDataTypesChangedListener(listener);
      }
    });
  }

  /**
   * Removes the listener to the old feature list, clears the table and adds the new feature list,
   * builds the columns and adds required listeners.
   */
  private void updateFeatureList(@Nullable ModularFeatureList oldFeatureList,
      @Nullable ModularFeatureList newFeatureList) {
    table.getSelectionModel().clearSelection(); // leads to npe or index out of bound
    // Clear old columns - rows are bound to filtered list
    table.getColumns().clear();
    rowItems.clear();
    newColumnMap.clear();

    // remove the old listener
    if (oldFeatureList != null) {
      oldFeatureList.getRows().removeListener(rowsChangedListener);
    }
    // detach/attach the compound-list rows listener for the new feature list (handles null too)
    rewireCompoundListRowsListener();
    if (newFeatureList == null) {
      return;
    }
    contextMenu.onFeatureListChanged(newFeatureList);

    // too many samples slow down the table - therefore do not show sample specific columns then
    sampleColVisibleParameter.setValue(
        newFeatureList.getNumberOfRawDataFiles() <= SAMPLE_COLUMNS_THRESHOLD);

    // decision: prefer compound list if available when a new feature list is loaded
    compoundRowSelection.set(
        newFeatureList.hasCompoundList() ? CompoundRowSelection.COMPOUNDS : null);

    addColumns(newFeatureList);
    // first check if feature list is too large
    applyDefaultColumnVisibilities();
    if (newFeatureList.getNumberOfRawDataFiles() > getMaximumSamplesForVisibleShapes()) {
      showCompactChromatographyColumns();
    }

    updateRows();

    // reflect the changes to the feature list in the table
    newFeatureList.getRows().addListener(rowsChangedListener);
  }

  /**
   * Repopulates the feature table. Also re-creates columns, eg. after a new data type was added
   * from the gui.
   */
  public void rebuild() {
    final ModularFeatureList flist = getFeatureList();
    final ModularFeatureListRow row = getSelectedRow();
    table.getSelectionModel().clearSelection();
    updateFeatureList(flist, flist);
    FeatureTableFXUtil.selectAndScrollTo(row, this);
  }

  /**
   * Apply default visibility to all columns
   */
  private void applyDefaultColumnVisibilities() {
    setShapeColumnsVisible(getDefaultVisibilityOfShapes());
    // feature types only for single samples - otherwise too much performance impact
    var featureList = getFeatureList();
    if (featureList == null) {
      return;
    }
    var raws = featureList.getRawDataFiles();
    int samples = raws.size();
    long imagingFiles = raws.stream().filter(raw -> raw instanceof ImagingRawDataFile).count();
    boolean imsVisible = getDefaultVisibilityOfImsFeature() && samples == 1;
    boolean imagesVisible = getDefaultVisibilityOfImages() && imagingFiles == 1;
    setVisible(ColumnType.FEATURE_TYPE, FeatureShapeIonMobilityRetentionTimeHeatMapType.class, null,
        imsVisible);
    setVisible(ColumnType.FEATURE_TYPE, FeatureShapeMobilogramType.class, null, imagesVisible);
    applyVisibilityParametersToAllColumns();
  }

  private void showCompactChromatographyColumns() {
    var flist = getFeatureList();
    if (flist == null) {
      return;
    }

    // disable all feature types but the default abundance measure type
    featureTypesParameter.setAll(false);
    setVisible(ColumnType.FEATURE_TYPE, getDefaultAbundanceMeasureType(), null, true);

    // keep states of all row types but check graphical columns
    boolean smallDataset = flist.getNumberOfRawDataFiles() <= getMaximumSamplesForVisibleShapes();
    setVisible(ColumnType.ROW_TYPE, FeatureShapeType.class, null, smallDataset);
    setVisible(ColumnType.ROW_TYPE, FeatureShapeMobilogramType.class, null, smallDataset);
//    setVisible(ColumnType.ROW_TYPE, FeaturesType.class, null, true);

    applyVisibilityParametersToAllColumns();
  }

  private void setVisible(ColumnType columnType, @NotNull Class<? extends DataType<?>> parentType,
      @Nullable Class<? extends DataType<?>> subtype, boolean visible) {
    setVisible(columnType, DataTypes.get(parentType),
        subtype != null ? DataTypes.get(subtype) : null, visible);
  }

  private void setVisible(ColumnType columnType, @NotNull DataType<?> parentType,
      @Nullable DataType<?> subtype, boolean visible) {
    String key = ColumnID.buildUniqueIdString(columnType, parentType.getUniqueID(),
        subtype != null ? subtype.getUniqueID() : null);
    if (columnType == ColumnType.ROW_TYPE) {
      rowTypesParameter.setDataTypeVisible(key, visible);
    } else {
      featureTypesParameter.setDataTypeVisible(key, visible);
    }
  }

  public void closeTable() {
    final ModularFeatureList flist = featureListProperty.get();
    if (flist == null) {
      return;
    }
    flist.getRows().removeListener(rowsChangedListener);
    if (listenedCompoundList != null) {
      listenedCompoundList.getRows().removeListener(rowsChangedListener);
    }
    flist.onFeatureTableFxClosed();
  }

  public DataTypeCheckListParameter getRowTypesParameter() {
    return rowTypesParameter;
  }

  public DataTypeCheckListParameter getFeatureTypesParameter() {
    return featureTypesParameter;
  }

  public Map<TreeTableColumn<ModularFeatureListRow, ?>, ColumnID> getNewColumnMap() {
    return newColumnMap;
  }

  /**
   * https://stackoverflow.com/a/48126059
   */
  @SuppressWarnings("rawtypes")
  public void copySelectionToClipboard(final TreeTableView<?> table) {
    final Set<Integer> rows = new TreeSet<>();

    Set<TreeTableColumn> columns = new HashSet<>();
    for (final TreeTablePosition tablePosition : table.getSelectionModel().getSelectedCells()) {
      rows.add(tablePosition.getRow());
      final TreeTableColumn column = tablePosition.getTableColumn();
      if (column.getUserData() instanceof DataType data) {
        columns.add(column);
      }
    }

    final StringBuilder strb = new StringBuilder();
    boolean firstRow = true;
    // use columns from table to maintain the visible order
    final List<TreeTableColumn<?, ?>> tableColumns = getVisibleColumsRecursive(table.getColumns());

    for (TreeTableColumn<?, ?> tableColumn : tableColumns) {
      if (columns.contains(tableColumn)) {
        if (newColumnMap.get(tableColumn).getRaw() != null) {
          strb.append(newColumnMap.get(tableColumn).getRaw().getName()).append(":");
        }
        strb.append(((DataType) tableColumn.getUserData()).getHeaderString()).append('\t');
      }
    }

    strb.append('\n');

    for (final Integer row : rows) {
      if (!firstRow) {
        strb.append('\n');
      }
      firstRow = false;
      boolean firstCol = true;
      // use columns from table to maintain the visible order
      for (final TreeTableColumn<?, ?> column : tableColumns) {
        if (!columns.contains(column)) {
          continue;
        }
        if (!firstCol) {
          strb.append('\t');
        }
        firstCol = false;
        final Object cellData = column.getCellData(row);
        strb.append(
            cellData == null ? "" : ((DataType) column.getUserData()).getFormattedString(cellData));
      }
    }
    final ClipboardContent clipboardContent = new ClipboardContent();
    clipboardContent.putString(strb.toString());
    Clipboard.getSystemClipboard().setContent(clipboardContent);
    logger.info(() -> "Copied selection to clipboard.");
  }

  public List<TreeTableColumn<?, ?>> getVisibleColumsRecursive(
      ObservableList<? extends TreeTableColumn<?, ?>> cols) {
    List<TreeTableColumn<?, ?>> columns = new ArrayList<>();

    for (TreeTableColumn<?, ?> col : cols) {
      if (col.getUserData() != null) {
        columns.add(col);
      }
      if (!col.getColumns().isEmpty()) {
        columns.addAll(getVisibleColumsRecursive(col.getColumns()));
      }
    }
    return columns;
  }

  public void refresh() {
    table.refresh();
  }

  public TreeTableViewSelectionModel<ModularFeatureListRow> getSelectionModel() {
    return table.getSelectionModel();
  }

  /**
   * Root should be private. The children are bound to {@link #filteredRowItems} those should be
   * used instead
   */
  private TreeItem<ModularFeatureListRow> getRoot() {
    return table.getRoot();
  }

  public int getRow(@Nullable TreeItem<ModularFeatureListRow> rowItem) {
    return table.getRow(rowItem);
  }

  public void scrollTo(int i) {
    table.scrollTo(i);
  }

  public TreeTableView<ModularFeatureListRow> getTable() {
    return table;
  }

  public ParameterSet getParameters() {
    return parameters;
  }

  public FeatureTableOwner getTableOwner() {
    return tableOwner.get();
  }

  public ObjectProperty<FeatureTableOwner> tableOwnerProperty() {
    return tableOwner;
  }

  public void setTableOwner(FeatureTableOwner tableOwner) {
    this.tableOwner.set(tableOwner);
  }
}
