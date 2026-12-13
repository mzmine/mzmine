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
 * The identity search algorithms of the spectral library search. Each names the data kind of the
 * queries, GC-EI or MS2, or detects it per query scan (Auto). Analog and similarity searches belong
 * to the analog search module.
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

  /** The data kind this algorithm searches, or {@code null} to decide per query scan. */
  public @Nullable DataKind dataKind() {
    return switch (this) {
      case AUTO_IDENTITY -> null;
      case GC_EI_COSINE_IDENTITY -> DataKind.GC_EI;
      case MS2_COSINE_IDENTITY -> DataKind.MS2;
    };
  }

  /**
   * The data kind of one query scan: the algorithm's, or for {@link #AUTO_IDENTITY} GC-EI for EI
   * pseudo-spectra and MS1 scans and MS2 for fragment scans.
   */
  public @NotNull DataKind dataKindOf(boolean gcEiPseudoSpectrum, int msLevel) {
    final DataKind fixed = dataKind();
    if (fixed != null) {
      return fixed;
    }
    return gcEiPseudoSpectrum || msLevel <= 1 ? DataKind.GC_EI : DataKind.MS2;
  }

  /**
   * True when the algorithm can search GC-EI queries, the only ones that use retention index
   * evidence.
   */
  public boolean supportsRiFilter() {
    return dataKind() != DataKind.MS2;
  }

  /**
   * The signal filter of {@code kind} queries. Auto identity uses the default of each data kind:
   * GC-EI without, MS2 with the residual precursor removal. The other algorithms search one kind
   * and return theirs for either.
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
   * The custom m/z tolerance of the precursor and the fragment signals, the same for every
   * algorithm.
   *
   * @param parameters the parameters of this algorithm
   * @return the custom tolerance, or {@code null} for Auto: the tolerances of the data
   */
  public @Nullable MZTolerance mzTolerance(@NotNull ParameterSet parameters) {
    final MZToleranceOrAuto value = parameters.getValue(MzatlasCosineParameters.mzTolerance);
    return value.isAuto() ? null : value.tolerance();
  }

  /**
   * The thresholds every hit must pass, one pair in every algorithm and for both data kinds: the
   * minimum matched signals and similarity, the cosine for MS2 and the match factor for GC-EI.
   *
   * @param parameters the parameters of any algorithm; all share
   *                   {@link MzatlasCosineParameters#minMatchedSignals} and
   *                   {@link MzatlasCosineParameters#minSimilarity}
   * @return the thresholds
   */
  public static @NotNull MzatlasMatchThreshold matchThreshold(@NotNull ParameterSet parameters) {
    return new MzatlasMatchThreshold(parameters.getValue(MzatlasCosineParameters.minMatchedSignals),
        parameters.getValue(MzatlasCosineParameters.minSimilarity).threshold());
  }

  /** The GC-EI resolution setting; Auto detects it from the data. */
  public @NotNull GcEiMassResolution gcEiResolution(@NotNull ParameterSet parameters) {
    return this == GC_EI_COSINE_IDENTITY ? parameters.getValue(
        MzatlasGcEiCosineParameters.resolution) : GcEiMassResolution.DETECT;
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
    // The options are not standalone modules; the parameters come from getModuleParameters() below.
    // The enclosing module class is returned only to satisfy the interface contract.
    return UnifiedSpectralLibrarySearchModule.class;
  }

  @Override
  public ParameterSet getModuleParameters() {
    // A fresh clone per option keeps their values independent of each other and of the shared
    // static parameters.
    return switch (this) {
      case AUTO_IDENTITY -> new MzatlasAutoIdentityParameters().cloneParameterSet();
      case GC_EI_COSINE_IDENTITY -> new MzatlasGcEiCosineParameters().cloneParameterSet();
      case MS2_COSINE_IDENTITY -> new MzatlasCosineParameters().cloneParameterSet();
    };
  }
}
