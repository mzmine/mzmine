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
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.parameters.UserParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeaturesSelection.FeatureReference;
import io.github.mzmine.util.XMLUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Element;

/**
 * Selects feature overlays for the TIC/XIC visualizer.
 */
public class FeaturesParameter implements UserParameter<FeaturesSelection, FeaturesComponent> {

  private static final String FEATURE = "feature";
  private static final String FEATURE_LIST_NAME = "peaklist_name";
  private static final String ROW_ID = "peaklist_row_id";
  private static final String FILE_NAME = "rawdatafile_name";
  private static final String INVALID_REFERENCE = "A selected feature was not found in the project. Reselect the features.";

  // null after loading malformed XML, so that the check fails even if the caller handles the exception
  private @Nullable FeaturesSelection value = new FeaturesSelection();

  @Override
  public String getName() {
    return "Features";
  }

  /**
   * @return the selection, use {@link FeaturesSelection#getMatchingFeatures(MZmineProject)} to get
   * the features
   */
  @Override
  public @NotNull FeaturesSelection getValue() {
    return value == null ? new FeaturesSelection() : value;
  }

  /**
   * @param newValue the new selection, or null to clear the selection
   */
  @Override
  public void setValue(@Nullable final FeaturesSelection newValue) {
    value = newValue == null ? new FeaturesSelection() : newValue;
  }

  /**
   * @param project       the project that needs to contain all selected features
   * @param errorMessages receives an error if a selected feature is not in the project
   * @return true if all selected features are in the project
   */
  @Override
  public boolean checkValue(@NotNull final MZmineProject project,
      @NotNull final Collection<String> errorMessages) {
    if (value == null || value.getMatchingFeatures(project).size() != value.references().size()) {
      errorMessages.add(INVALID_REFERENCE);
      return false;
    }
    return true;
  }

  /**
   * @param project    not used, references are resolved during evaluation as the parameters may be
   *                   loaded before the feature lists
   * @param xmlElement saved feature references
   */
  @Override
  public void loadValueFromXML(@NotNull final MZmineProject project,
      @NotNull final Element xmlElement) {
    value = null;
    final List<FeatureReference> loaded = new ArrayList<>();
    for (final Element element : XMLUtils.streamChildElementsByTagName(xmlElement, FEATURE)
        .toList()) {
      loaded.add(new FeatureReference(
          new FeatureListPlaceholder(XMLUtils.requireAttribute(element, FEATURE_LIST_NAME)),
          Integer.parseInt(XMLUtils.requireAttribute(element, ROW_ID)),
          XMLUtils.requireAttribute(element, FILE_NAME)));
    }
    value = new FeaturesSelection(loaded);
  }

  /**
   * @param project    used to save the current name of feature lists that were renamed
   * @param xmlElement destination for the feature references
   */
  @Override
  public void saveValueToXML(@NotNull final MZmineProject project,
      @NotNull final Element xmlElement) {
    for (final FeatureReference reference : getValue().references()) {
      final ModularFeatureList flist = reference.featureList().getMatchingFeatureList(project);
      final Element element = XMLUtils.appendElement(xmlElement, FEATURE);
      element.setAttribute(FEATURE_LIST_NAME,
          flist == null ? reference.featureList().getName() : flist.getName());
      element.setAttribute(ROW_ID, Integer.toString(reference.rowId()));
      element.setAttribute(FILE_NAME, reference.rawFileName());
    }
  }

  @Override
  public String getDescription() {
    return "Features that this module will take as its input.";
  }

  @Override
  public FeaturesComponent createEditingComponent() {
    return new FeaturesComponent();
  }

  /**
   * @param component feature selector containing the current user selection
   */
  @Override
  public void setValueFromComponent(@NotNull final FeaturesComponent component) {
    setValue(component.getValue());
  }

  @Override
  public void setValueToComponent(@NotNull final FeaturesComponent component,
      @Nullable final FeaturesSelection newValue) {
    component.setValue(newValue);
  }

  /**
   * @return a copy with the same immutable selection
   */
  @Override
  public @NotNull FeaturesParameter cloneParameter() {
    final FeaturesParameter copy = new FeaturesParameter();
    copy.value = value;
    return copy;
  }

}
