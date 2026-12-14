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

package io.github.mzmine.parameters.parametertypes.combonested;

import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.UserParameter;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Nested combo parameter
 * presents a list of choices each with their own set of subparameters
 * displayed with combobox and a list of subparameters below based on the combobox choice
 * allows for a flat definition of all necessary module parameters in a single module parameters class
 * but the nested structure is given only to the nested combo parameter with a map storing a separate
 * parameters set for each of the combo choices
 * for example usage see {@code MassCalibrationParameters} and io.github.mzmine.modules.dataprocessing.masscalibration
 */
public class NestedComboParameter implements UserParameter<NestedCombo, NestedComboboxComponent> {

  private final String name;
  private final String description;
  protected TreeMap<String, ParameterSet> choices;
  protected String defaultChoice;
  protected boolean showNestedParamsOnStart;
  protected Integer prefWidth;
  private NestedCombo value;

  public NestedComboParameter(String name, String description,
                              TreeMap<String, ParameterSet> choices, String defaultChoice,
                              boolean showNestedParamsOnStart, Integer prefWidth) {
    this.name = name;
    this.description = description;
    this.choices = choices;
    this.defaultChoice = defaultChoice;
    this.showNestedParamsOnStart = showNestedParamsOnStart;
    this.prefWidth = prefWidth;
  }

  public NestedComboParameter(String name, String description,
                              TreeMap<String, ParameterSet> choices, String defaultChoice) {
    this(name, description, choices, defaultChoice, true, null);
  }

  /**
   * @return the configured branches, including branches of an untouched parameter
   */
  public @NotNull Map<String, ParameterSet> getChoices() {
    return Collections.unmodifiableMap(value == null ? choices : value.getChoices());
  }

  /**
   * @return the initial branch or the selection currently being edited
   */
  public @NotNull String getSelectedChoice() {
    return value == null ? defaultChoice : value.getCurrentChoice();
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
  public NestedComboboxComponent createEditingComponent() {
    return new NestedComboboxComponent(choices, value != null ? value.getCurrentChoice() : defaultChoice,
            showNestedParamsOnStart, prefWidth);
  }

  @Override
  public @NotNull NestedComboParameter cloneParameter() {
    final TreeMap<String, ParameterSet> clonedChoices = new TreeMap<>();
    getChoices().forEach((choice, settings) -> clonedChoices.put(choice, settings.cloneParameterSet()));
    final NestedComboParameter copy = new NestedComboParameter(name, description, clonedChoices, defaultChoice,
            showNestedParamsOnStart, prefWidth);
    if (value != null) copy.setValue(new NestedCombo(clonedChoices, value.getCurrentChoice()));
    return copy;
  }

  /**
   * @param other parameter to compare with this one
   * @return whether the selected choice and all saved branch settings are equal
   */
  @Override
  public boolean valueEquals(final @Nullable Parameter<?> other) {
    if (!(other instanceof NestedComboParameter combo)) {
      return false;
    }
    if (value == null || combo.value == null) {
      return value == combo.value;
    }
    // Applied methods keep independent copies of every branch, including inactive settings.
    final var branches = value.getChoices();
    final var otherBranches = combo.value.getChoices();
    return Objects.equals(value.getCurrentChoice(), combo.value.getCurrentChoice())
        && branches.keySet().equals(otherBranches.keySet())
        && branches.entrySet().stream().allMatch(entry -> ParameterUtils.equalValues(
            entry.getValue(), otherBranches.get(entry.getKey()), false, false));
  }

  @Override
  public void setValueFromComponent(NestedComboboxComponent component) {
    component.updateParameterSetFromComponents();
    this.value = new NestedCombo(component.choices, component.getCurrentChoice());
  }

  @Override
  public void setValueToComponent(NestedComboboxComponent component, @Nullable NestedCombo newValue) {
    if (newValue == null) {
      component.setCurrentChoice(null);
      return;
    }

    component.setCurrentChoice(newValue.currentChoice);
    for (String choice : component.choices.keySet()) {
      for (Parameter p : choices.get(choice).getParameters())
        component.choices.get(choice).getParameter(p).setValue(newValue.choices.get(choice).getParameter(p).getValue());
    }
  }

  @Override
  public NestedCombo getValue() {
    return value;
  }

  @Override
  public void setValue(NestedCombo newValue) {
    this.value = newValue;
  }

  @Override
  public void loadValueFromXML(Element xmlElement) {
    NodeList currentChoiceList = xmlElement.getElementsByTagName("currentchoice");
    if (currentChoiceList.getLength() == 0) {
      return;
    }
    String currentChoice = currentChoiceList.item(currentChoiceList.getLength() - 1).getTextContent();

//    TreeMap<String, ParameterSet> choices = new TreeMap<>();
    NodeList choicesList = xmlElement.getElementsByTagName("choice");
    for (int i = 0; i < choicesList.getLength(); i++) {
      Element choice = (Element) choicesList.item(i);
      String choiceName = choice.getAttribute("name");
      ParameterSet choiceParameterSet = choices.get(choiceName).cloneParameterSet();
      choiceParameterSet.loadValuesFromXML((Element) choice.getElementsByTagName("value").item(0));
      choices.put(choiceName, choiceParameterSet);
    }

    this.value = new NestedCombo(choices, currentChoice);
  }

  @Override
  public void saveValueToXML(Element xmlElement) {
    if (value == null) {
      return;
    }
    Document parentDocument = xmlElement.getOwnerDocument();
    Element currentChoiceElement = parentDocument.createElement("currentchoice");
    currentChoiceElement.setTextContent(value.getCurrentChoice());
    xmlElement.appendChild(currentChoiceElement);

    for (Map.Entry<String, ParameterSet> choice : value.getChoices().entrySet()) {
      Element choiceElement = parentDocument.createElement("choice");
      choiceElement.setAttribute("name", choice.getKey());
      Element choiceInnerElement = parentDocument.createElement("value");
      choice.getValue().saveValuesToXML(choiceInnerElement);
      choiceElement.appendChild(choiceInnerElement);
      xmlElement.appendChild(choiceElement);
    }
  }

  @Override
  public boolean checkValue(Collection<String> errorMessages) {
    if (value == null) {
      errorMessages.add(name + " is not set properly");
      return false;
    }

    return value.getCurrentChoiceParameterSet().checkParameterValues(errorMessages);
  }

}
