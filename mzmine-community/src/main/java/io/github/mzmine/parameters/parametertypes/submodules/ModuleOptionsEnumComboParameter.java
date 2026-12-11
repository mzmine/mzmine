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

package io.github.mzmine.parameters.parametertypes.submodules;

import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.UserParameter;
import io.github.mzmine.parameters.parametertypes.EmbeddedParameterSet;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Element;

/**
 * Simplifies the creating multiple options of algorithms or filters using a
 * {@link ModuleOptionsEnum}
 */
public class ModuleOptionsEnumComboParameter<EnumType extends Enum<EnumType> & ModuleOptionsEnum> implements
    UserParameter<EnumType, ModuleOptionsEnumComponent<EnumType>>,
    EmbeddedParameterSet<ParameterSet, EnumType> {

  private static final Logger logger = Logger.getLogger(
      ModuleOptionsEnumComboParameter.class.getName());
  private static final String MODULE_ELEMENT = "module"; // same as old ModuleComboParameter
  private static final String NAME_ATTRIBUTE = "name";
  private static final String SELECTED_ATTRIBUTE = "selected_item";
  protected final EnumMap<EnumType, ParameterSet> parametersMap;
  protected final boolean alwaysOpen;
  private final String name;
  private final String description;
  private @Nullable EnumType selectedValue;

  public ModuleOptionsEnumComboParameter(final String name, final String description,
      @NotNull final EnumType defaultValue) {
    this(name, description, defaultValue, true);
  }

  public ModuleOptionsEnumComboParameter(final String name, final String description,
      @NotNull final EnumType defaultValue, boolean alwaysOpen) {
    this(name, description, defaultValue.getDeclaringClass().getEnumConstants(), defaultValue,
        alwaysOpen);
  }

  /**
   * Uses first option as default
   */
  public ModuleOptionsEnumComboParameter(final String name, final String description,
      @NotNull final EnumType[] options) {
    this(name, description, options, true);
  }

  /**
   * Uses first option as default
   */
  public ModuleOptionsEnumComboParameter(final String name, final String description,
      @NotNull final EnumType[] options, boolean alwaysOpen) {
    this(name, description, options, options[0], alwaysOpen);
  }

  public ModuleOptionsEnumComboParameter(final String name, final String description,
      @NotNull final EnumType[] options, @NotNull final EnumType defaultValue) {
    this(name, description, options, defaultValue, true);
  }

  public ModuleOptionsEnumComboParameter(final String name, final String description,
      @NotNull final EnumType[] options, @NotNull final EnumType defaultValue, boolean alwaysOpen) {
    final EnumMap<EnumType, ParameterSet> parametersMap = new EnumMap<>(
        defaultValue.getDeclaringClass());
    for (final EnumType option : options) {
      parametersMap.put(option, option.getModuleParameters());
    }
    this(name, description, defaultValue, parametersMap, alwaysOpen);
  }

  /**
   * Used in clone parameter and to offer specialized parameter sets for some options, e.g., with
   * fewer choices in a specific context.
   *
   * @param selectedValue the selected option, null if none is selected, e.g., after loading a
   *                      removed option. checkValue then requires the user to select one.
   * @param parameters    the options and their parameters, used as is (not cloned)
   * @param alwaysOpen    if the parameters of the selected option are always shown
   */
  public ModuleOptionsEnumComboParameter(final String name, final String description,
      @Nullable final EnumType selectedValue,
      @NotNull final EnumMap<EnumType, ParameterSet> parameters, final boolean alwaysOpen) {
    this.name = name;
    this.description = description;
    this.selectedValue = selectedValue;
    this.parametersMap = parameters;
    this.alwaysOpen = alwaysOpen;
  }

  /**
   * Selects an option and sets its parameters
   *
   * @param value      the option to select
   * @param parameters the parameters of this option, values are copied
   */
  public void setValue(@NotNull final EnumType value, @NotNull final ParameterSet parameters) {
    setValue(value);
    setEmbeddedParameters(value, parameters);
  }


  /**
   * @return configured algorithms and their branch-specific parameters in display order
   */
  public @NotNull Map<EnumType, ParameterSet> getOptions() {
    return Collections.unmodifiableMap(parametersMap);
  }

  public ParameterSet getEmbeddedParameters(EnumType option) {
    return parametersMap.get(option);
  }

  @Override
  public ParameterSet getEmbeddedParameters() {
    return getEmbeddedParameters(selectedValue);
  }

  /**
   * Sets the parameters of the currently selected option. Requires a selected option, use
   * {@link #setValue(Enum, ParameterSet)} to select an option and set its parameters at once.
   *
   * @param params the parameters of the selected option, values are copied
   * @throws IllegalStateException if no option is selected, e.g., after loading a removed option
   */
  public void setEmbeddedParameters(@NotNull final ParameterSet params) {
    if (selectedValue == null) {
      throw new IllegalStateException(
          "Cannot set embedded parameters of parameter '%s' as no option is selected".formatted(
              name));
    }
    setEmbeddedParameters(selectedValue, params);
  }

  /**
   * @param option the option to set the parameters for
   * @param params the parameters of this option, values are copied
   */
  private void setEmbeddedParameters(@NotNull final EnumType option,
      @NotNull final ParameterSet params) {
    final ParameterSet embeddedParameters = getEmbeddedParameters(option);
    if (embeddedParameters == null) {
      parametersMap.put(option, params);
    } else {
      // copy parameters over. Just in case if there is already a component showing those parameters
      ParameterUtils.copyParameters(params, embeddedParameters);
    }
  }

  @Override
  public String getName() {
    return name;
  }

  @Override
  public String getDescription() {
    return description;
  }

  @Override
  @Nullable
  public EnumType getValue() {
    return selectedValue;
  }

  @Override
  public void setValue(EnumType value) {
    this.selectedValue = value;
  }

  /**
   * @return parameters of selected option
   */
  public ParameterSet setOptionGetParameters(EnumType option) {
    setValue(option);
    return getEmbeddedParameters(option);
  }

  @Override
  public ModuleOptionsEnumComboParameter<EnumType> cloneParameter() {
    EnumMap<EnumType, ParameterSet> copy = new EnumMap<>(parametersMap);
    for (final EnumType key : copy.keySet()) {
      var cloneParam = copy.get(key).cloneParameterSet();
      copy.put(key, cloneParam);
    }
    return new ModuleOptionsEnumComboParameter<>(name, description, selectedValue, copy,
        alwaysOpen);
  }

  @Override
  public ModuleOptionsEnumComponent<EnumType> createEditingComponent() {
    return new ModuleOptionsEnumComponent<>(name, description, parametersMap, selectedValue,
        alwaysOpen);
  }

  @Override
  public void setValueFromComponent(ModuleOptionsEnumComponent<EnumType> component) {
    this.selectedValue = component.getValue();
    final ParameterSet embedded = getEmbeddedParameters(selectedValue);
    component.updateParameterSetFromComponents(embedded);
  }

  @Override
  public void setValueToComponent(ModuleOptionsEnumComponent<EnumType> component,
      @Nullable EnumType newValue) {
    final ParameterSet embedded = getEmbeddedParameters(newValue);
    component.setSelectedValue(newValue, embedded);
  }

  @Override
  public void loadValueFromXML(Element xmlElement) {
    String selectedAttr = xmlElement.getAttribute(SELECTED_ATTRIBUTE);

    var childNodes = xmlElement.getChildNodes();
    for (int i = 0; i < childNodes.getLength(); i++) {
      if (!(childNodes.item(i) instanceof Element nextElement) || !MODULE_ELEMENT.equals(
          nextElement.getTagName())) {
        continue;
      }

      String optionName = nextElement.getAttribute(NAME_ATTRIBUTE);
      getOptionByName(optionName).ifPresent(option -> {
        var parameters = parametersMap.get(option);
        if (parameters == null) {
          return;
        }
        parameters.loadValuesFromXML(nextElement);
      });
    }

    getOptionByName(selectedAttr).ifPresentOrElse(this::setValue, () -> {
      // removed options (e.g., an old mass detector) the value is set to null so that
      // the user has to select an option. checkValue prohibits a batch start
      // ParameterSet implementations may set a replacement in handleLoadedParameters
      logger.warning(
          "Option '%s' of parameter '%s' is not available anymore. Please select another option.".formatted(
              selectedAttr, name));
      setValue(null);
    });
  }

  private @NotNull Optional<EnumType> getOptionByName(final String id) {
    // find by stable ID
    return parametersMap.keySet().stream().filter(key -> key.getStableId().equals(id)).findFirst();
  }

  @Override
  public void saveValueToXML(Element xmlElement) {
    if (selectedValue != null) {
      xmlElement.setAttribute(SELECTED_ATTRIBUTE, selectedValue.getStableId());
    }

    var document = xmlElement.getOwnerDocument();

    for (final var entry : parametersMap.entrySet()) {
      Element paramElement = document.createElement(MODULE_ELEMENT);
      // save with stable ID which should not change even if module name changes
      paramElement.setAttribute(NAME_ATTRIBUTE, entry.getKey().getStableId());
      xmlElement.appendChild(paramElement);
      var parameterSet = entry.getValue();
      parameterSet.saveValuesToXML(paramElement);
    }
  }

  @Override
  public boolean checkValue(Collection<String> errorMessages) {
    if (selectedValue == null) {
      errorMessages.add(
          "No option selected for parameter '%s'. Please select one of: %s".formatted(name,
              parametersMap.keySet()));
      return false;
    }
    return checkEmbeddedValues(errorMessages);
  }

  @Override
  public void setSkipSensitiveParameters(boolean skipSensitiveParameters) {
    // delegate skipSensitiveParameters to embedded ParameterSet
    for (var params : parametersMap.values()) {
      params.setSkipSensitiveParameters(skipSensitiveParameters);
    }
  }

  @Override
  public boolean valueEquals(Parameter<?> that) {
    if (!(that instanceof ModuleOptionsEnumComboParameter<?> thatOpt)) {
      return false;
    }

    if (!Objects.equals(selectedValue, thatOpt.getValue())) {
      return false;
    }

    return ParameterUtils.equalValues(getEmbeddedParameters(), thatOpt.getEmbeddedParameters(),
        false, false);
  }

  /**
   * @return method to retrieve value and parameters
   */
  public ValueWithParameters<EnumType> getValueWithParameters() {
    var value = getValue();
    var params = getEmbeddedParameters();
    return new ValueWithParameters<>(value, params);
  }

}
