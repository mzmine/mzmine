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

package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import io.github.mzmine.javafx.components.factories.FxButtons;
import io.github.mzmine.javafx.components.factories.FxLabels;
import io.github.mzmine.javafx.components.factories.FxPopOvers;
import io.github.mzmine.javafx.components.util.FxLayout;
import io.github.mzmine.javafx.concurrent.threading.FxThread;
import io.github.mzmine.javafx.util.FxIcons;
import io.github.mzmine.modules.tools.mzatlas_databases.MzatlasDatabaseInfo;
import io.github.mzmine.modules.tools.mzatlas_databases.MzatlasDatabasesHooks;
import io.github.mzmine.parameters.ParameterComponent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.controlsfx.control.PopOver;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Button that shows the selected mzatlas databases and opens a popover with check boxes for
 * {@code ALL}, the group names and the installed databases. The selection is a list of entries,
 * each a database id, a group name (e.g. {@code ALL_MS2}, {@code ALL_GC_EI}) or {@code ALL}. The
 * databases are loaded in the background each time the popover opens, see
 * {@link MzatlasDatabasesHooks#listDatabases()}.
 */
public class MzatlasDatabaseSelectionComponent extends BorderPane implements
    ParameterComponent<List<String>> {

  private final ObjectProperty<List<String>> value = new SimpleObjectProperty<>(
      List.of(MzatlasDatabaseSelectionParameter.ALL));
  private final VBox content = FxLayout.newVBox(FxLayout.DEFAULT_PADDING_INSETS);
  private final PopOver popOver = FxPopOvers.newPopOver(content);
  /** Installed databases of the last load, or {@code null} while loading or on failure. */
  private @Nullable List<MzatlasDatabaseInfo> cards;
  private @Nullable String loadProblem;
  /** True if mzatlas is not available, e.g., in mzmine community. Hides manage and reload. */
  private boolean noEngine;
  /** Counts loads, so only the latest load updates the popover. */
  private int loadGeneration;
  /** Text above the check boxes that explains how the selection is used. */
  private final String hintText;
  /** Shows the low-resolution MS2 and non-commercial filters, used by the spectral search. */
  private final boolean shardFilters;
  /** Also search the low-resolution MS2 spectra of the selected databases. */
  private final BooleanProperty includeLowResolutionMs2 = new SimpleBooleanProperty(false);
  /** Also return library spectra with a non-commercial license. */
  private final BooleanProperty includeNonCommercial = new SimpleBooleanProperty(false);

  private static final String SEARCH_HINT = """
      Each query only searches the selected databases that are unlocked and hold its spectrum \
      type and polarity.""";

  public MzatlasDatabaseSelectionComponent(@Nullable List<String> tokens) {
    this(tokens, SEARCH_HINT, false);
  }

  /**
   * Creates the component of the spectral search, with the low-resolution MS2 and non-commercial
   * filters.
   *
   * @param tokens the selected entries
   * @return the component
   */
  static @NotNull MzatlasDatabaseSelectionComponent withShardFilters(
      @Nullable List<String> tokens) {
    return new MzatlasDatabaseSelectionComponent(tokens, SEARCH_HINT, true);
  }

  /**
   * @param tokens   the selected entries
   * @param hintText how the caller uses the selection, shown above the check boxes
   */
  public MzatlasDatabaseSelectionComponent(@Nullable List<String> tokens,
      @NotNull String hintText) {
    this(tokens, hintText, false);
  }

  private MzatlasDatabaseSelectionComponent(@Nullable List<String> tokens,
      @NotNull String hintText, boolean shardFilters) {
    this.hintText = hintText;
    this.shardFilters = shardFilters;
    setValue(tokens);
    final Button button = FxButtons.createLabelButton(
        Bindings.createStringBinding(
            () -> summary(value.get(), includeLowResolutionMs2.get(), includeNonCommercial.get()),
            value, includeLowResolutionMs2, includeNonCommercial),
        FxIcons.LIST, "Select the mzatlas databases to search", () -> {
        });
    FxPopOvers.install(button, popOver);
    popOver.setOnShowing(_ -> load());
    setLeft(button);
  }

  /**
   * Returns the button text: "All databases" or the selected entries.
   *
   * @param tokens the selected entries
   * @return the button text
   */
  static @NotNull String summary(@Nullable List<String> tokens) {
    final List<String> selected = MzatlasDatabaseSelectionParameter.orAll(tokens);
    return selected.equals(List.of(MzatlasDatabaseSelectionParameter.ALL)) ? "All databases"
        : String.join(", ", selected);
  }

  /**
   * Returns the button text with the active filters.
   *
   * @param tokens                  the selected entries
   * @param includeLowResolutionMs2 whether low-resolution MS2 spectra are included
   * @param includeNonCommercial    whether non-commercial spectra are included
   * @return the button text
   */
  static @NotNull String summary(@Nullable List<String> tokens, boolean includeLowResolutionMs2,
      boolean includeNonCommercial) {
    return summary(tokens) + (includeLowResolutionMs2 ? " + low resolution MS2" : "")
        + (includeNonCommercial ? " + NC" : "");
  }

  private void load() {
    final int generation = ++loadGeneration;
    cards = null;
    loadProblem = null;
    rebuild();
    Thread.ofVirtual().name("mzatlas-database-list").start(() -> {
      List<MzatlasDatabaseInfo> loaded = null;
      String problem = null;
      boolean unsupported = false;
      try {
        loaded = MzatlasDatabasesHooks.HOOKS.get().listDatabases();
      } catch (UnsupportedOperationException e) {
        problem = e.getMessage();
        unsupported = true;
      } catch (RuntimeException e) {
        problem = "The mzatlas engine is not available: " + e.getMessage();
      }
      final List<MzatlasDatabaseInfo> result = loaded;
      final String failure = problem;
      final boolean withoutEngine = unsupported;
      FxThread.runLater(() -> {
        if (generation != loadGeneration) {
          return; // a newer load replaced this one
        }
        cards = result;
        loadProblem = failure;
        noEngine = withoutEngine;
        rebuild();
      });
    });
  }

  /** Recreates the popover content for the loaded databases and the selection. */
  private void rebuild() {
    final List<String> selected = MzatlasDatabaseSelectionParameter.orAll(value.get());
    final boolean all = selected.contains(MzatlasDatabaseSelectionParameter.ALL);
    final Map<String, CheckBox> boxes = new LinkedHashMap<>();

    final CheckBox allBox = new CheckBox("ALL: every installed database (default)");
    allBox.setSelected(all);

    final Label hint = FxLabels.newLabel(hintText);
    hint.setWrapText(true);
    hint.setMaxWidth(460);
    content.getChildren().setAll(hint);
    if (shardFilters) {
      content.getChildren().add(filterRow());
    }
    content.getChildren().add(allBox);

    if (cards == null) {
      content.getChildren().add(FxLabels.newLabel(
          loadProblem != null ? loadProblem : "Reading the installed databases..."));
    } else {
      final Set<String> groups = new TreeSet<>();
      cards.forEach(card -> groups.addAll(card.groups()));
      groups.remove(MzatlasDatabaseSelectionParameter.ALL);
      groups.removeIf(group -> cards.stream().anyMatch(c -> c.databaseId().equals(group)));
      if (!groups.isEmpty()) {
        final FlowPane groupPane = FxLayout.newFlowPane();
        for (final String group : groups) {
          final CheckBox box = new CheckBox(group);
          box.setTooltip(new Tooltip(groupMembers(group)));
          boxes.put(group, box);
          groupPane.getChildren().add(box);
        }
        content.getChildren().addAll(FxLabels.newBoldLabel("Groups"), groupPane);
      }
      final VBox databasePane = FxLayout.newVBox(Insets.EMPTY);
      for (final MzatlasDatabaseInfo card : cards) {
        final CheckBox box = new CheckBox(card.label());
        boxes.put(card.databaseId(), box);
        databasePane.getChildren().add(box);
      }
      if (cards.isEmpty()) {
        databasePane.getChildren().add(FxLabels.newLabel("No databases installed."));
      }
      content.getChildren().addAll(FxLabels.newBoldLabel("Databases"), databasePane);
    }
    // keep unknown entries (e.g. from a batch file) visible, so they can be removed
    for (final String token : selected) {
      if (!token.equals(MzatlasDatabaseSelectionParameter.ALL) && !boxes.containsKey(token)) {
        final CheckBox box = new CheckBox(token + (cards == null ? "" : " (not installed)"));
        boxes.put(token, box);
        content.getChildren().add(box);
      }
    }
    boxes.forEach((token, box) -> {
      box.setSelected(selected.contains(token));
      box.disableProperty().bind(allBox.selectedProperty());
      box.selectedProperty().subscribe(() -> commit(allBox, boxes));
    });
    allBox.selectedProperty().subscribe(() -> commit(allBox, boxes));

    if (noEngine) {
      return;
    }
    final Button manage = FxButtons.createButton("Manage databases", FxIcons.GEAR_PREFERENCES,
        "Open the mzatlas database manager in the main window", () -> {
          popOver.hide();
          MzatlasDatabasesHooks.HOOKS.get().showDatabaseManager();
        });
    final Button reload = FxButtons.createButton("Reload", FxIcons.RELOAD, null, this::load);
    content.getChildren().add(FxLayout.newHBox(Pos.CENTER_LEFT, Insets.EMPTY, manage, reload));
  }

  /**
   * Creates the row with the low-resolution MS2 and non-commercial check boxes.
   *
   * @return the filter row
   */
  private @NotNull HBox filterRow() {
    final CheckBox lowResolution = new CheckBox("Low resolution MS2");
    lowResolution.setSelected(includeLowResolutionMs2.get());
    lowResolution.setTooltip(new Tooltip("""
        Also search the low-resolution MS2 libraries of the selected databases (ion trap, triple \
        quadrupole, such as NIST's lr_msms), matched after summing both spectra to integer m/z. \
        Their cosines run higher and are less specific than accurate-mass ones; a compound found \
        in an accurate-mass library keeps that hit. On by default: many compounds have only such \
        spectra."""));
    lowResolution.selectedProperty().subscribe(includeLowResolutionMs2::set);
    final CheckBox nonCommercial = new CheckBox("Non-commercial");
    nonCommercial.setSelected(includeNonCommercial.get());
    nonCommercial.setTooltip(new Tooltip("""
        Also return open-library spectra whose license forbids commercial use (CC BY-NC, \
        CC BY-NC-SA, CC BY-NC-ND), such as parts of MassBank. Off by default: these spectra are \
        left out before ranking. Each hit names its license and contributor in the comment. \
        Licensed databases such as NIST gate their content with their key and are not affected."""));
    nonCommercial.selectedProperty().subscribe(includeNonCommercial::set);
    return FxLayout.newHBox(Pos.CENTER_LEFT, Insets.EMPTY, FxLabels.newBoldLabel("Include:"),
        lowResolution, nonCommercial);
  }

  private void commit(@NotNull CheckBox allBox, @NotNull Map<String, CheckBox> boxes) {
    if (allBox.isSelected()) {
      value.set(List.of(MzatlasDatabaseSelectionParameter.ALL));
      return;
    }
    final List<String> tokens = new ArrayList<>();
    boxes.forEach((token, box) -> {
      if (box.isSelected()) {
        tokens.add(token);
      }
    });
    // an empty selection means the default
    value.set(tokens.isEmpty() ? List.of(MzatlasDatabaseSelectionParameter.ALL)
        : List.copyOf(tokens));
  }

  private @NotNull String groupMembers(@NotNull String group) {
    final List<String> members = cards == null ? List.of()
        : cards.stream().filter(card -> card.groups().contains(group))
            .map(MzatlasDatabaseInfo::databaseId).toList();
    return "Databases tagged " + group + ": " + String.join(", ", members);
  }

  @Override
  public List<String> getValue() {
    return value.get();
  }

  /**
   * Returns the selected entries, e.g., for views outside a parameter dialog.
   *
   * @return the selected entries
   */
  public @NotNull ReadOnlyObjectProperty<List<String>> valueProperty() {
    return value;
  }

  @Override
  public void setValue(@Nullable List<String> tokens) {
    value.set(
        MzatlasDatabaseSelectionParameter.clean(MzatlasDatabaseSelectionParameter.orAll(tokens)));
  }

  /** Whether the low-resolution MS2 spectra are searched as well. */
  public boolean isIncludeLowResolutionMs2() {
    return includeLowResolutionMs2.get();
  }

  public void setIncludeLowResolutionMs2(boolean include) {
    includeLowResolutionMs2.set(include);
  }

  /** Whether library spectra with a non-commercial license are returned as well. */
  public boolean isIncludeNonCommercial() {
    return includeNonCommercial.get();
  }

  public void setIncludeNonCommercial(boolean include) {
    includeNonCommercial.set(include);
  }
}
