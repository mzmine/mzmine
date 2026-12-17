package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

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
  public void saveValueToXML(final @NotNull Element element) {
    // The inner combo already uses the selected attribute for Q1.
    embeddedParameter.saveValueToXML(element);
    element.setAttribute("mode", value.mode().getUniqueID());
  }

  @Override
  public void loadValueFromXML(final @NotNull Element element) {
    embeddedParameter.loadValueFromXML(element);
    final FragmentRescueMode mode = UniqueIdSupplier.parseOrElse(element.getAttribute("mode"),
        FragmentRescueMode.values(), FragmentRescueMode.OFF);
    setValue(createValue(mode, embeddedParameter));
  }
}
