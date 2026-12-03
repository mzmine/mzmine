package io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr;

import io.github.mzmine.datamodel.PseudoSpectrum;
import io.github.mzmine.datamodel.PseudoSpectrumType;
import io.github.mzmine.datamodel.features.Feature;
import io.github.mzmine.datamodel.impl.DDAMsMsInfoImpl;
import io.github.mzmine.datamodel.impl.SimplePseudoSpectrum;
import io.github.mzmine.datamodel.msms.ActivationMethod;
import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import java.util.OptionalDouble;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Fragments passing one RT cutoff in one isolation window. */
final class CorrelatedFragments {

  private final DoubleArrayList mzs = new DoubleArrayList();
  private final DoubleArrayList intensities = new DoubleArrayList();
  private double energySum;
  private int energyCount;

  /**
   * @param mz fragment center m/z
   * @param intensity maximum intensity in the correlated interval
   * @param energy mean activation energy of the contributing scans
   */
  void add(final double mz, final double intensity, final @NotNull OptionalDouble energy) {
    mzs.add(mz);
    intensities.add(intensity);
    if (energy.isPresent()) {
      energySum += energy.getAsDouble();
      energyCount++;
    }
  }

  /**
   * @param feature precursor feature
   * @param activation activation method of the isolation window
   * @param level selected MS level
   * @param cutoff RT Pearson cutoff applied to these fragments
   * @return the correlated spectrum, or null for an empty window
   */
  @Nullable PseudoSpectrum spectrum(final @NotNull Feature feature,
      final @NotNull ActivationMethod activation, final int level, final double cutoff) {
    if (mzs.isEmpty()) {
      return null;
    }
    final var info = new DDAMsMsInfoImpl(feature.getMZ(), feature.getCharge(),
        energyCount == 0 ? null : (float) (energySum / energyCount), null, null, 2, activation, null);
    return new SimplePseudoSpectrum(feature.getRawDataFile(), level, feature.getRT(), info,
        mzs.toDoubleArray(), intensities.toDoubleArray(), feature.getRepresentativeScan().getPolarity(),
        String.format("Pseudo MS2 (R >= %.2f)", cutoff), PseudoSpectrumType.LC_DIA);
  }
}
