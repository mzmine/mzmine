/*
 * Copyright (c) 2004-2026 The mzmine Development Team
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 */

package io.github.mzmine.modules.dataprocessing.filter_diams2.rt_corr;

import io.github.mzmine.datamodel.MassSpectrum;
import io.github.mzmine.datamodel.PseudoSpectrum;
import io.github.mzmine.datamodel.PseudoSpectrumType;
import io.github.mzmine.datamodel.features.Feature;
import io.github.mzmine.datamodel.impl.DDAMsMsInfoImpl;
import io.github.mzmine.datamodel.impl.SimpleMassSpectrum;
import io.github.mzmine.datamodel.impl.SimplePseudoSpectrum;
import io.github.mzmine.datamodel.msms.ActivationMethod;
import io.github.mzmine.modules.io.import_rawdata_all.spectral_processor.SimpleSpectralArrays;
import io.github.mzmine.util.DataPointUtils;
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
   * @param msLevel selected MS level
   * @param minPearson RT Pearson cutoff applied to these fragments
   * @return the correlated spectrum, or null for an empty window
   */
  @Nullable PseudoSpectrum spectrum(final @NotNull Feature feature,
      final @NotNull ActivationMethod activation, final int msLevel, final double minPearson) {
    if (mzs.isEmpty()) {
      return null;
    }
    final var info = new DDAMsMsInfoImpl(feature.getMZ(), feature.getCharge(),
        energyCount == 0 ? null : (float) (energySum / energyCount), null, null, 2, activation, null);
    return new SimplePseudoSpectrum(feature.getRawDataFile(), msLevel, feature.getRT(), info,
        mzs.toDoubleArray(), intensities.toDoubleArray(), feature.getRepresentativeScan().getPolarity(),
        String.format("Pseudo MS2 (R >= %.2f)", minPearson), PseudoSpectrumType.LC_DIA);
  }

  /**
   * Candidates that are only needed for their m/z, kept in heap instead of the memory-mapped
   * storage of the raw data file.
   *
   * @return the fragments sorted by m/z, or null for an empty window
   */
  @Nullable MassSpectrum candidates() {
    if (mzs.isEmpty()) {
      return null;
    }
    final SimpleSpectralArrays sorted = DataPointUtils.ensureSortingMzAscendingDefault(
        new SimpleSpectralArrays(mzs.toDoubleArray(), intensities.toDoubleArray()));
    return new SimpleMassSpectrum(sorted.mzs(), sorted.intensities());
  }
}
