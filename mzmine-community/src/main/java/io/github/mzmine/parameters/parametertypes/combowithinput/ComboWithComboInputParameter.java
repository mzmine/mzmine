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

package io.github.mzmine.parameters.parametertypes.combowithinput;

import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import io.github.mzmine.parameters.parametertypes.ComboParameter;
import java.util.Collection;
import javafx.collections.ObservableList;
import org.jetbrains.annotations.NotNull;

/**
 * A {@link ComboWithInputParameter} whose embedded input is itself a {@link ComboParameter}: a main
 * combo selects an {@link EnumType} option, and a second combo (of {@link EmbeddedType}) is shown
 * only while the selected option is one of the input triggers. The displayed parameter name is the
 * embedded combo's name (see
 * {@link io.github.mzmine.parameters.parametertypes.EmbeddedParameter}).
 */
public class ComboWithComboInputParameter<EnumType extends UniqueIdSupplier, EmbeddedType> extends
    ComboWithInputParameter<EnumType, ComboWithComboInputValue<EnumType, EmbeddedType>, ComboParameter<EmbeddedType>> {

  /**
   * @param embeddedParameter the embedded combo, its name is the displayed parameter name
   * @param values            the options of the main combo
   * @param inputTriggers     the options that show the embedded combo
   * @param defaultValue      the default selection of both combos
   */
  public ComboWithComboInputParameter(@NotNull ComboParameter<EmbeddedType> embeddedParameter,
      EnumType @NotNull [] values, @NotNull Collection<EnumType> inputTriggers,
      @NotNull ComboWithComboInputValue<EnumType, EmbeddedType> defaultValue) {
    super(embeddedParameter, values, inputTriggers, defaultValue);
  }

  /**
   * @param embeddedParameter the embedded combo, its name is the displayed parameter name
   * @param values            the options of the main combo
   * @param inputTriggers     the options that show the embedded combo
   * @param defaultValue      the default selection of both combos
   */
  public ComboWithComboInputParameter(@NotNull ComboParameter<EmbeddedType> embeddedParameter,
      @NotNull ObservableList<EnumType> values, @NotNull Collection<EnumType> inputTriggers,
      @NotNull ComboWithComboInputValue<EnumType, EmbeddedType> defaultValue) {
    super(embeddedParameter, values, inputTriggers, defaultValue);
  }

  /**
   * @param option            the selected option of the main combo
   * @param embeddedParameter the embedded combo that provides the embedded value
   * @return the value of both combos
   */
  @Override
  public @NotNull ComboWithComboInputValue<EnumType, EmbeddedType> createValue(
      @NotNull EnumType option, @NotNull ComboParameter<EmbeddedType> embeddedParameter) {
    return new ComboWithComboInputValue<>(option, embeddedParameter.getValue());
  }

  /**
   * @return a deep copy with a cloned embedded combo and the current value
   */
  @Override
  public @NotNull ComboWithComboInputParameter<EnumType, EmbeddedType> cloneParameter() {
    final ComboParameter<EmbeddedType> embeddedClone = embeddedParameter.cloneParameter();
    final ComboWithComboInputValue<EnumType, EmbeddedType> clonedValue = new ComboWithComboInputValue<>(
        value.getSelectedOption(), value.getEmbeddedValue());
    final ComboWithComboInputParameter<EnumType, EmbeddedType> clone = new ComboWithComboInputParameter<>(
        embeddedClone, choices, inputTriggers, clonedValue);
    clone.setValue(clonedValue);
    return clone;
  }
}
