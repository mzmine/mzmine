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

package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import io.github.mzmine.parameters.parametertypes.ComboParameter;
import io.github.mzmine.parameters.parametertypes.combowithinput.ComboWithComboInputParameter;
import io.github.mzmine.parameters.parametertypes.combowithinput.ComboWithInputParameter;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.w3c.dom.Element;

/** Preset selector with two inline choices when Custom is selected. */
public final class FragmentRescueParameter extends ComboWithInputParameter<FragmentRescueMode,
    FragmentRescue, ComboWithComboInputParameter<RescueQ1Shape, RescueRtFloor>> {

  public FragmentRescueParameter() {
    this(FragmentRescue.OFF);
  }

  private FragmentRescueParameter(final @NotNull FragmentRescue initial) {
    super(new ComboWithComboInputParameter<>(new ComboParameter<>("Fragment rescue",
            "With RT pre-grouping, rescue fragments below the normal Pearson cutoff using a stronger Q1 shape. "
                + "Lipidomics uses 4/2 and r ≥ −0.4. Metabolomics uses 4/2 and r ≥ 0. "
                + "Custom sets the Q1 flank lengths and RT floor independently.",
            RescueRtFloor.values(), initial.customRt()), RescueQ1Shape.values(),
            List.of(RescueQ1Shape.values()), initial.getEmbeddedValue()),
        FragmentRescueMode.values(), FragmentRescueMode.CUSTOM, initial);
  }

  @Override
  public @NotNull FragmentRescue createValue(final @NotNull FragmentRescueMode option,
      final @NotNull ComboWithComboInputParameter<RescueQ1Shape, RescueRtFloor> input) {
    final var custom = input.getValue();
    return new FragmentRescue(option, custom.selectedOption(), custom.embeddedValue());
  }

  @Override
  public @NotNull FragmentRescueParameter cloneParameter() {
    return new FragmentRescueParameter(getValue());
  }

  @Override
  public void saveValueToXML(final @NotNull MZmineProject project, final @NotNull Element element) {
    // The inner combo already uses the selected attribute for Q1.
    embeddedParameter.saveValueToXML(project, element);
    element.setAttribute("mode", value.mode().getUniqueID());
  }

  @Override
  public void loadValueFromXML(final @NotNull MZmineProject project,
      final @NotNull Element element) {
    embeddedParameter.loadValueFromXML(project, element);
    final FragmentRescueMode mode = UniqueIdSupplier.parseOrElse(element.getAttribute("mode"),
        FragmentRescueMode.values(), FragmentRescueMode.OFF);
    setValue(createValue(mode, embeddedParameter));
  }
}
