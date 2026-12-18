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

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.parameters.AbstractParameter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Element;

/**
 * Selects the mzatlas databases to search. The selection is a list of entries, each a database id,
 * a group name (e.g. {@code ALL_MS2}, {@code ALL_GC_EI}) or {@value #ALL}. Two filters include
 * low-resolution MS2 spectra and spectra with a non-commercial license. The entries are saved as a
 * comma-separated list.
 */
public class MzatlasDatabaseSelectionParameter extends
    AbstractParameter<MzatlasSelection, MzatlasDatabaseSelectionComponent> {

  /** Entry that selects all installed databases; the default. */
  public static final String ALL = "ALL";
  /** XML attribute of the low-resolution MS2 filter. */
  private static final String INCLUDE_LR_MS2_ATTRIBUTE = "include_lr_ms2";
  /** XML attribute of the non-commercial filter. */
  private static final String INCLUDE_NON_COMMERCIAL_ATTRIBUTE = "include_non_commercial";
  /** Default of the low-resolution MS2 filter, also used when the XML attribute is missing. */
  static final boolean DEFAULT_INCLUDE_LR_MS2 = true;

  private MzatlasSelection value;

  public MzatlasDatabaseSelectionParameter() {
    super("mzatlas databases", """
            The mzatlas databases to search:
            ALL installed databases (default), group names such as ALL_MS2, or single databases.
            Each query only uses the selected databases that are unlocked and hold its spectrum type and polarity.
            Include low resolution MS2 (on by default) searches at integer m/z resolution.
            Include NC also returns open-library spectra whose license forbids commercial use (e.g., CC BY-NC).
            Install databases under Tools > Libraries > mzatlas databases.
            Off searches the imported spectral libraries only.""",
        MzatlasSelection.of(List.of(ALL)));
  }

  @Override
  public MzatlasSelection getValue() {
    return value;
  }

  @Override
  public void setValue(@Nullable MzatlasSelection newValue) {
    value = newValue == null ? MzatlasSelection.of(null) : newValue;
  }

  /**
   * Returns the selected entries, or {@value #ALL} if there are none.
   *
   * @param tokens the selected entries
   * @return the entries, or a list with only {@value #ALL}
   */
  public static @NotNull List<String> orAll(@Nullable List<String> tokens) {
    return tokens == null || tokens.isEmpty() ? List.of(ALL) : tokens;
  }

  /**
   * Trims the entries and removes blanks and duplicates. Returns only {@value #ALL} if it is
   * selected.
   *
   * @param values the selected entries
   * @return the cleaned entries, empty if there are none
   */
  static @NotNull List<String> clean(@Nullable Collection<String> values) {
    final List<String> cleaned = new ArrayList<>();
    if (values == null) {
      return cleaned;
    }
    for (final String value : values) {
      final String token = value == null ? "" : value.trim();
      if (!token.isEmpty() && !cleaned.contains(token)) {
        cleaned.add(token);
      }
    }
    return cleaned.contains(ALL) ? List.of(ALL) : cleaned;
  }

  /**
   * Parses the saved comma-separated entries.
   *
   * @param text the saved text
   * @return the cleaned entries, empty if there are none
   */
  static @NotNull List<String> parse(@Nullable String text) {
    return text == null ? List.of() : clean(List.of(text.split(",")));
  }

  @Override
  public boolean checkValue(@NotNull MZmineProject project,
      @NotNull Collection<String> errorMessages) {
    return true;
  }

  @Override
  public void loadValueFromXML(@NotNull MZmineProject project, @NotNull Element xmlElement) {
    final boolean includeLowResolutionMs2 =
        xmlElement.hasAttribute(INCLUDE_LR_MS2_ATTRIBUTE) ? Boolean.parseBoolean(
            xmlElement.getAttribute(INCLUDE_LR_MS2_ATTRIBUTE)) : DEFAULT_INCLUDE_LR_MS2;
    setValue(new MzatlasSelection(parse(xmlElement.getTextContent()), includeLowResolutionMs2,
        Boolean.parseBoolean(xmlElement.getAttribute(INCLUDE_NON_COMMERCIAL_ATTRIBUTE))));
  }

  @Override
  public void saveValueToXML(@NotNull MZmineProject project, @NotNull Element xmlElement) {
    xmlElement.setTextContent(String.join(",", value.tokens()));
    // always write it, so a saved batch keeps its meaning if the default changes
    xmlElement.setAttribute(INCLUDE_LR_MS2_ATTRIBUTE,
        Boolean.toString(value.includeLowResolutionMs2()));
    if (value.includeNonCommercial()) {
      xmlElement.setAttribute(INCLUDE_NON_COMMERCIAL_ATTRIBUTE, "true");
    }
  }

  @Override
  public MzatlasDatabaseSelectionComponent createEditingComponent() {
    final MzatlasDatabaseSelectionComponent component = MzatlasDatabaseSelectionComponent.withShardFilters(
        value.tokens());
    component.setIncludeLowResolutionMs2(value.includeLowResolutionMs2());
    component.setIncludeNonCommercial(value.includeNonCommercial());
    return component;
  }

  @Override
  public void setValueFromComponent(MzatlasDatabaseSelectionComponent component) {
    setValue(new MzatlasSelection(component.getValue(), component.isIncludeLowResolutionMs2(),
        component.isIncludeNonCommercial()));
  }

  @Override
  public void setValueToComponent(MzatlasDatabaseSelectionComponent component,
      @Nullable MzatlasSelection newValue) {
    final MzatlasSelection shown = newValue == null ? MzatlasSelection.of(null) : newValue;
    component.setValue(shown.tokens());
    component.setIncludeLowResolutionMs2(shown.includeLowResolutionMs2());
    component.setIncludeNonCommercial(shown.includeNonCommercial());
  }

  @Override
  public MzatlasDatabaseSelectionParameter cloneParameter() {
    final MzatlasDatabaseSelectionParameter copy = new MzatlasDatabaseSelectionParameter();
    copy.setValue(value);
    return copy;
  }
}
