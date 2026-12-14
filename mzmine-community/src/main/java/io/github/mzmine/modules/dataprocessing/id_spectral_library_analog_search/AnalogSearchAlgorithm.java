package io.github.mzmine.modules.dataprocessing.id_spectral_library_analog_search;

import io.github.mzmine.modules.MZmineModule;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralNetworkingOptions;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasDatabaseSelectionParameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnum;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The similarity algorithms of the analog spectral library search: the spectral networking
 * similarities, under their names and stable ids, so batches saved with
 * {@link SpectralNetworkingOptions} load unchanged. All search the imported spectral libraries.
 * Modified cosine and the cosine without precursor add the mzatlas databases (mzmine pro), which
 * they search with the mzatlas analog search and the GC-EI similarity search. A separate enum from
 * {@link SpectralNetworkingOptions} so molecular networking keeps its parameters without
 * databases.
 */
public enum AnalogSearchAlgorithm implements ModuleOptionsEnum<MZmineModule> {

  MODIFIED_COSINE, MS2_DEEPSCORE, COSINE_NO_PRECURSOR, DREAMS;

  /**
   * @return the spectral networking similarity that searches the imported spectral libraries
   */
  public @NotNull SpectralNetworkingOptions networkingOption() {
    return switch (this) {
      case MODIFIED_COSINE -> SpectralNetworkingOptions.MODIFIED_COSINE;
      case MS2_DEEPSCORE -> SpectralNetworkingOptions.MS2_DEEPSCORE;
      case COSINE_NO_PRECURSOR -> SpectralNetworkingOptions.COSINE_NO_PRECURSOR;
      case DREAMS -> SpectralNetworkingOptions.DREAMS;
    };
  }

  /**
   * @return true if this algorithm can search mzatlas databases (mzmine pro)
   */
  public boolean supportsMzatlas() {
    return switch (this) {
      case MODIFIED_COSINE, COSINE_NO_PRECURSOR -> true;
      // decision: mzatlas has no ML embedding search yet
      case MS2_DEEPSCORE, DREAMS -> false;
    };
  }

  /**
   * The mzatlas databases to search.
   *
   * @param algorithmParameters the parameters of this algorithm, from
   *                            {@link #getModuleParameters()}
   * @return the selected databases, or {@code null} if this algorithm does not search mzatlas or
   * the databases are off
   */
  public @Nullable MzatlasDatabaseSelectionParameter.Value selectedDatabases(
      @NotNull final ParameterSet algorithmParameters) {
    return switch (this) {
      case MODIFIED_COSINE ->
          algorithmParameters.getEmbeddedParameterValueIfSelectedOrElse(
              AnalogModifiedCosineParameters.databases, null);
      case COSINE_NO_PRECURSOR ->
          algorithmParameters.getEmbeddedParameterValueIfSelectedOrElse(
              AnalogNoPrecursorCosineParameters.databases, null);
      case MS2_DEEPSCORE, DREAMS -> null;
    };
  }

  @Override
  public String getStableId() {
    // the networking ids keep batches saved with SpectralNetworkingOptions loadable
    return networkingOption().getStableId();
  }

  @Override
  public Class<? extends MZmineModule> getModuleClass() {
    return networkingOption().getModuleClass();
  }

  @Override
  public ParameterSet getModuleParameters() {
    return switch (this) {
      case MODIFIED_COSINE -> new AnalogModifiedCosineParameters().cloneParameterSet();
      case COSINE_NO_PRECURSOR -> new AnalogNoPrecursorCosineParameters().cloneParameterSet();
      case MS2_DEEPSCORE, DREAMS -> networkingOption().getModuleParameters();
    };
  }

  @Override
  public @NotNull String toString() {
    return networkingOption().toString();
  }
}
