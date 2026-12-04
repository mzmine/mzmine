package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

import io.github.mzmine.parameters.parametertypes.combowithinput.ComboWithComboInputValue;
import io.github.mzmine.parameters.parametertypes.combowithinput.ComboWithInputValue;
import org.jetbrains.annotations.NotNull;

/**
 * @param mode selected rescue preset
 * @param customQ1 flank requirement retained for Custom
 * @param customRt minimum Pearson correlation retained for Custom
 */
public record FragmentRescue(@NotNull FragmentRescueMode mode, @NotNull RescueQ1Shape customQ1,
                             @NotNull RescueRtFloor customRt) implements
    ComboWithInputValue<FragmentRescueMode, ComboWithComboInputValue<RescueQ1Shape, RescueRtFloor>> {

  public static final FragmentRescue OFF = new FragmentRescue(FragmentRescueMode.OFF,
      RescueQ1Shape.MILD, RescueRtFloor.STRICT);

  @Override
  public @NotNull FragmentRescueMode getSelectedOption() {
    return mode;
  }

  @Override
  public @NotNull ComboWithComboInputValue<RescueQ1Shape, RescueRtFloor> getEmbeddedValue() {
    return new ComboWithComboInputValue<>(customQ1, customRt);
  }
}
