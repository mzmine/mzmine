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

import io.github.mzmine.parameters.AbstractParameter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Element;

/**
 * Which mzatlas databases to search, as selection tokens: {@value #ALL} (the default), group
 * tags, or database ids, and which of their shards: the low-resolution MS2 shards (ion-trap and
 * triple-quadrupole libraries, matched at integer m/z;
 * mzatlas doc 03 §3) unless excluded, and spectra under non-commercial licenses (CC BY-NC
 * records an open database keeps; mzatlas doc 06 §2) only when included. Chosen in a popover
 * listing the engine's databases; the tokens are stored as a comma-separated list, so batch files
 * stay readable.
 */
public class MzatlasDatabaseSelectionParameter extends
    AbstractParameter<MzatlasDatabaseSelectionParameter.Value, MzatlasDatabaseSelectionComponent> {

  /** Selects every installed database; the default. */
  public static final String ALL = "ALL";
  /** The XML attribute of the low-resolution MS2 filter. */
  private static final String INCLUDE_LR_MS2_ATTRIBUTE = "include_lr_ms2";
  /** The XML attribute of the non-commercial filter. */
  private static final String INCLUDE_NON_COMMERCIAL_ATTRIBUTE = "include_non_commercial";
  /**
   * The low-resolution MS2 filter's default, also for a saved selection without the attribute.
   */
  static final boolean DEFAULT_INCLUDE_LR_MS2 = true;

  /**
   * The selected databases and filters.
   *
   * @param tokens                  {@code ALL}, group tags, or database ids
   * @param includeLowResolutionMs2 also search the low-resolution MS2 shards of the selected
   *                                databases; on by default, since many compounds have only such
   *                                spectra (on the NIST MS/MS gate a third of the held-out
   *                                positive-mode compounds, mzatlas doc 10 §4)
   * @param includeNonCommercial    also return library spectra whose license forbids commercial
   *                                use (CC BY-NC families of open databases); off by default.
   *                                Licensed databases such as NIST gate their content with their
   *                                key and have no such spectra.
   */
  public record Value(@NotNull List<String> tokens, boolean includeLowResolutionMs2,
                      boolean includeNonCommercial) {

    public Value {
      tokens = List.copyOf(orAll(clean(tokens)));
    }

    /**
     * The given tokens with the default filters: low resolution MS2 included, non-commercial left
     * out.
     *
     * @param tokens the selected tokens; {@code null} or empty selects all databases
     * @return the selection with the default filters
     */
    public static @NotNull Value of(@Nullable List<String> tokens) {
      return new Value(tokens == null ? List.of() : tokens, DEFAULT_INCLUDE_LR_MS2, false);
    }
  }

  private Value value;

  public MzatlasDatabaseSelectionParameter() {
    super("mzatlas databases", """
        The mzatlas databases to search: ALL installed databases (default), group tags such as \
        ALL_MS2 or open, or single databases. Each query only uses the selected databases that \
        are unlocked and hold its spectrum type and polarity. Include low resolution MS2 (on by \
        default) also searches their ion trap and triple quadrupole MS2 libraries at integer m/z; \
        hits of a compound found in an accurate-mass library keep that spectrum. Include NC also \
        returns open-library spectra whose license forbids commercial use (CC BY-NC); each hit \
        names its license and contributor. Install databases under Tools > Libraries > mzatlas \
        databases. Off searches the imported spectral libraries only.""",
        Value.of(List.of(ALL)));
  }

  @Override
  public Value getValue() {
    return value;
  }

  @Override
  public void setValue(@Nullable Value newValue) {
    value = newValue == null ? Value.of(null) : newValue;
  }

  /**
   * @param tokens the selected tokens
   * @return the tokens a blank selection stands for: {@value #ALL}
   */
  public static @NotNull List<String> orAll(@Nullable List<String> tokens) {
    return tokens == null || tokens.isEmpty() ? List.of(ALL) : tokens;
  }

  /** Trim, drop blanks and duplicates; {@code ALL} absorbs everything else. */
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

  /** Parse the stored comma-separated form. */
  static @NotNull List<String> parse(@Nullable String text) {
    return text == null ? List.of() : clean(List.of(text.split(",")));
  }

  @Override
  public boolean checkValue(Collection<String> errorMessages) {
    return true;
  }

  @Override
  public void loadValueFromXML(Element xmlElement) {
    final boolean includeLowResolutionMs2 =
        xmlElement.hasAttribute(INCLUDE_LR_MS2_ATTRIBUTE) ? Boolean.parseBoolean(
            xmlElement.getAttribute(INCLUDE_LR_MS2_ATTRIBUTE)) : DEFAULT_INCLUDE_LR_MS2;
    setValue(new Value(parse(xmlElement.getTextContent()), includeLowResolutionMs2,
        Boolean.parseBoolean(xmlElement.getAttribute(INCLUDE_NON_COMMERCIAL_ATTRIBUTE))));
  }

  @Override
  public void saveValueToXML(Element xmlElement) {
    xmlElement.setTextContent(String.join(",", value.tokens()));
    // always written: a batch file must not change meaning with the default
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
    setValue(new Value(component.getValue(), component.isIncludeLowResolutionMs2(),
        component.isIncludeNonCommercial()));
  }

  @Override
  public void setValueToComponent(MzatlasDatabaseSelectionComponent component,
      @Nullable Value newValue) {
    final Value shown = newValue == null ? Value.of(null) : newValue;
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
