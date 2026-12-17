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

package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import io.github.mzmine.modules.MZmineModule;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralSignalFilter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.combowithinput.MZToleranceOrAuto;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnum;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.GcEiMassResolution;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Identity search algorithms of the spectral library search. Each searches GC-EI or MS2 queries, or
 * decides per query scan (Auto). Analog searches are done in the analog search module.
 */
public enum MzatlasMatchingAlgorithm implements ModuleOptionsEnum<MZmineModule> {

  AUTO_IDENTITY, GC_EI_COSINE_IDENTITY, MS2_COSINE_IDENTITY;

  /** The kind of query spectra. */
  public enum DataKind {
    /** EI spectra without a precursor m/z (GC-EI pseudo-spectra). */
    GC_EI,
    /** Fragment spectra with the row's precursor m/z. */
    MS2
  }

  /**
   * Returns the data kind this algorithm searches.
   *
   * @return the data kind, or {@code null} to decide per query scan
   */
  public @Nullable DataKind dataKind() {
    return switch (this) {
      case AUTO_IDENTITY -> null;
      case GC_EI_COSINE_IDENTITY -> DataKind.GC_EI;
      case MS2_COSINE_IDENTITY -> DataKind.MS2;
    };
  }

  /**
   * Returns the data kind of a query scan. {@link #AUTO_IDENTITY} uses GC-EI for EI pseudo-spectra
   * and MS1 scans, and MS2 for fragment scans.
   *
   * @param gcEiPseudoSpectrum whether the scan is a GC-EI pseudo-spectrum
   * @param msLevel            the MS level of the scan
   * @return the data kind
   */
  public @NotNull DataKind dataKindOf(boolean gcEiPseudoSpectrum, int msLevel) {
    final DataKind fixed = dataKind();
    if (fixed != null) {
      return fixed;
    }
    return gcEiPseudoSpectrum || msLevel <= 1 ? DataKind.GC_EI : DataKind.MS2;
  }

  /**
   * Checks if this algorithm can search GC-EI queries. Only GC-EI queries use the retention index.
   *
   * @return true if the retention index can be used
   */
  public boolean supportsRiFilter() {
    return dataKind() != DataKind.MS2;
  }

  /**
   * Returns the signal filter of the query spectra. Auto identity uses the default filter of each
   * data kind. The other algorithms return their own filter for both kinds.
   *
   * @param kind       the data kind of the queries
   * @param parameters the parameters of this algorithm
   * @return the query signal filter
   */
  public @NotNull SpectralSignalFilter signalFilter(@NotNull DataKind kind,
      @NotNull ParameterSet parameters) {
    return switch (this) {
      case AUTO_IDENTITY -> switch (kind) {
        case GC_EI -> GcEiSignalFiltersParameters.GC_EI_SIGNAL_FILTER;
        case MS2 -> MzatlasCosineParameters.MS2_SIGNAL_FILTER;
      };
      case GC_EI_COSINE_IDENTITY ->
          parameters.getValue(MzatlasGcEiCosineParameters.signalFilters).createFilter();
      case MS2_COSINE_IDENTITY ->
          parameters.getValue(MzatlasCosineParameters.signalFilters).createFilter();
    };
  }

  /**
   * Returns the custom m/z tolerance of the precursor and the fragment signals.
   *
   * @param parameters the parameters of this algorithm
   * @return the custom tolerance, or {@code null} for Auto to use the default tolerances
   */
  public @Nullable MZTolerance mzTolerance(@NotNull ParameterSet parameters) {
    final MZToleranceOrAuto value = parameters.getValue(MzatlasCosineParameters.mzTolerance);
    return value.isAuto() ? null : value.tolerance();
  }

  /**
   * Returns the minimum matched signals and minimum similarity that every match must reach.
   *
   * @param parameters the parameters of any algorithm
   * @return the thresholds
   */
  public static @NotNull MzatlasMatchThreshold matchThreshold(@NotNull ParameterSet parameters) {
    return new MzatlasMatchThreshold(parameters.getValue(MzatlasCosineParameters.minMatchedSignals),
        parameters.getValue(MzatlasCosineParameters.minSimilarity).threshold());
  }

  /**
   * Returns the GC-EI resolution. Only GC-EI cosine identity has this parameter, the other
   * algorithms use {@link GcEiMassResolution#AUTO}.
   *
   * @param parameters the parameters of this algorithm
   * @return the GC-EI resolution
   */
  public @NotNull GcEiMassResolution gcEiResolution(@NotNull ParameterSet parameters) {
    return this == GC_EI_COSINE_IDENTITY ? parameters.getValue(
        MzatlasGcEiCosineParameters.resolution) : GcEiMassResolution.AUTO;
  }

  @Override
  public String getStableId() {
    return switch (this) {
      case AUTO_IDENTITY -> "Auto: Cosine identity";
      case GC_EI_COSINE_IDENTITY -> "GC-EI: Cosine identity";
      case MS2_COSINE_IDENTITY -> "MS2: Cosine identity";
    };
  }

  @Override
  public @NotNull String toString() {
    return getStableId();
  }

  @Override
  public Class<? extends MZmineModule> getModuleClass() {
    // the options are not modules; return the search module to satisfy the interface
    return UnifiedSpectralLibrarySearchModule.class;
  }

  @Override
  public ParameterSet getModuleParameters() {
    // clone, so the options do not share values with each other or the static parameters
    return switch (this) {
      case AUTO_IDENTITY -> new MzatlasAutoIdentityParameters().cloneParameterSet();
      case GC_EI_COSINE_IDENTITY -> new MzatlasGcEiCosineParameters().cloneParameterSet();
      case MS2_COSINE_IDENTITY -> new MzatlasCosineParameters().cloneParameterSet();
    };
  }
}
