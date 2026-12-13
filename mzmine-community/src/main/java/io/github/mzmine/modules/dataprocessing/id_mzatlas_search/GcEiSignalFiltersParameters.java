package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SignalFiltersParameters;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralSignalFilter;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.IntegerParameter;
import io.github.mzmine.parameters.parametertypes.PercentParameter;
import org.jetbrains.annotations.NotNull;

/**
 * The signal filters of GC-EI queries: {@link SignalFiltersParameters} without the residual
 * precursor removal, as GC-EI spectra have no precursor m/z. The parameters carry the names of
 * those in {@link SignalFiltersParameters}, and {@link #createFilter()} makes a
 * {@link SpectralSignalFilter} with the precursor removal off.
 */
public class GcEiSignalFiltersParameters extends SimpleParameterSet {

  /**
   * The GC-EI default: the intensity filter and crop of {@link SignalFiltersParameters}, no
   * precursor removal. Auto identity uses it for its GC-EI queries.
   */
  public static final SpectralSignalFilter GC_EI_SIGNAL_FILTER = SpectralSignalFilter.DEFAULT_NO_PRECURSOR;

  public static final IntegerParameter cropToMaxSignals = new IntegerParameter(
      SignalFiltersParameters.cropToMaxSignals.getName(),
      SignalFiltersParameters.cropToMaxSignals.getDescription(),
      GC_EI_SIGNAL_FILTER.cropToMaxSignals(), 2, null);

  public static final IntegerParameter signalThresholdIntensityFilter = new IntegerParameter(
      SignalFiltersParameters.signalThresholdIntensityFilter.getName(),
      SignalFiltersParameters.signalThresholdIntensityFilter.getDescription(),
      GC_EI_SIGNAL_FILTER.signalThresholdForTargetIntensityPercent(), 0, null);

  public static final PercentParameter intensityPercentFilter = new PercentParameter(
      SignalFiltersParameters.intensityPercentFilter.getName(),
      SignalFiltersParameters.intensityPercentFilter.getDescription(),
      GC_EI_SIGNAL_FILTER.targetIntensityPercentage(), 0.1, 1d);

  public GcEiSignalFiltersParameters() {
    super(cropToMaxSignals, signalThresholdIntensityFilter, intensityPercentFilter);
  }

  /**
   * @return a copy of the parameters set to {@link #GC_EI_SIGNAL_FILTER}
   */
  public static @NotNull GcEiSignalFiltersParameters createDefault() {
    return ((GcEiSignalFiltersParameters) new GcEiSignalFiltersParameters().cloneParameterSet()).setValue(
        GC_EI_SIGNAL_FILTER);
  }

  /**
   * @return the signal filter of these values, with the precursor removal off
   */
  public @NotNull SpectralSignalFilter createFilter() {
    return new SpectralSignalFilter(getValue(cropToMaxSignals),
        getValue(signalThresholdIntensityFilter), getValue(intensityPercentFilter));
  }

  /**
   * Sets the values of a signal filter; its precursor removal is ignored.
   *
   * @param filter the signal filter
   * @return these parameters
   */
  public @NotNull GcEiSignalFiltersParameters setValue(@NotNull final SpectralSignalFilter filter) {
    setParameter(cropToMaxSignals, filter.cropToMaxSignals());
    setParameter(signalThresholdIntensityFilter, filter.signalThresholdForTargetIntensityPercent());
    setParameter(intensityPercentFilter, filter.targetIntensityPercentage());
    return this;
  }
}
