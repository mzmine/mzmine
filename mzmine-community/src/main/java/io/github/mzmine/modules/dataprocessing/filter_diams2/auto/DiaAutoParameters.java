package io.github.mzmine.modules.dataprocessing.filter_diams2.auto;

import io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr.DiaMs2RtCorrParameters;
import io.github.mzmine.parameters.impl.IonMobilitySupport;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.DoubleParameter;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.MZToleranceParameter;
import org.jetbrains.annotations.NotNull;

/**
 * Parameters of the auto option. The correlation parameters are set per selected algorithm, see
 * {@link DiaAutoModule}. The parameters are the same as in {@link DiaMs2RtCorrParameters}.
 */
public class DiaAutoParameters extends SimpleParameterSet {

  public static final DoubleParameter minMs1Intensity = DiaMs2RtCorrParameters.minMs1Intensity;
  public static final DoubleParameter minMs2Intensity = DiaMs2RtCorrParameters.minMs2Intensity;
  public static final MZToleranceParameter ms2ScanToScanAccuracy = DiaMs2RtCorrParameters.ms2ScanToScanAccuracy;

  public DiaAutoParameters() {
    super(minMs1Intensity, minMs2Intensity, ms2ScanToScanAccuracy);
  }

  /**
   * Sets every parameter, add new parameters here so all callers set them.
   *
   * @param minMs1Intensity       minimum MS1 feature intensity
   * @param minMs2Intensity       minimum fragment intensity
   * @param ms2ScanToScanAccuracy scan to scan m/z tolerance
   * @return parameters with all values set
   */
  public static @NotNull DiaAutoParameters create(final double minMs1Intensity,
      final double minMs2Intensity, @NotNull final MZTolerance ms2ScanToScanAccuracy) {
    final DiaAutoParameters params = (DiaAutoParameters) new DiaAutoParameters().cloneParameterSet();
    params.setParameter(DiaAutoParameters.minMs1Intensity, minMs1Intensity);
    params.setParameter(DiaAutoParameters.minMs2Intensity, minMs2Intensity);
    params.setParameter(DiaAutoParameters.ms2ScanToScanAccuracy, ms2ScanToScanAccuracy);
    return params;
  }

  @Override
  public @NotNull IonMobilitySupport getIonMobilitySupport() {
    return IonMobilitySupport.SUPPORTED;
  }
}
