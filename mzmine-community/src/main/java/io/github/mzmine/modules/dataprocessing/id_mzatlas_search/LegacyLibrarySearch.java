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
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralSignalFilter;
import io.github.mzmine.modules.dataprocessing.filter_scan_merge_select.options.SpectraMergeSelectModuleOptions;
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
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasMatchingAlgorithm.DataKind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Searches imported spectral libraries with mzmine's library matching ({@link RowsSpectralMatchTask})
 * by translating the spectral library search parameters into its parameters. The rows are split by
 * the data kind of their spectra (GC-EI or MS2) and by the RI and CCS filters that apply to them, and
 * each part is searched with its own parameters:
 * <ul>
 *   <li>GC-EI: MS1 level, the mzatlas GC-EI identity function (the engine's candidate index,
 *   scoring and match factor, at the GC-EI resolution and from the file's scan start), so imported
 *   libraries score like mzatlas databases; MS2: MS2 level, weighted cosine with square-root
 *   weights at the cosine. Both keep the minimum of matched signals.</li>
 *   <li>Removing matches by RI (window or required library RI) applies to GC-EI rows with an RI;
 *   rows without one are searched without it. RI ranking needs no filter: the final sort by
 *   annotation quality ranks by RI.</li>
 *   <li>The query spectra pass the signal filter of their data kind, as for mzatlas databases.</li>
 *   <li>A custom m/z tolerance is the precursor and the fragment tolerance; Auto uses the
 *   tolerances below, for GC-EI fragments of the resolution.</li>
 *   <li>A required RT match filters by the RT tolerance; library spectra without an RT stay.
 *   The CCS tolerance applies to rows with a CCS; library spectra without a CCS are not matched to
 *   them.</li>
 * </ul>
 */
final class LegacyLibrarySearch {

  /** MS2 tolerances for imported libraries, as the mzmine batch wizard sets them. */
  static final MZTolerance MS2_PRECURSOR_TOLERANCE = new MZTolerance(0.01, 20);
  static final MZTolerance MS2_FRAGMENT_TOLERANCE = new MZTolerance(0.01, 20);
  /** GC-EI fragment tolerances: nominal mass, and high resolution as mzatlas matches it. */
  static final MZTolerance GC_EI_NOMINAL_TOLERANCE = new MZTolerance(0.5, 0);
  static final MZTolerance GC_EI_HIGH_RESOLUTION_TOLERANCE = new MZTolerance(0.01, 0);
  /** Library spectra read per library to tell whether it is high resolution. */
  private static final int RESOLUTION_SAMPLE = 10_000;

  private LegacyLibrarySearch() {
  }

  /**
   * The rows searched with the same parameters.
   *
   * @param kind      the data kind of the rows' spectra
   * @param riFilter  whether matches are removed by RI
   * @param ccsFilter whether matches are removed by CCS
   */
  record Group(@NotNull DataKind kind, boolean riFilter, boolean ccsFilter) {

  }

  /**
   * One search of imported libraries: its rows, their parameters and the filter of their query
   * signals.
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
    final boolean ccs = ccsTolerance(parameters) != null;

    final Map<Group, List<FeatureListRow>> groups = new LinkedHashMap<>();
    for (final FeatureListRow row : rows) {
      final List<Scan> scans = row.getAllFragmentScans();
      if (scans.isEmpty()) {
        continue;
      }
      final DataKind kind = dataKind(algorithm, scans);
      final Group group = new Group(kind,
          riRemoves && kind == DataKind.GC_EI && hasRi(row.getAverageRI()),
          ccs && row.getAverageCCS() != null);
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
   * The default fragment tolerance of a data kind, for GC-EI of its resolution.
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
   * The data kind of a row: GC-EI if the algorithm searches any of its fragment scans as GC-EI.
   */
  static @NotNull DataKind dataKind(@NotNull final MzatlasMatchingAlgorithm algorithm,
      @NotNull final List<Scan> scans) {
    return scans.stream().anyMatch(
        scan -> algorithm.dataKindOf(ScanUtils.isGcEiScan(scan), scan.getMSLevel())
            == DataKind.GC_EI) ? DataKind.GC_EI : DataKind.MS2;
  }

  /**
   * The resolution GC-EI spectra are matched at: high resolution when the data is, by the setting
   * or detected, and every library is. Nominal-mass libraries are matched at nominal mass.
   *
   * @param setting   the GC-EI resolution setting
   * @param gcEiRows  the GC-EI rows, whose spectra {@link GcEiMassResolution#DETECT} reads
   * @param libraries the selected libraries
   * @return {@link GcEiMassResolution#NOMINAL} or {@link GcEiMassResolution#HIGH_RESOLUTION}
   */
  static @NotNull GcEiMassResolution gcEiResolution(@NotNull final GcEiMassResolution setting,
      @NotNull final List<FeatureListRow> gcEiRows,
      @NotNull final List<SpectralLibrary> libraries) {
    final List<DataPoint[]> spectra = setting != GcEiMassResolution.DETECT ? List.of()
        : gcEiRows.stream().flatMap(row -> row.getAllFragmentScans().stream())
            .map(ScanUtils::extractDataPoints).toList();
    return setting.isHighResolution(spectra) && libraries.stream()
        .allMatch(LegacyLibrarySearch::highResolutionGcEiLibrary)
        ? GcEiMassResolution.HIGH_RESOLUTION : GcEiMassResolution.NOMINAL;
  }

  /**
   * Whether a library's GC-EI spectra, those without a precursor m/z, are high resolution, judged
   * on the first {@value #RESOLUTION_SAMPLE}. A library without such spectra does not limit the
   * resolution.
   */
  static boolean highResolutionGcEiLibrary(@NotNull final SpectralLibrary library) {
    final List<DataPoint[]> spectra = library.getEntries().stream()
        .filter(entry -> entry.getPrecursorMZ() == null).limit(RESOLUTION_SAMPLE)
        .map(SpectralLibraryEntry::getDataPoints).toList();
    return spectra.isEmpty() || GcEiMassResolution.looksHighResolution(spectra);
  }

  /**
   * The parameters of mzmine's library matching for one group of rows.
   *
   * @param parameters        the {@link UnifiedSpectralLibrarySearchParameters}
   * @param group              the rows' data kind and filters
   * @param precursorTolerance the precursor m/z tolerance; GC-EI queries have no precursor m/z
   * @param fragmentTolerance  the fragment m/z tolerance
   * @param gcEiResolution     the resolution GC-EI rows are matched at,
   *                           {@link GcEiMassResolution#NOMINAL} or
   *                           {@link GcEiMassResolution#HIGH_RESOLUTION}; unused for MS2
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
      // GC-EI applies the minimum similarity to the match factor, as mzatlas does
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
   * The RI filter of mzmine's library matching: the window, or without one any library RI of the
   * column class when a library RI is required. Library spectra without an RI stay unless one is
   * required.
   */
  static @NotNull RITolerance riTolerance(@NotNull final MzatlasRiSettings ri) {
    final float window = ri.window() > 0 ? (float) ri.window() : Float.MAX_VALUE;
    return new RITolerance(window, ri.column(), !ri.requireLibraryValue());
  }

  /** The RT tolerance when an RT match is required, else {@code null}. */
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

  /** The relative CCS tolerance, or {@code null} without one. */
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
