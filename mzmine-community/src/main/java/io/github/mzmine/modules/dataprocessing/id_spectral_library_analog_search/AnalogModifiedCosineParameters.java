package io.github.mzmine.modules.dataprocessing.id_spectral_library_analog_search;

import io.github.mzmine.modules.dataprocessing.group_spectral_networking.modified_cosine.ModifiedCosineSpectralNetworkingParameters;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasDatabaseSelectionParameter;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import java.util.Map;
import org.jetbrains.annotations.NotNull;

/**
 * The modified cosine of the analog spectral library search: the networking parameters, which
 * search the imported libraries, and the mzatlas databases (mzmine pro), searched by the mzatlas
 * analog search (modified cosine within the precursor window) with the same thresholds. A separate
 * class so molecular networking keeps its parameters without databases.
 */
public class AnalogModifiedCosineParameters extends ModifiedCosineSpectralNetworkingParameters {

  /**
   * The mzatlas MS2 databases (mzmine pro); off searches the imported libraries only.
   */
  public static final OptionalParameter<MzatlasDatabaseSelectionParameter> databases = new OptionalParameter<>(
      new MzatlasDatabaseSelectionParameter(), true);

  public AnalogModifiedCosineParameters() {
    super(AnalogSpectralLibrarySearchParameters.ONLINE_HELP_URL, databases);
  }

  /**
   * Batches saved before the mzatlas databases keep searching the imported libraries only.
   *
   * @param loadedParams  the parameters found in the loaded batch, by name
   * @param loadedVersion the version of the loaded parameters
   */
  @Override
  public void handleLoadedParameters(@NotNull final Map<String, Parameter<?>> loadedParams,
      final int loadedVersion) {
    super.handleLoadedParameters(loadedParams, loadedVersion);
    if (!loadedParams.containsKey(databases.getName())) {
      setParameter(databases, false);
    }
  }
}
