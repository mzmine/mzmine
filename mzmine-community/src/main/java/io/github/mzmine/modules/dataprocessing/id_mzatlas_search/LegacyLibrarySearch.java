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

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.modules.dataprocessing.filter_scan_merge_select.options.SpectraMergeSelectModuleOptions;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralSignalFilter;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasMatchingAlgorithm.DataKind;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.AdvancedSpectralLibrarySearchParameters;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.RowsSpectralMatchTask;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.SpectralLibrarySearchParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.combowithinput.MsLevelFilter;
import io.github.mzmine.parameters.parametertypes.submodules.ValueWithParameters;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RITolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance;
import io.github.mzmine.util.scans.ScanUtils;
import io.github.mzmine.util.scans.similarity.HandleUnmatchedSignalOptions;
import io.github.mzmine.util.scans.similarity.SpectralSimilarityFunctions;
import io.github.mzmine.util.scans.similarity.Weights;
import io.github.mzmine.util.scans.similarity.impl.cosine.WeightedCosineSpectralSimilarityParameters;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.GcEiMassResolution;
import io.github.mzmine.util.scans.similarity.impl.mzatlas.MzatlasGcEiSpectralSimilarityParameters;
import io.github.mzmine.util.spectraldb.entry.SpectralLibrary;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Searches imported spectral libraries with {@link RowsSpectralMatchTask}, using parameters created
 * from the {@link UnifiedSpectralLibrarySearchParameters}. Rows are split into groups by data kind
 * (GC-EI or MS2) and by the RI and CCS filters that apply to them. Each group is searched with its
 * own parameters:
 * <ul>
 *   <li>GC-EI: MS1 level with the mzatlas GC-EI identity function, so imported libraries score like
 *   mzatlas databases. MS2: weighted cosine with square-root intensity weights.</li>
 *   <li>The RI filter (window or required library RI) applies to GC-EI rows. Rows without RI are
 *   searched without it. RI ranking needs no filter, as the final sort by annotation quality
 *   scores the RI.</li>
 *   <li>Query spectra are filtered with the signal filter of their data kind.</li>
 *   <li>A custom m/z tolerance is used for precursor and fragments. Auto uses the defaults below.</li>
 *   <li>The RT filter keeps library spectra without RT. The CCS filter applies to rows with a CCS
 *   and removes library spectra without CCS.</li>
 * </ul>
 */
final class LegacyLibrarySearch {

  /** MS2 tolerances for imported libraries, same as in the mzmine batch wizard. */
  static final MZTolerance MS2_PRECURSOR_TOLERANCE = new MZTolerance(0.01, 25);
  static final MZTolerance MS2_FRAGMENT_TOLERANCE = new MZTolerance(0.01, 25);
  /** GC-EI fragment tolerances at nominal mass and at high resolution. */
  static final MZTolerance GC_EI_NOMINAL_TOLERANCE = new MZTolerance(0.5, 0);
  static final MZTolerance GC_EI_HIGH_RESOLUTION_TOLERANCE = new MZTolerance(0.01, 0);
  /** Number of library spectra checked to decide if a library is high resolution. */
  private static final int RESOLUTION_SAMPLE = 10_000;

  private LegacyLibrarySearch() {
  }

  /**
   * Rows that are searched with the same parameters.
   *
   * @param kind      the data kind of the rows' spectra
   * @param riFilter  whether matches are removed by RI
   * @param ccsFilter whether matches are removed by CCS
   */
  record Group(@NotNull DataKind kind, boolean riFilter, boolean ccsFilter) {

  }

  /**
   * One search of imported libraries.
   *
   * @param group        the data kind and filters of the rows
   * @param rows         the rows
   * @param parameters   the {@link SpectralLibrarySearchParameters}
   * @param signalFilter the filter of the query signals
   */
  record Search(@NotNull Group group, @NotNull List<FeatureListRow> rows,
                @NotNull ParameterSet parameters, @NotNull SpectralSignalFilter signalFilter) {

  }

  /**
   * Splits the rows into the searches of imported libraries.
   *
   * @param parameters the {@link UnifiedSpectralLibrarySearchParameters}
   * @param rows       the rows to search; rows without fragment scans are left out
   * @param libraries  the selected libraries, which decide the GC-EI resolution with the data
   * @return the searches, at most one per {@link Group}
   */
  static @NotNull List<Search> plan(@NotNull final ParameterSet parameters,
      @NotNull final List<FeatureListRow> rows, @NotNull final List<SpectralLibrary> libraries) {
    final MzatlasMatchingAlgorithm algorithm = parameters.getValue(
        UnifiedSpectralLibrarySearchParameters.algorithm);
    final MzatlasRiSettings ri =
        algorithm.supportsRiFilter() ? MzatlasRiSettings.fromParameters(parameters) : null;
    final boolean riRemoves = ri != null && ri.removesMatches();
    final boolean riRequired = ri != null && ri.requireLibraryValue();
    final boolean ccs = ccsTolerance(parameters) != null;

    final Map<Group, List<FeatureListRow>> groups = new LinkedHashMap<>();
    for (final FeatureListRow row : rows) {
      final List<Scan> scans = row.getAllFragmentScans();
      if (scans.isEmpty()) {
        continue;
      }
      final DataKind kind = dataKind(algorithm, scans);
      final Float rowRi = row.getAverageRI();
      // rows without RI pass the RI window, so they share the search and the GC-EI library index
      final boolean riFilter = riRemoves && kind == DataKind.GC_EI
          && (hasRi(rowRi) || (rowRi == null && !riRequired));
      final Group group = new Group(kind, riFilter, ccs && row.getAverageCCS() != null);
      groups.computeIfAbsent(group, _ -> new ArrayList<>()).add(row);
    }

    final ParameterSet algoParams = parameters.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchParameters.algorithm);
    // a custom tolerance replaces the precursor and the fragment defaults
    final MZTolerance custom = algorithm.mzTolerance(algoParams);
    // one resolution for all GC-EI rows, as their spectra come from the same data
    final List<FeatureListRow> gcEiRows = groups.entrySet().stream()
        .filter(e -> e.getKey().kind() == DataKind.GC_EI).flatMap(e -> e.getValue().stream())
        .toList();
    final GcEiMassResolution gcEiResolution = gcEiRows.isEmpty() ? GcEiMassResolution.NOMINAL
        : gcEiResolution(algorithm.gcEiResolution(algoParams), gcEiRows, libraries);
    final List<Search> searches = new ArrayList<>(groups.size());
    for (final Map.Entry<Group, List<FeatureListRow>> entry : groups.entrySet()) {
      final Group group = entry.getKey();
      final MZTolerance precursorTolerance = custom != null ? custom : MS2_PRECURSOR_TOLERANCE;
      final MZTolerance fragmentTolerance = custom != null ? custom
          : fragmentTolerance(group.kind(), gcEiResolution);
      searches.add(new Search(group, List.copyOf(entry.getValue()),
          parameters(parameters, group, precursorTolerance, fragmentTolerance, gcEiResolution),
          algorithm.signalFilter(group.kind(), algoParams)));
    }
    return searches;
  }

  /**
   * Returns the default fragment tolerance of a data kind and, for GC-EI, of the resolution.
   *
   * @param kind           the data kind
   * @param gcEiResolution {@link GcEiMassResolution#NOMINAL} or
   *                       {@link GcEiMassResolution#HIGH_RESOLUTION}
   * @return the fragment m/z tolerance
   */
  static @NotNull MZTolerance fragmentTolerance(@NotNull final DataKind kind,
      @NotNull final GcEiMassResolution gcEiResolution) {
    return switch (kind) {
      case MS2 -> MS2_FRAGMENT_TOLERANCE;
      case GC_EI -> gcEiResolution == GcEiMassResolution.HIGH_RESOLUTION
          ? GC_EI_HIGH_RESOLUTION_TOLERANCE : GC_EI_NOMINAL_TOLERANCE;
    };
  }

  /**
   * @param algorithm the matching algorithm
   * @param scans     the fragment scans of a row
   * @return GC-EI if the algorithm searches any of the scans as GC-EI, else MS2
   */
  static @NotNull DataKind dataKind(@NotNull final MzatlasMatchingAlgorithm algorithm,
      @NotNull final List<Scan> scans) {
    return scans.stream().anyMatch(
        scan -> algorithm.dataKindOf(ScanUtils.isGcEiScan(scan), scan.getMSLevel())
            == DataKind.GC_EI) ? DataKind.GC_EI : DataKind.MS2;
  }

  /**
   * Returns the resolution to match GC-EI spectra: high resolution only if the data (set or
   * detected) and all libraries are high resolution, else nominal mass.
   *
   * @param setting   the GC-EI resolution setting
   * @param gcEiRows  the GC-EI rows, only read for {@link GcEiMassResolution#AUTO}
   * @param libraries the selected libraries
   * @return {@link GcEiMassResolution#NOMINAL} or {@link GcEiMassResolution#HIGH_RESOLUTION}
   */
  static @NotNull GcEiMassResolution gcEiResolution(@NotNull final GcEiMassResolution setting,
      @NotNull final List<FeatureListRow> gcEiRows,
      @NotNull final List<SpectralLibrary> libraries) {
    final List<DataPoint[]> spectra = setting != GcEiMassResolution.AUTO ? List.of()
        : gcEiRows.stream().flatMap(row -> row.getAllFragmentScans().stream())
            .map(ScanUtils::extractDataPoints).toList();
    return setting.isHighResolution(spectra) && libraries.stream()
        .allMatch(LegacyLibrarySearch::highResolutionGcEiLibrary)
        ? GcEiMassResolution.HIGH_RESOLUTION : GcEiMassResolution.NOMINAL;
  }

  /**
   * Checks if the GC-EI spectra (without precursor m/z) of a library are high resolution, based on
   * the first {@value #RESOLUTION_SAMPLE} spectra.
   *
   * @param library a spectral library
   * @return true if high resolution or if the library has no GC-EI spectra
   */
  static boolean highResolutionGcEiLibrary(@NotNull final SpectralLibrary library) {
    final List<DataPoint[]> spectra = library.getEntries().stream()
        .filter(entry -> entry.getPrecursorMZ() == null).limit(RESOLUTION_SAMPLE)
        .map(SpectralLibraryEntry::getDataPoints).toList();
    return spectra.isEmpty() || GcEiMassResolution.looksHighResolution(spectra);
  }

  /**
   * Creates the {@link SpectralLibrarySearchParameters} for one group of rows.
   *
   * @param parameters        the {@link UnifiedSpectralLibrarySearchParameters}
   * @param group              the data kind and filters of the rows
   * @param precursorTolerance the precursor m/z tolerance, not used for GC-EI
   * @param fragmentTolerance  the fragment m/z tolerance
   * @param gcEiResolution     {@link GcEiMassResolution#NOMINAL} or
   *                           {@link GcEiMassResolution#HIGH_RESOLUTION}, not used for MS2
   * @return a new {@link SpectralLibrarySearchParameters}
   */
  static @NotNull ParameterSet parameters(@NotNull final ParameterSet parameters,
      @NotNull final Group group, @NotNull final MZTolerance precursorTolerance,
      @NotNull final MZTolerance fragmentTolerance,
      @NotNull final GcEiMassResolution gcEiResolution) {
    final ParameterSet algoParams = parameters.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchParameters.algorithm);
    final MzatlasMatchThreshold threshold = MzatlasMatchingAlgorithm.matchThreshold(algoParams);
    final boolean gcEi = group.kind() == DataKind.GC_EI;

    final ParameterSet legacy = new SpectralLibrarySearchParameters().cloneParameterSet();
    legacy.setParameter(SpectralLibrarySearchParameters.libraries,
        parameters.getValue(UnifiedSpectralLibrarySearchParameters.libraries));
    final ValueWithParameters<SpectraMergeSelectModuleOptions> merge = parameters.getParameter(
        UnifiedSpectralLibrarySearchParameters.spectraMergeSelect).getValueWithParameters();
    legacy.getParameter(SpectralLibrarySearchParameters.spectraMergeSelect)
        .setValue(merge.value(), merge.parameters());
    legacy.setParameter(SpectralLibrarySearchParameters.msLevelFilter,
        MsLevelFilter.of(gcEi ? 1 : 2));
    legacy.setParameter(SpectralLibrarySearchParameters.mzTolerancePrecursor, precursorTolerance);
    legacy.setParameter(SpectralLibrarySearchParameters.mzTolerance, fragmentTolerance);
    legacy.setParameter(SpectralLibrarySearchParameters.removePrecursor, !gcEi);
    legacy.setParameter(SpectralLibrarySearchParameters.minMatch, threshold.minMatchedSignals());

    final var similarity = legacy.getParameter(SpectralLibrarySearchParameters.similarityFunction);
    if (gcEi) {
      final ParameterSet identity = similarity.setOptionGetParameters(
          SpectralSimilarityFunctions.MZATLAS_GC_EI_IDENTITY);
      identity.setParameter(MzatlasGcEiSpectralSimilarityParameters.resolution, gcEiResolution);
      // the minimum similarity applies to the match factor, as in mzatlas
      identity.setParameter(MzatlasGcEiSpectralSimilarityParameters.minSimilarity,
          threshold.minSimilarity());
    } else {
      final ParameterSet cosine = similarity.setOptionGetParameters(
          SpectralSimilarityFunctions.WEIGHTED_COSINE);
      cosine.setParameter(WeightedCosineSpectralSimilarityParameters.weight, Weights.SQRT);
      cosine.setParameter(WeightedCosineSpectralSimilarityParameters.minCosine,
          threshold.minSimilarity());
      cosine.setParameter(WeightedCosineSpectralSimilarityParameters.handleUnmatched,
          HandleUnmatchedSignalOptions.KEEP_ALL_AND_MATCH_TO_ZERO);
    }

    final RTTolerance rt = requiredRtTolerance(parameters);
    final RITolerance ri = group.riFilter() ? riTolerance(
        MzatlasRiSettings.fromParameters(parameters)) : null;
    final Double ccs = group.ccsFilter() ? ccsTolerance(parameters) : null;
    legacy.setParameter(SpectralLibrarySearchParameters.advanced,
        rt != null || ri != null || ccs != null);
    final ParameterSet advanced = legacy.getEmbeddedParameterValue(
        SpectralLibrarySearchParameters.advanced);
    advanced.setParameter(AdvancedSpectralLibrarySearchParameters.rtTolerance, rt != null);
    if (rt != null) {
      advanced.getParameter(AdvancedSpectralLibrarySearchParameters.rtTolerance)
          .getEmbeddedParameter().setValue(rt);
    }
    advanced.setParameter(AdvancedSpectralLibrarySearchParameters.riTolerance, ri != null);
    if (ri != null) {
      advanced.getParameter(AdvancedSpectralLibrarySearchParameters.riTolerance)
          .getEmbeddedParameter().setValue(ri);
    }
    advanced.setParameter(AdvancedSpectralLibrarySearchParameters.ccsTolerance, ccs != null);
    if (ccs != null) {
      advanced.getParameter(AdvancedSpectralLibrarySearchParameters.ccsTolerance)
          .getEmbeddedParameter().setValue(ccs);
    }
    advanced.setParameter(AdvancedSpectralLibrarySearchParameters.deisotoping, false);
    advanced.setParameter(AdvancedSpectralLibrarySearchParameters.needsIsotopePattern, false);
    advanced.setParameter(AdvancedSpectralLibrarySearchParameters.cropSpectraToOverlap, false);
    return legacy;
  }

  /**
   * Creates the RI filter: the RI window, or no window if only a library RI is required. Library
   * spectra without RI pass unless a library RI is required.
   *
   * @param ri the RI settings
   * @return the RI tolerance
   */
  static @NotNull RITolerance riTolerance(@NotNull final MzatlasRiSettings ri) {
    final float window = ri.window() > 0 ? (float) ri.window() : Float.MAX_VALUE;
    return new RITolerance(window, ri.column(), !ri.requireLibraryValue());
  }

  /**
   * @param parameters the {@link UnifiedSpectralLibrarySearchParameters}
   * @return the RT tolerance if an RT match is required, else {@code null}
   */
  static @Nullable RTTolerance requiredRtTolerance(@NotNull final ParameterSet parameters) {
    if (!parameters.getValue(UnifiedSpectralLibrarySearchParameters.advanced)) {
      return null;
    }
    final ParameterSet advanced = parameters.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchParameters.advanced);
    if (!advanced.getValue(UnifiedSpectralLibrarySearchAdvancedParameters.retentionTime)) {
      return null;
    }
    final ParameterSet rt = advanced.getEmbeddedParameterValue(
        UnifiedSpectralLibrarySearchAdvancedParameters.retentionTime);
    return rt.getValue(RetentionTimeCheckParameters.requireRtMatch) ? rt.getValue(
        RetentionTimeCheckParameters.rtTolerance) : null;
  }

  /**
   * @param parameters the {@link UnifiedSpectralLibrarySearchParameters}
   * @return the relative CCS tolerance, or {@code null} if not set
   */
  static @Nullable Double ccsTolerance(@NotNull final ParameterSet parameters) {
    if (!parameters.getValue(UnifiedSpectralLibrarySearchParameters.advanced)) {
      return null;
    }
    return parameters.getEmbeddedParameterValue(UnifiedSpectralLibrarySearchParameters.advanced)
        .getEmbeddedParameterValueIfSelectedOrElse(
            UnifiedSpectralLibrarySearchAdvancedParameters.ccsTolerance, null);
  }

  private static boolean hasRi(@Nullable final Float ri) {
    return ri != null && Float.isFinite(ri) && ri > 0f;
  }
}
