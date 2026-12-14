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
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.parameters.UserParameter;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.util.XMLUtils;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Element;

/**
 * @author akshaj This class represents the parameter Features in the parameter setup dialog of the
 * Fx3DVisualizer.
 */
public class FeaturesParameter implements UserParameter<List<Feature>, FeaturesComponent> {

  private static final String FEATURE = "feature";
  private static final String TABLE_NAME = "peaklist_name";
  private static final String ROW_ID = "peaklist_row_id";
  private static final String FILE_NAME = "rawdatafile_name";
  private static final String INVALID_REFERENCE =
      "A selected feature no longer identifies a unique feature in the current project. Reselect the feature.";

  private static final ScopedValue<MZmineProject> LOADING_PROJECT = ScopedValue.newInstance();

  private List<Feature> value;
  private @Nullable WeakReference<MZmineProject> referenceProject;
  private List<FeatureReference> deferredReferences = List.of();
  private boolean unresolvedReference;

  @Override
  public String getName() {
    return "Features";
  }

  /** @return the selection, or an empty list if its tables are no longer in the project */
  @Override
  public @Nullable List<Feature> getValue() {
    if (referenceProject != null) {
      final var project = referenceProject.get();
      if (project == null || project != ProjectService.getProject()) {
        return List.of();
      }
      if (unresolvedReference) {
        try {
          value = resolveReferences(project, deferredReferences);
          deferredReferences = List.of();
          unresolvedReference = false;
        } catch (IllegalArgumentException ignored) {
          // decision: opening an archive loads configuration before its tables. Keep the references
          // so a later lookup can resolve them without reloading the configuration.
          return List.of();
        }
      }
    }
    return hasCurrentTables() ? value : List.of();
  }

  /**
   * @param newValue explicitly selected features, or null to leave the selection unset
   */
  @Override
  public void setValue(final @Nullable List<Feature> newValue) {
    value = newValue;
    referenceProject = newValue == null || newValue.isEmpty() ? null
        : new WeakReference<>(ProjectService.getProject());
    deferredReferences = List.of();
    unresolvedReference = false;
  }

  /**
   * @param errorMessages receives an actionable error if a saved selection no longer resolves
   * @return whether the selection can be used
   */
  @Override
  public boolean checkValue(final @NotNull Collection<String> errorMessages) {
    if (unresolvedReference) {
      getValue();
    }
    if (unresolvedReference || !matchesProject() || !hasCurrentTables()) {
      errorMessages.add(INVALID_REFERENCE);
      return false;
    }
    return true;
  }

  /** @return whether the selection belongs to the project currently open */
  private boolean matchesProject() {
    return referenceProject == null || referenceProject.get() == ProjectService.getProject();
  }

  /**
   * @param xmlElement saved feature references for the current project
   */
  @Override
  public void loadValueFromXML(final @NotNull Element xmlElement) {
    // decision: fail atomically without reusing an older selection when one reference is invalid.
    setValue(List.of());
    unresolvedReference = true;
    final var references = new ArrayList<FeatureReference>();
    for (final var reference : XMLUtils.streamChildElementsByTagName(xmlElement, FEATURE).toList()) {
      final String table = referenceText(reference, TABLE_NAME);
      final String row = referenceText(reference, ROW_ID);
      final String file = referenceText(reference, FILE_NAME);
      // Older versions wrote element node values. Those serialized as empty placeholder tags.
      if (table.isBlank() && row.isBlank() && file.isBlank()) {
        continue;
      }
      if (table.isBlank() || row.isBlank() || file.isBlank()) {
        throw new IllegalArgumentException(INVALID_REFERENCE);
      }
      references.add(new FeatureReference(table, rowId(row), file));
    }
    if (!references.isEmpty() && LOADING_PROJECT.isBound()) {
      referenceProject = new WeakReference<>(LOADING_PROJECT.get());
      deferredReferences = List.copyOf(references);
    } else {
      setValue(resolveReferences(ProjectService.getProject(), references));
    }
  }

  /**
   * @param project the archive being loaded
   * @param loadConfiguration native configuration load performed before its tables are available
   */
  public static void loadProjectReferencesLater(final @NotNull MZmineProject project,
      final @NotNull Runnable loadConfiguration) {
    ScopedValue.where(LOADING_PROJECT, project).run(loadConfiguration);
  }

  /**
   * @param project project containing the selected features
   * @param references serialized references
   * @return the complete selection if all references resolve
   */
  private static @NotNull List<Feature> resolveReferences(final @NotNull MZmineProject project,
      final @NotNull List<FeatureReference> references) {
    return references.stream()
        .map(reference -> resolve(project, reference.table, reference.rowId, reference.file))
        .toList();
  }

  /**
   * @param reference enclosing feature element
   * @param tag direct child containing one reference value
   * @return saved text, or an empty string for an absent legacy field
   */
  private static @NotNull String referenceText(final @NotNull Element reference,
      final @NotNull String tag) {
    final var children = XMLUtils.streamChildElementsByTagName(reference, tag).limit(2).toList();
    if (children.size() > 1) {
      throw new IllegalArgumentException(INVALID_REFERENCE);
    }
    return children.isEmpty() ? "" : children.getFirst().getTextContent();
  }

  /**
   * @param saved numeric ID or historical display label beginning with the row ID
   * @return stable integer row ID
   */
  private static int rowId(final @NotNull String saved) {
    final int oldLabelSuffix = saved.indexOf(" m/z ");
    final String id = saved.startsWith("#") && oldLabelSuffix > 1
        ? saved.substring(1, oldLabelSuffix) : saved.strip();
    try {
      return Integer.parseInt(id);
    } catch (NumberFormatException ex) {
      throw new IllegalArgumentException(INVALID_REFERENCE, ex);
    }
  }

  /**
   * @param project current project
   * @param tableName native project table name
   * @param rowId stable feature row ID
   * @param fileName raw data file name within the selected table
   * @return feature resolved without substituting a similar or ambiguous match
   */
  private static @NotNull Feature resolve(final @NotNull MZmineProject project,
      final @NotNull String tableName, final int rowId, final @NotNull String fileName) {
    final var table = uniqueMatch(project.getCurrentFeatureLists(),
        list -> list.getName().equals(tableName));
    final var row = uniqueMatch(table.getRows(), item -> item.getID() == rowId);
    final var file = uniqueMatch(table.getRawDataFiles(), item -> item.getName().equals(fileName));
    final var feature = row.getFeature(file);
    if (feature == null) {
      throw new IllegalArgumentException(INVALID_REFERENCE);
    }
    return feature;
  }

  /**
   * @param values possible matches
   * @param match exact native identity match
   * @param <T> referenced project object type
   * @return the sole matching object
   */
  private static <T> @NotNull T uniqueMatch(final @NotNull List<T> values,
      final @NotNull Predicate<T> match) {
    final var found = values.stream().filter(match).limit(2).toList();
    if (found.size() != 1) {
      throw new IllegalArgumentException(INVALID_REFERENCE);
    }
    return found.getFirst();
  }

  /**
   * @param xmlElement destination for project-local feature references
   */
  @Override
  public void saveValueToXML(final @NotNull Element xmlElement) {
    final var features = getValue();
    if (!matchesProject()) {
      return;
    }
    if (unresolvedReference) {
      deferredReferences.forEach(reference -> writeReference(xmlElement, reference));
      return;
    }
    if (features == null) {
      return;
    }
    for (final Feature feature : features) {
      final FeatureList table = feature.getFeatureList();
      final FeatureListRow row = table == null ? null : table.getFeatureRow(feature);
      final var file = feature.getRawDataFile();
      if (row == null || file == null) {
        throw new IllegalArgumentException(INVALID_REFERENCE);
      }
      writeReference(xmlElement, new FeatureReference(table.getName(), row.getID(), file.getName()));
    }
  }

  /**
   * @param xmlElement destination for the reference
   * @param feature selected feature identifiers
   */
  private static void writeReference(final @NotNull Element xmlElement,
      final @NotNull FeatureReference feature) {
    final var reference = XMLUtils.appendElement(xmlElement, FEATURE);
    XMLUtils.appendElement(reference, TABLE_NAME).setTextContent(feature.table);
    XMLUtils.appendElement(reference, ROW_ID).setTextContent(Integer.toString(feature.rowId));
    XMLUtils.appendElement(reference, FILE_NAME).setTextContent(feature.file);
  }

  @Override
  public String getDescription() {
    return "Features that this module will take as its input.";
  }

  /** @return whether the current project still contains the original tables of all selections */
  private boolean hasCurrentTables() {
    if (value == null || value.isEmpty()) {
      return true;
    }
    final var tables = ProjectService.getProject().getCurrentFeatureLists();
    return value.stream().allMatch(feature -> tables.stream()
        .anyMatch(table -> table == feature.getFeatureList()));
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
    if (value != null) {
      copy.value = new ArrayList<>(value);
    }
    copy.referenceProject = referenceProject;
    copy.deferredReferences = deferredReferences;
    copy.unresolvedReference = unresolvedReference;
    return copy;
  }

  private record FeatureReference(@NotNull String table, int rowId, @NotNull String file) {}

}
