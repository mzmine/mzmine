package io.github.mzmine.util.scans.similarity.impl.mzatlas;

import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.ComboParameter;
import io.github.mzmine.parameters.parametertypes.DoubleParameter;
import java.text.DecimalFormat;

/**
 * Parameters of {@link MzatlasGcEiSpectralSimilarity}, the mzatlas GC-EI identity score.
 */
public class MzatlasGcEiSpectralSimilarityParameters extends SimpleParameterSet {

  /**
   * The default minimum similarity, as for MS2 identity.
   */
  public static final double DEFAULT_MIN_SIMILARITY = 0.7;

  // decision: no AUTO choice here. Callers that see the data, e.g., the spectral library search,
  // resolve GcEiMassResolution.AUTO and pass the result.
  public static final ComboParameter<GcEiMassResolution> resolution = new ComboParameter<>(
      "Mass resolution", """
      Nominal mass sums both spectra to integer m/z and scores by the composite of the cosine and \
      the agreement of neighboring signal ratios, as NIST MS Search does for nominal-mass libraries \
      such as NIST EI. High resolution matches signals within the fragment m/z tolerance and scores \
      by the cosine; use it only when the data and every library are high resolution.""",
      new GcEiMassResolution[]{GcEiMassResolution.NOMINAL, GcEiMassResolution.HIGH_RESOLUTION},
      GcEiMassResolution.NOMINAL);

  public static final DoubleParameter minSimilarity = new DoubleParameter(
      "Minimum similarity", """
      Minimum similarity (0-1) of a reported match. The similarity is the identity match factor: \
      at nominal mass the composite of the cosine and the agreement of neighboring signal ratios, \
      at high resolution the squared cosine.""", new DecimalFormat("0.00"),
      DEFAULT_MIN_SIMILARITY, 0d, 1d);

  public MzatlasGcEiSpectralSimilarityParameters() {
    super(resolution, minSimilarity);
  }
}
