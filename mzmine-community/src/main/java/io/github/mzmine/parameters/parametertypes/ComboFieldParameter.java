/*
 * Copyright (c) 2004-2022 The MZmine Development Team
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

package io.github.mzmine.parameters.parametertypes;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.UserParameter;
import java.util.Collection;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Element;

public class ComboFieldParameter<E extends Enum<?>> implements UserParameter<ComboFieldValue<E>, ComboFieldComponent<E>> {
  private final String name, description;
  private final boolean valueRequired;
  private final Class<E> options;
  private ComboFieldValue<E> value;

  public ComboFieldParameter(String name, String description, Class<E> options, boolean valueRequired,
      ComboFieldValue<E> defaultValue) {
    this.name = name;
    this.description = description;
    this.options = options;
    this.valueRequired = valueRequired;
    this.value = defaultValue;
  }

  @Override
  public String getName() {
    return name;
  }

  @Override
  public String getDescription() {
    return description;
  }

  public boolean isValueRequired() {
    return valueRequired;
  }

  @Override
  public ComboFieldComponent<E> createEditingComponent() {
    return new ComboFieldComponent<>(options, value);
  }

  @Override
  public ComboFieldValue<E> getValue() {
    return value;
  }

  @Override
  public void setValue(ComboFieldValue<E> value) {
    this.value = value;
  }

  /** @return an independently editable text and choice value */
  @Override
  public @NotNull ComboFieldParameter<E> cloneParameter() {
    final ComboFieldValue<E> copiedValue = value == null ? null
        : new ComboFieldValue<>(value.getFieldText(), value.getValueType());
    return new ComboFieldParameter<>(name, description, options, valueRequired, copiedValue);
  }

  /**
   * @param other parameter to compare with this one
   * @return whether the stored text and enum choice are equal
   */
  @Override
  public boolean valueEquals(final @Nullable Parameter<?> other) {
    if (!(other instanceof ComboFieldParameter<?> field) || getClass() != field.getClass()) {
      return false;
    }
    final var otherValue = field.getValue();
    if (value == null || otherValue == null) {
      return value == otherValue;
    }
    return value.getValueType() == otherValue.getValueType()
        && Objects.equals(value.getFieldText(), otherValue.getFieldText());
  }

  @Override
  public void setValueFromComponent(ComboFieldComponent<E> component) {
    value = component.getValue();
  }

  @Override
  public void setValueToComponent(ComboFieldComponent<E> component, @Nullable ComboFieldValue<E> newValue) {
    component.setValue(newValue);
  }

  /**
   * @param project    not used, the value does not depend on a project
   * @param xmlElement saved text and choice, separated by a tab
   */
  @Override
  public void loadValueFromXML(final @NotNull MZmineProject project,
      final @NotNull Element xmlElement) {
    final String saved = xmlElement.getTextContent();
    // An empty disabled optional setting should keep its value for the editor.
    if (saved.isBlank() && !"true".equalsIgnoreCase(xmlElement.getAttribute("selected"))) {
      return;
    }
    final String[] fields = saved.split("\t", -1);
    if (fields.length == 2) {
      for (final E option : options.getEnumConstants()) {
        if (option.toString().equals(fields[1])) {
          setValue(new ComboFieldValue<>(fields[0], option));
          return;
        }
      }
    }
    throw new IllegalArgumentException("Expected text and a valid choice for " + name);
  }

  @Override
  public void saveValueToXML(@NotNull MZmineProject project, @NotNull Element xmlElement) {
    if (value == null) {
      return;
    }

    xmlElement.setTextContent(value.getFieldText() + "\t" + value.getValueType().toString());
  }

  @Override
  public boolean checkValue(@NotNull MZmineProject project,
      @NotNull Collection<String> errorMessages) {
    if (valueRequired && value == null) {
      errorMessages.add(name + " is not set properly");
      return false;
    }

    return true;
  }

}
