package io.github.mzmine.modules.tools.batchwizard.subparameters.custom_parameters;

import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaCorrelationModule;
import io.github.mzmine.modules.dataprocessing.filter_diams2.auto.DiaAutoModule;
import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrModule;
import io.github.mzmine.modules.tools.batchwizard.subparameters.WizardDiaRtCorrelationParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnum;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.jetbrains.annotations.NotNull;

/**
 * DIA pseudo MS2 algorithm of the DIA wizard workflows. Auto and ZT Scan both use the auto option
 * of the DIA pseudo MS2 builder, which sets the correlation parameters per file.
 */
public enum WizardDiaPseudoMs2Options implements ModuleOptionsEnum<DiaCorrelationModule> {
  AUTO, ZT_SCAN, RT_CORRELATION;

  /**
   * @return all options with their description, one per line
   */
  public static @NotNull String getDescriptions() {
    return Arrays.stream(values()).map(v -> "- " + v + ": " + v.getDescription())
        .collect(Collectors.joining("\n"));
  }

  @Override
  public Class<? extends DiaCorrelationModule> getModuleClass() {
    return switch (this) {
      case AUTO, ZT_SCAN -> DiaAutoModule.class;
      case RT_CORRELATION -> DiaMs2RtCorrModule.class;
    };
  }

  @Override
  public String getStableId() {
    return switch (this) {
      case AUTO -> "auto";
      case ZT_SCAN -> "zt_scan";
      case RT_CORRELATION -> "rt_corr";
    };
  }

  /**
   * @return the wizard parameters of this option, auto options have none
   */
  @Override
  public ParameterSet getModuleParameters() {
    return switch (this) {
      case AUTO, ZT_SCAN -> new SimpleParameterSet();
      case RT_CORRELATION -> new WizardDiaRtCorrelationParameters().cloneParameterSet();
    };
  }

  /**
   * @return user-facing description of this option
   */
  public @NotNull String getDescription() {
    return switch (this) {
      case AUTO ->
          "Selects the algorithm and its correlation parameters per file, e.g., sliding m/z window for SCIEX ZT Scan (requires mzmine pro) or RT correlation.";
      case ZT_SCAN ->
          "SCIEX ZT Scan DIA with sliding quadrupole windows, same as Auto. Uses the sliding m/z window if mzmine pro is available, otherwise RT correlation.";
      case RT_CORRELATION -> "RT correlation of MS1 and MS2 ion shapes with these parameters.";
    };
  }

  @Override
  public String toString() {
    return switch (this) {
      case AUTO -> "Auto";
      case ZT_SCAN -> "ZT Scan";
      case RT_CORRELATION -> "RT correlation";
    };
  }
}
