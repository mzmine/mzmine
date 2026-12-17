/*
 * Copyright (c) 2004-2025 The mzmine Development Team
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

package io.github.mzmine.javafx.components.factories;

import com.google.common.collect.Range;
import io.github.mzmine.javafx.components.formatters.FormatDoubleStringConverter;
import java.text.NumberFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.logging.Logger;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.scene.control.ConstrainedColumnResizeBase;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.util.Callback;
import org.controlsfx.control.tableview2.cell.TextField2TableCell;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Options to manipulate table views and maybe treetableviews
 *
 * @author Robin Schmid (https://github.com/robinschmid)
 */
public class TableColumns {

  /**
   * Javafx default TableColumnHeader width is 80.0 by setting a different prefered width on the
   * column the calculation of auto size is turned off. See TableColumnHeader#doColumnAutoSize
   */
  public static final double DEFAULT_COLUMN_WIDTH = 79.0;
  /**
   * margin added to the total width of a cell to keep space to other cells. This is during auto
   * width.
   */
  public static final double EXTRA_WIDTH_MARGIN = 12;

  private static final Logger logger = Logger.getLogger(TableColumns.class.getName());

  public static void autoFitLastColumn(TableView<?> table) {
    table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
  }

  /**
   * Sets a resize policy that gives the remaining table width to one column, like
   * {@link #autoFitLastColumn} does for the last column. The other columns keep their preferred
   * width and only shrink if the table is too narrow. Hides the horizontal scroll bar.
   *
   * @param table      the table
   * @param growColumn a visible leaf column of the table that takes the remaining width
   */
  public static <T> void setGrowColumn(@NotNull TableView<T> table,
      @NotNull TableColumn<T, ?> growColumn) {
    table.setColumnResizePolicy(new GrowColumnResizePolicy(growColumn));
  }

  /**
   * Use a numberformat to format the content of cells. Also, map the row value to the column cell
   * value by setting a value factory. It is preferred to bind actual model.properties to the table
   * columns but this mapping function is a solution when there is no model with javafx properties.
   *
   * @param col    the formatted column
   * @param format the number format
   * @param mapper the mapper that maps the row data type to the column cell value
   * @param <T>    type of the table data
   * @param <S>    type of the column data (numbers)
   */
  public static <T, S extends Number> void setMappedFormattedFactories(
      @NotNull TableColumn<T, S> col, @NotNull NumberFormat format,
      @NotNull Function<@Nullable T, S> mapper) {
    setFormattedCellFactory(col, format);
    col.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(mapper.apply(cell.getValue())));
  }

  /**
   * Map the row value to the column cell value by setting a value factory. It is preferred to bind
   * actual model.properties to the table columns but this mapping function is a solution when there
   * is no model with javafx properties.
   *
   * @param col    the formatted column
   * @param mapper the mapper that maps the row data type to the column cell value
   * @param <T>    type of the table data
   * @param <S>    type of the column data (numbers)
   */
  public static <T, S> void setMappedValueFactory(@NotNull TableColumn<T, S> col,
      @NotNull Function<@Nullable T, S> mapper) {
    col.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(mapper.apply(cell.getValue())));
  }

  /**
   * Use a numberformat to format the content of cells
   *
   * @param col    the formatted column
   * @param format the number format
   * @param <T>    type of the table data
   * @param <S>    type of the column data (numbers)
   */
  public static <T, S extends Number> void setFormattedCellFactory(@NotNull TableColumn<T, S> col,
      @NotNull NumberFormat format) {
    col.setCellFactory(__ -> new TableCell<>() {

      @Override
      public void updateItem(S value, boolean empty) {
        super.updateItem(value, empty);
        if (empty || value == null) {
          setText(null);
          return;
        }
        try {
          setText(format.format(value));
        } catch (Exception ex) {
          logger.warning("Cannot format number " + value);
        }
      }
    });
  }

  public static <T> void setFormattedEditableCellFactory(TableColumn<T, Double> col,
      NumberFormat format) {
    col.setCellFactory(__ -> new TextField2TableCell<>(new FormatDoubleStringConverter(format)) {

      @Override
      public void updateItem(Double value, boolean empty) {
        super.updateItem(value, empty);
        if (empty || value == null) {
          setText(null);
          return;
        }
        try {
          setText(format.format(value));
        } catch (Exception ex) {
          logger.warning("Cannot format number " + value);
        }
      }
    });
  }

  /**
   * Use a numberformat to format the content of cells
   *
   * @param col    the formatted column
   * @param format the number format
   * @param <T>    type of the table data
   * @param <S>    type of the column data (numbers)
   */
  public static <T, S extends Number & Comparable<?>> void setFormattedRangeCellFactory(
      TableColumn<T, Range<S>> col, NumberFormat format) {
    col.setCellFactory(_ -> new TableCell<>() {

      @Override
      public void updateItem(Range<S> value, boolean empty) {
        super.updateItem(value, empty);
        if (empty || value == null) {
          setText(null);
          return;
        }
        try {
          setText(
              format.format(value.lowerEndpoint()) + "-" + format.format(value.upperEndpoint()));
        } catch (Exception ex) {
          logger.warning("Cannot format number " + value);
        }
      }
    });
  }


  /**
   * @param name         column name
   * @param valueFactory defines the value of the cell
   * @param <MODEL>      the table row data model
   * @param <V>          the value type of the property
   * @return a new TableColumn
   */
  @NotNull
  public static <MODEL, V> TableColumn<MODEL, V> createColumn(@NotNull String name,
      @NotNull Function<MODEL, ObservableValue<V>> valueFactory) {
    return createColumn(name, 0, valueFactory);
  }

  /**
   * @param name         column name
   * @param valueFactory defines the value of the cell
   * @param <MODEL>      the table row data model
   * @param <V>          the value type of the property
   * @return a new TableColumn
   */
  @NotNull
  public static <MODEL, V> TableColumn<MODEL, V> createColumn(@NotNull String name, double minWidth,
      @NotNull Function<MODEL, ObservableValue<V>> valueFactory) {
    return createColumn(name, minWidth, 0, valueFactory);
  }

  /**
   * @param name         column name
   * @param valueFactory defines the value of the cell
   * @param <MODEL>      the table row data model
   * @param <V>          the value type of the property
   * @return a new TableColumn
   */
  @NotNull
  public static <MODEL, V> TableColumn<MODEL, V> createColumn(@NotNull String name, double minWidth,
      double maxWidth, @NotNull Function<MODEL, ObservableValue<V>> valueFactory) {
    return createColumn(name, minWidth, maxWidth, null, null, valueFactory);
  }

  /**
   * @param name         column name
   * @param valueFactory defines the value of the cell
   * @param sorter       comparator for value class or null for default
   * @param alignment    alignment of content or null for default
   * @param <MODEL>      the table row data model
   * @param <V>          the value type of the property
   * @return a new TableColumn
   */
  @NotNull
  public static <MODEL, V> TableColumn<MODEL, V> createColumn(@NotNull String name, double minWidth,
      double maxWidth, @Nullable ColumnAlignment alignment, final Comparator<V> sorter,
      @NotNull Function<MODEL, ObservableValue<V>> valueFactory) {
    TableColumn<MODEL, V> column = new TableColumn<>(name);
    column.setCellValueFactory(row -> valueFactory.apply(row.getValue()));
    if (minWidth > 0) {
      column.setMinWidth(minWidth);
    }
    if (maxWidth > 0) {
      column.setMaxWidth(maxWidth);
    }
    if (alignment != null) {
      setAlignment(alignment, column);
    }
    if (sorter != null) {
      column.setComparator(sorter);
    }
    return column;
  }

  // #################################################
  // Number columns
  // #################################################

  /**
   * @param name         column name
   * @param valueFactory defines the value of the cell
   * @param alignment    the column alignment. uses the default if null.
   * @param <MODEL>      the table row data model
   * @param <V>          the value type of the property
   * @return a new TableColumn
   */
  @NotNull
  public static <MODEL, V extends Number> TableColumn<MODEL, V> createColumn(@NotNull String name,
      double minWidth, NumberFormat format, @Nullable ColumnAlignment alignment,
      @NotNull Function<MODEL, ObservableValue<V>> valueFactory) {
    return createColumn(name, minWidth, 0, format, alignment, valueFactory);
  }

  /**
   * @param name         column name
   * @param valueFactory defines the value of the cell
   * @param alignment    the column alignment. uses the default if null.
   * @param <MODEL>      the table row data model
   * @param <V>          the value type of the property
   * @return a new TableColumn
   */
  @NotNull
  public static <MODEL, V extends Number> TableColumn<MODEL, V> createColumn(@NotNull String name,
      double minWidth, double maxWidth, NumberFormat format, @Nullable ColumnAlignment alignment,
      @NotNull Function<MODEL, ObservableValue<V>> valueFactory) {
    return createColumn(name, minWidth, maxWidth, format, alignment, null, valueFactory);
  }

  /**
   * @param name         column name
   * @param valueFactory defines the value of the cell
   * @param alignment    the column alignment. uses the default if null.
   * @param sorter       comparator to sort elements
   * @param <MODEL>      the table row data model
   * @param <V>          the value type of the property
   * @return a new TableColumn
   */
  @NotNull
  public static <MODEL, V extends Number> TableColumn<MODEL, V> createColumn(@NotNull String name,
      double minWidth, NumberFormat format, @Nullable ColumnAlignment alignment,
      final Comparator<V> sorter, @NotNull Function<MODEL, ObservableValue<V>> valueFactory) {
    return createColumn(name, minWidth, 0, format, alignment, sorter, valueFactory);
  }

  /**
   * @param name         column name
   * @param valueFactory defines the value of the cell
   * @param alignment    the column alignment. uses the default if null.
   * @param sorter       comparator to sort elements
   * @param <MODEL>      the table row data model
   * @param <V>          the value type of the property
   * @return a new TableColumn
   */
  @NotNull
  public static <MODEL, V extends Number> TableColumn<MODEL, V> createColumn(@NotNull String name,
      double minWidth, double maxWidth, NumberFormat format, @Nullable ColumnAlignment alignment,
      final Comparator<V> sorter, @NotNull Function<MODEL, ObservableValue<V>> valueFactory) {
    var column = createColumn(name, minWidth, maxWidth, alignment, sorter, valueFactory);
    setFormattedCellFactory(column, format);
    return column;
  }

  public static <MODEL, V> TableColumn<MODEL, V> setAlignment(ColumnAlignment alignment,
      TableColumn<MODEL, V> column) {
    alignment.setToColumn(column);
    return column;
  }

  /**
   * Resize policy of {@link #setGrowColumn}. JavaFX calls it when the available width changes and
   * when a column border is dragged.
   */
  private static final class GrowColumnResizePolicy extends ConstrainedColumnResizeBase implements
      Callback<TableView.ResizeFeatures, Boolean> {

    private final @NotNull TableColumn<?, ?> growColumn;

    private GrowColumnResizePolicy(@NotNull TableColumn<?, ?> growColumn) {
      this.growColumn = growColumn;
    }

    @Override
    public Boolean call(TableView.ResizeFeatures features) {
      final TableView<?> table = features.getTable();
      final double contentWidth = features.getContentWidth();
      final List<? extends TableColumn<?, ?>> columns = table.getVisibleLeafColumns();
      if (contentWidth <= 0 || !columns.contains(growColumn)) {
        return false;
      }

      boolean resized = false;
      final TableColumn<?, ?> dragged = features.getColumn();
      final Double delta = features.getDelta();
      if (dragged != null && delta != null && delta != 0) {
        final int index = columns.indexOf(dragged);
        // dragging the grow column's border resizes its right neighbor instead
        final TableColumn<?, ?> target = dragged != growColumn ? dragged
            : index + 1 < columns.size() ? columns.get(index + 1) : null;
        final double targetDelta = dragged != growColumn ? delta : -delta;
        if (target != null && target.isResizable()) {
          double othersWidth = 0;
          for (final TableColumn<?, ?> column : columns) {
            if (column != growColumn && column != target) {
              othersWidth += desiredWidth(column);
            }
          }
          // only grow while the grow column keeps its minimum width
          final double room = contentWidth - othersWidth - growColumn.getMinWidth();
          final double before = target.getWidth();
          final double wanted = Math.min(before + targetDelta, Math.max(room, before));
          target.setPrefWidth(clamp(wanted, target.getMinWidth(), target.getMaxWidth()));
          resized = target.getWidth() != before;
        }
      }

      fit(features, columns, contentWidth);
      return resized;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void fit(@NotNull TableView.ResizeFeatures features,
        @NotNull List<? extends TableColumn<?, ?>> columns, double contentWidth) {
      double desired = 0;
      double shrinkable = 0;
      for (final TableColumn<?, ?> column : columns) {
        if (column != growColumn) {
          desired += desiredWidth(column);
          shrinkable += column.isResizable() ? desiredWidth(column) - column.getMinWidth() : 0;
        }
      }
      // if the table is too narrow, shrink the other columns toward their minimum width
      final double excess = desired + growColumn.getMinWidth() - contentWidth;
      final double shrink = excess <= 0 || shrinkable <= 0 ? 0 : Math.min(1, excess / shrinkable);

      double used = 0;
      for (final TableColumn column : columns) {
        if (column != growColumn) {
          final double width = desiredWidth(column);
          final double shrunk = column.isResizable() ? width - shrink * (width
              - column.getMinWidth()) : width;
          features.setColumnWidth(column, shrunk);
          used += column.getWidth();
        }
      }
      features.setColumnWidth((TableColumn) growColumn, contentWidth - used);

      // like the built-in constrained policies: the pseudo class tells the theme whether the
      // columns fill the table, so it draws the rightmost column border only when they do not
      used += growColumn.getWidth();
      features.getTable().pseudoClassStateChanged(PseudoClass.getPseudoClass(toString()),
          used >= contentWidth - 1);
    }

    private static double desiredWidth(@NotNull TableColumn<?, ?> column) {
      return clamp(column.getPrefWidth(), column.getMinWidth(), column.getMaxWidth());
    }

    private static double clamp(double value, double min, double max) {
      return Math.max(min, Math.min(max, value));
    }
  }

  public enum ColumnAlignment {
    LEFT, CENTER, RIGHT;

    public void setToColumn(TableColumn<?, ?> column) {
      column.getStyleClass().removeIf(styleClass -> Arrays.stream(ColumnAlignment.values())
          .anyMatch(align -> align.getStyleClass().equals(styleClass)));
      column.getStyleClass().add(getStyleClass());
    }

    String getStyleClass() {
      return switch (this) {
        case RIGHT -> "align-right-column";
        case LEFT -> "align-left-column";
        case CENTER -> "align-center-column";
      };
    }
  }
}
