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

package io.github.mzmine.parameters.parametertypes.selectors;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.features.Feature;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.parameters.UserParameter;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.util.XMLUtils;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Element;

/** Selects feature overlays for the TIC/XIC visualizer. */
public class FeaturesParameter implements UserParameter<List<Feature>, FeaturesComponent> {

  private static final String FEATURE = "feature";
  private static final String TABLE_NAME = "peaklist_name";
  private static final String ROW_ID = "peaklist_row_id";
  private static final String FILE_NAME = "rawdatafile_name";
  private static final String INVALID_REFERENCE =
      "A selected feature no longer identifies a unique feature in the current project. Reselect the feature.";

  // Null records malformed XML even when its caller handles the parse exception.
  private @Nullable List<FeatureReference> references = List.of();
  private @Nullable WeakReference<MZmineProject> selectionProject;

  @Override
  public String getName() {
    return "Features";
  }

  /** @return the selected features that still resolve in the current project */
  @Override
  public @NotNull List<Feature> getValue() {
    final var project = ProjectService.getProject();
    if (references == null || references.isEmpty() || !matchesProject(project)) {
      return List.of();
    }
    final var tables = project.getCurrentFeatureLists();
    final var resolved = references.stream().map(reference -> resolve(tables, reference))
        .filter(Objects::nonNull).toList();
    // XML may be read before the project's tables. Bind only once a selection resolves.
    if (selectionProject == null && !resolved.isEmpty()) {
      selectionProject = new WeakReference<>(project);
    }
    return resolved;
  }

  /** @param newValue explicitly selected features, or null to clear the selection */
  @Override
  public void setValue(final @Nullable List<Feature> newValue) {
    if (newValue == null || newValue.isEmpty()) {
      references = List.of();
      selectionProject = null;
      return;
    }
    selectionProject = new WeakReference<>(ProjectService.getProject());
    references = null;
    final var selected = new ArrayList<FeatureReference>(newValue.size());
    for (final Feature feature : newValue) {
      final var table = feature.getFeatureList();
      final var row = feature.getRow();
      final var file = feature.getRawDataFile();
      if (row == null || file == null || row.getFeatureList() != table || row.getFeature(file) != feature) {
        return;
      }
      selected.add(new FeatureReference(table.getName(), row.getID(), file.getName(),
          new WeakReference<>(table)));
    }
    references = List.copyOf(selected);
  }

  /**
   * @param errorMessages receives an actionable error if a selection no longer resolves
   * @return whether every selected feature resolves in the current project
   */
  @Override
  public boolean checkValue(final @NotNull MZmineProject project, final @NotNull Collection<String> errorMessages) {
    if (references == null || getValue().size() != references.size()) {
      errorMessages.add(INVALID_REFERENCE);
      return false;
    }
    return true;
  }

  /**
   * @param project the current project
   * @return whether these references can be used in that project
   */
  private boolean matchesProject(final @NotNull MZmineProject project) {
    return selectionProject == null || selectionProject.get() == project;
  }

  /** @param xmlElement saved feature references, which may be loaded before their tables */
  @Override
  public void loadValueFromXML(final @NotNull MZmineProject project, final @NotNull Element xmlElement) {
    references = null;
    selectionProject = null;
    final var loaded = new ArrayList<FeatureReference>();
    for (final var element : XMLUtils.streamChildElementsByTagName(xmlElement, FEATURE).toList()) {
      final boolean usesAttributes = element.hasAttribute(TABLE_NAME) || element.hasAttribute(ROW_ID)
          || element.hasAttribute(FILE_NAME);
      final String table = referenceText(element, TABLE_NAME, usesAttributes);
      final String row = referenceText(element, ROW_ID, usesAttributes);
      final String file = referenceText(element, FILE_NAME, usesAttributes);
      // Older versions used setNodeValue on elements, producing empty placeholders.
      if (!usesAttributes && table.isBlank() && row.isBlank() && file.isBlank()) {
        continue;
      }
      if (table.isBlank() || row.isBlank() || file.isBlank()) {
        throw new IllegalArgumentException(INVALID_REFERENCE);
      }
      try {
        loaded.add(new FeatureReference(table, Integer.parseInt(row.strip()), file, null));
      } catch (NumberFormatException ex) {
        throw new IllegalArgumentException(INVALID_REFERENCE, ex);
      }
    }
    references = List.copyOf(loaded);
  }

  /**
   * @param reference enclosing feature element
   * @param tag attribute or legacy child name
   * @param usesAttributes whether this entry uses attributes
   * @return saved identifier, or an empty string when absent
   */
  private static @NotNull String referenceText(final @NotNull Element reference,
      final @NotNull String tag, final boolean usesAttributes) {
    final var children = XMLUtils.streamChildElementsByTagName(reference, tag).limit(2).toList();
    if (children.size() > 1 || (usesAttributes && !children.isEmpty())) {
      throw new IllegalArgumentException(INVALID_REFERENCE);
    }
    return usesAttributes ? reference.getAttribute(tag)
        : children.isEmpty() ? "" : children.getFirst().getTextContent();
  }

  /**
   * @param tables current project tables
   * @param reference stable identifiers for a saved or manually selected feature
   * @return the unique matching feature, or null if an identifier is missing or ambiguous
   */
  private static @Nullable Feature resolve(final @NotNull List<FeatureList> tables,
      final @NotNull FeatureReference reference) {
    final var table = uniqueMatch(tables, list -> reference.manualTable == null
        ? list.getName().equals(reference.table) : reference.manualTable.refersTo(list));
    if (table == null) return null;
    final var row = uniqueMatch(table.getRows(), item -> item.getID() == reference.rowId);
    final var file = uniqueMatch(table.getRawDataFiles(),
        item -> item.getName().equals(reference.file));
    return row == null || file == null ? null : row.getFeature(file);
  }

  /**
   * @param values possible matches
   * @param match exact native identity match
   * @param <T> referenced project object type
   * @return the sole matching object, or null
   */
  private static <T> @Nullable T uniqueMatch(final @NotNull List<T> values,
      final @NotNull Predicate<T> match) {
    final var found = values.stream().filter(match).limit(2).toList();
    return found.size() == 1 ? found.getFirst() : null;
  }

  /** @param xmlElement destination for project-local feature references */
  @Override
  public void saveValueToXML(final @NotNull MZmineProject project, final @NotNull Element xmlElement) {
    if (references == null || !matchesProject(ProjectService.getProject())) {
      return;
    }
    final var selected = selectionProject == null ? null : getValue();
    if (selected != null && selected.size() != references.size()) return;
    for (int i = 0; i < references.size(); i++) {
      final var feature = references.get(i);
      final var reference = XMLUtils.appendElement(xmlElement, FEATURE);
      reference.setAttribute(TABLE_NAME, selected == null ? feature.table
          : selected.get(i).getFeatureList().getName());
      reference.setAttribute(ROW_ID, Integer.toString(feature.rowId));
      reference.setAttribute(FILE_NAME, feature.file);
    }
  }

  @Override
  public String getDescription() {
    return "Features that this module will take as its input.";
  }

  @Override
  public FeaturesComponent createEditingComponent() {
    FeaturesComponent featuresComponent = new FeaturesComponent();
    return featuresComponent;
  }

  /**
   * @param component feature selector containing the current user selection
   */
  @Override
  public void setValueFromComponent(final @NotNull FeaturesComponent component) {
    setValue(component.getValue());
  }

  @Override
  public void setValueToComponent(FeaturesComponent component, @Nullable List<Feature> newValue) {
    component.setValue(newValue);
  }

  /** @return an independent selection with the same native feature references */
  @Override
  public @NotNull FeaturesParameter cloneParameter() {
    final var copy = new FeaturesParameter();
    copy.references = references;
    copy.selectionProject = selectionProject;
    return copy;
  }

  private record FeatureReference(@NotNull String table, int rowId, @NotNull String file,
                                  @Nullable WeakReference<FeatureList> manualTable) {}

}
