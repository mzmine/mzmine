package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrParameters;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterUtils;
import java.util.Map;
import org.apache.commons.lang3.ArrayUtils;
import org.jetbrains.annotations.NotNull;

/** RT pre-grouping for sliding Q1 has an additional fragment rescue option. */
public final class SlidingRtPregroupingParameters extends DiaMs2RtCorrParameters {

  public static final FragmentRescueParameter fragmentRescue = new FragmentRescueParameter();

  public SlidingRtPregroupingParameters() {
    parameters = ArrayUtils.add(parameters, fragmentRescue);
  }

  /**
   * Sets every parameter, add new parameters here so all callers set them.
   *
   * @param rtParameters   the RT correlation parameters, create them with
   *                       {@link DiaMs2RtCorrParameters#create}
   * @param fragmentRescue the fragment rescue of sliding windows
   * @return parameters with all values set
   */
  public static @NotNull SlidingRtPregroupingParameters create(
      @NotNull final DiaMs2RtCorrParameters rtParameters,
      @NotNull final FragmentRescue fragmentRescue) {
    final SlidingRtPregroupingParameters params = (SlidingRtPregroupingParameters) new SlidingRtPregroupingParameters().cloneParameterSet();
    ParameterUtils.copyParameters(rtParameters, params);
    params.setParameter(SlidingRtPregroupingParameters.fragmentRescue, fragmentRescue);
    return params;
  }

  /** {@inheritDoc} */
  @Override
  public void handleLoadedParameters(final @NotNull Map<String, Parameter<?>> loaded,
      final int version) {
    super.handleLoadedParameters(loaded, version);
    if (!loaded.containsKey(fragmentRescue.getName())) {
      setParameter(fragmentRescue, FragmentRescue.OFF);
    }
  }
}
