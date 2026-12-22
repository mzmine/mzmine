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

package io.github.mzmine.modules.dataprocessing.id_spectral_library_match;

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.IMSRawDataFile;
import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.MassList;
import io.github.mzmine.datamodel.MergedMsMsSpectrum;
import io.github.mzmine.datamodel.MobilityScan;
import io.github.mzmine.datamodel.MobilityType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.msms.DDAMsMsInfo;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralSignalFilter;
import io.github.mzmine.modules.dataprocessing.id_ccscalc.CCSUtils;
import io.github.mzmine.modules.dataprocessing.id_spectral_match_sort.SortSpectralMatchesTask;
import io.github.mzmine.modules.io.import_spectral_library.SpectralLibraryImportTask;
import io.github.mzmine.modules.visualization.spectra.simplespectra.datapointprocessing.isotopes.MassListDeisotoper;
import io.github.mzmine.modules.visualization.spectra.simplespectra.datapointprocessing.isotopes.MassListDeisotoperParameters;
import io.github.mzmine.modules.visualization.spectra.simplespectra.spectraidentification.spectraldatabase.SingleSpectrumLibrarySearchModule;
import io.github.mzmine.modules.visualization.spectra.simplespectra.spectraidentification.spectraldatabase.SingleSpectrumLibrarySearchParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.combowithinput.MsLevelFilter;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelectionException;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.PercentTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RITolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.TaskService;
import io.github.mzmine.util.DataPointSorter;
import io.github.mzmine.util.RIRecord;
import io.github.mzmine.util.RawDataFileUtils;
import io.github.mzmine.util.collections.BinarySearch;
import io.github.mzmine.util.exceptions.MissingMassListException;
import io.github.mzmine.util.scans.FragmentScanSelection;
import io.github.mzmine.util.scans.ScanAlignment;
import io.github.mzmine.util.scans.ScanUtils;
import io.github.mzmine.util.scans.similarity.LibrarySpectralSearch;
import io.github.mzmine.util.scans.similarity.LibrarySpectralSearch.LibraryMatch;
import io.github.mzmine.util.scans.similarity.SpectralSimilarity;
import io.github.mzmine.util.scans.similarity.SpectralSimilarityFunction;
import io.github.mzmine.util.scans.similarity.SpectralSimilarityFunctions;
import io.github.mzmine.util.spectraldb.entry.DBEntryField;
import io.github.mzmine.util.spectraldb.entry.SpectralDBAnnotation;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class RowsSpectralMatchTask extends AbstractTask {

  // isotopes to check number of signals matching
  public final static double[] DELTA_ISOTOPES = new double[]{1.0034, 1.0078, 2.0157, 1.9970};

  private static final Logger logger = Logger.getLogger(RowsSpectralMatchTask.class.getName());
  protected final List<FeatureListRow> rows;
  protected final AtomicInteger finishedRows = new AtomicInteger(0);
  protected final @NotNull MZmineProject project;
  protected final ParameterSet parameters;
  // remove +- 4 Da around the precursor - including the precursor signal
  // this signal does not matter for matching
  protected final MZTolerance mzToleranceRemovePrecursor = new MZTolerance(4d, 0d);
  // in some cases this task is only going to run on one scan
  protected final Scan scan;
  protected final AtomicInteger matches = new AtomicInteger(0);
  protected final MZTolerance mzToleranceSpectra;
  protected final MZTolerance mzTolerancePrecursor;
  // scan merging and ms levels
  private final MsLevelFilter msLevelFilter;
  private final AtomicInteger errorCounter = new AtomicInteger(0);
  private final int totalRows;
  private final int minMatch;
  private final boolean removePrecursor;
  private final SpectralSimilarityFunction simFunction;
  private final FragmentScanSelection fragmentScanSelection;
  // only used for single spectrum searches
  private final Double singleScanPrecursorMZ;
  /** Filters the query signals before matching. Null to match the whole mass list. */
  private final @Nullable SpectralSignalFilter querySignalFilter;
  protected String librariesJoined = "";
  protected RTTolerance rtTolerance;
  protected RITolerance riTolerance;
  protected PercentTolerance ccsTolerance;
  private String description = "Spectral library search";
  private boolean useRT;
  private boolean useRI;
  private boolean cropSpectraToOverlap;
  // remove 13C isotopes
  private boolean removeIsotopes;
  private MassListDeisotoperParameters deisotopeParam;
  // needs any signals within mzToleranceSpectra for
  // 13C, H, 2H or Cl
  private boolean needsIsotopePattern;
  private int minMatchedIsoSignals;
  /**
   * Library search prepared once for all queries, e.g., with an index. Null to compare each pair of
   * spectra.
   */
  private @Nullable LibrarySpectralSearch librarySearch;
  /** Lowest MS1 scan start m/z of each raw data file, used by the prepared library search. */
  private final Map<RawDataFile, Optional<Double>> scanStarts = new ConcurrentHashMap<>();

  /**
   * Constructor used for matchign a single spectrum via {@link SingleSpectrumLibrarySearchModule}
   */
  public RowsSpectralMatchTask(@NotNull MZmineProject project,
      SingleSpectrumLibrarySearchParameters singleSpectrumParam, @NotNull Scan scan,
      @NotNull Instant moduleCallDate) {
    super(null, moduleCallDate); // no new data stored -> null
    this.project = project;
    this.parameters = singleSpectrumParam.toSearchParameters(scan);
    this.scan = scan;
    this.rows = null;
    this.querySignalFilter = null;

    mzToleranceSpectra = parameters.getValue(SpectralLibrarySearchParameters.mzTolerance);
    msLevelFilter = MsLevelFilter.of(scan.getMSLevel());

    // use precursor mz provided by user
    singleScanPrecursorMZ = singleSpectrumParam.getEmbeddedParameterValueIfSelectedOrElse(
        SingleSpectrumLibrarySearchParameters.usePrecursorMZ, scan.getPrecursorMz());

    useRT = false;
    useRI = false;
    rtTolerance = null;
    riTolerance = null;

    minMatch = parameters.getValue(SpectralLibrarySearchParameters.minMatch);
    var simfuncParams = parameters.getParameter(SpectralLibrarySearchParameters.similarityFunction)
        .getValueWithParameters();
    simFunction = SpectralSimilarityFunctions.createOption(simfuncParams);
    removePrecursor = parameters.getValue(SpectralLibrarySearchParameters.removePrecursor);
    mzTolerancePrecursor = scan.getMSLevel() <= 1 ? null
        : parameters.getValue(SpectralLibrarySearchParameters.mzTolerancePrecursor);

    var useAdvanced = parameters.getValue(SpectralLibrarySearchParameters.advanced);
    if (useAdvanced) {
      AdvancedSpectralLibrarySearchParameters advanced = parameters.getParameter(
          SpectralLibrarySearchParameters.advanced).getEmbeddedParameters();

      needsIsotopePattern = advanced.getValue(
          AdvancedSpectralLibrarySearchParameters.needsIsotopePattern);
      minMatchedIsoSignals = !needsIsotopePattern ? 0
          : advanced.getParameter(AdvancedSpectralLibrarySearchParameters.needsIsotopePattern)
              .getEmbeddedParameter().getValue();
      removeIsotopes = advanced.getValue(AdvancedSpectralLibrarySearchParameters.deisotoping);
      deisotopeParam = advanced.getParameter(AdvancedSpectralLibrarySearchParameters.deisotoping)
          .getEmbeddedParameters();
      cropSpectraToOverlap = advanced.getValue(
          AdvancedSpectralLibrarySearchParameters.cropSpectraToOverlap);

      ccsTolerance = advanced.getValue(AdvancedSpectralLibrarySearchParameters.ccsTolerance)
          ? new PercentTolerance(
          advanced.getParameter(AdvancedSpectralLibrarySearchParameters.ccsTolerance)
              .getEmbeddedParameter().getValue()) : null;
    }

    // parameter for scan selection and merging
    var mergeSelect = parameters.getParameter(SpectralLibrarySearchParameters.spectraMergeSelect)
        .getValueWithParameters();

    fragmentScanSelection = mergeSelect.value()
        .createFragmentScanSelection(getMemoryMapStorage(), mergeSelect.parameters());

    totalRows = 1;
  }

  public RowsSpectralMatchTask(@NotNull MZmineProject project, ParameterSet parameters,
      @NotNull List<FeatureListRow> rows, @NotNull Instant moduleCallDate) {
    this(project, parameters, rows, moduleCallDate, null);
  }

  /**
   * @param project           the project the rows belong to
   * @param parameters        the {@link SpectralLibrarySearchParameters}
   * @param rows              the rows to match
   * @param moduleCallDate    the module call date
   * @param querySignalFilter filters the query signals before matching, e.g., to the most intense
   *                          ones. Null to match the whole mass list
   */
  public RowsSpectralMatchTask(@NotNull MZmineProject project, @NotNull ParameterSet parameters,
      @NotNull List<FeatureListRow> rows, @NotNull Instant moduleCallDate,
      @Nullable SpectralSignalFilter querySignalFilter) {
    super(null, moduleCallDate); // no new data stored -> null
    this.project = project;
    this.parameters = parameters;
    this.rows = rows;
    this.scan = null;
    this.querySignalFilter = querySignalFilter;
    singleScanPrecursorMZ = null;

    mzToleranceSpectra = parameters.getValue(SpectralLibrarySearchParameters.mzTolerance);
    minMatch = parameters.getValue(SpectralLibrarySearchParameters.minMatch);
    var simfuncParams = parameters.getParameter(SpectralLibrarySearchParameters.similarityFunction)
        .getValueWithParameters();
    simFunction = SpectralSimilarityFunctions.createOption(simfuncParams);
    removePrecursor = parameters.getValue(SpectralLibrarySearchParameters.removePrecursor);

    // parameter for scan selection and merging
    var mergeSelect = parameters.getParameter(SpectralLibrarySearchParameters.spectraMergeSelect)
        .getValueWithParameters();

    fragmentScanSelection = mergeSelect.value()
        .createFragmentScanSelection(getMemoryMapStorage(), mergeSelect.parameters());

    msLevelFilter = parameters.getValue(SpectralLibrarySearchParameters.msLevelFilter);

    mzTolerancePrecursor = parameters.getValue(
        SpectralLibrarySearchParameters.mzTolerancePrecursor);

    var useAdvanced = parameters.getValue(SpectralLibrarySearchParameters.advanced);
    if (useAdvanced) {
      AdvancedSpectralLibrarySearchParameters advanced = parameters.getParameter(
          SpectralLibrarySearchParameters.advanced).getEmbeddedParameters();
      useRT = advanced.getValue(AdvancedSpectralLibrarySearchParameters.rtTolerance);
      rtTolerance = advanced.getParameter(AdvancedSpectralLibrarySearchParameters.rtTolerance)
          .getEmbeddedParameter().getValue();

      useRI = advanced.getValue(AdvancedSpectralLibrarySearchParameters.riTolerance);
      riTolerance = advanced.getParameter(AdvancedSpectralLibrarySearchParameters.riTolerance)
          .getEmbeddedParameter().getValue();

      needsIsotopePattern = advanced.getValue(
          AdvancedSpectralLibrarySearchParameters.needsIsotopePattern);
      minMatchedIsoSignals = !needsIsotopePattern ? 0
          : advanced.getParameter(AdvancedSpectralLibrarySearchParameters.needsIsotopePattern)
              .getEmbeddedParameter().getValue();
      removeIsotopes = advanced.getValue(AdvancedSpectralLibrarySearchParameters.deisotoping);
      deisotopeParam = advanced.getParameter(AdvancedSpectralLibrarySearchParameters.deisotoping)
          .getEmbeddedParameters();
      cropSpectraToOverlap = advanced.getValue(
          AdvancedSpectralLibrarySearchParameters.cropSpectraToOverlap);

      ccsTolerance = advanced.getValue(AdvancedSpectralLibrarySearchParameters.ccsTolerance)
          ? new PercentTolerance(
          advanced.getParameter(AdvancedSpectralLibrarySearchParameters.ccsTolerance)
              .getEmbeddedParameter().getValue()) : null;
    }

    totalRows = rows.size();
  }

  /**
   * Checks for isotope pattern in matched signals within mzToleranceSpectra
   */
  public static boolean checkForIsotopePattern(SpectralSimilarity sim,
      MZTolerance mzToleranceSpectra, int minMatchedIsoSignals) {
    // use mzToleranceSpectra
    DataPoint[][] aligned = sim.getAlignedDataPoints();
    aligned = ScanAlignment.removeUnaligned(aligned);

    // find something in range of:
    // 13C 1.0034
    // H ( for M+ and M+H or -H -H2)
    // 2H 1.0078 2.0157
    // Cl 1.9970
    // just check one

    int matches = 0;
    DataPoint[] lib = aligned[0];
    for (int i = 0; i < lib.length - 1; i++) {
      double a = lib[i].getMZ();
      // each lib[i] can only have one match to each isotope dist
      for (double dIso : DELTA_ISOTOPES) {
        boolean matchedIso = false;
        for (int k = i + 1; k < lib.length && !matchedIso; k++) {
          double dmz = Math.abs(a - lib[k].getMZ());
          // any match?
          if (mzToleranceSpectra.checkWithinTolerance(dIso, dmz)) {
            matchedIso = true;
            matches++;
            if (matches >= minMatchedIsoSignals) {
              return true;
            }
          }
        }
      }
    }
    return false;
  }

  @Override
  public double getFinishedPercentage() {
    return totalRows == 0 ? 0 : finishedRows.get() / (double) totalRows;
  }

  @Override
  public String getTaskDescription() {
    return description;
  }

  @Override
  public void run() {
    // combine libraries
    final List<SpectralLibraryEntry> entries;
    try {
      entries = getSortedSpectralLibraryEntries();
      if (isCanceled()) {
        return;
      }
    } catch (SpectralLibrarySelectionException e) {
      error("Error in spectral library search.", e);
      return;
    }

    librarySearch = prepareLibrarySearch(entries);
    if (isCanceled()) {
      return;
    }

    // run on spectra
    if (scan != null) {
      description = """
          Spectral library matching of a selected scan against %d spectral library entries""".formatted(
          entries.size());
      logger.info(
          () -> String.format("Comparing %d library spectra to scan: %s", entries.size(), scan));

      if (useRI) {
        logger.warning("Cannot directly apply retention index criterion with unprocessed scans");
      }

      matchScan(entries, scan, singleScanPrecursorMZ);

      logger.info(
          () -> String.format("library matches=%d (Errors:%d); library entries=%d; for scan: %s",
              getCount(), getErrorCount(), entries.size(), scan));
    }

    // run in parallel
    if (rows != null) {
      description = """
          Spectral library matching of %d feature rows against %d spectral library entries""".formatted(
          rows.size(), entries.size());

      logger.info(() -> String.format("Comparing %d library spectra to %d feature list rows",
          entries.size(), totalRows));
      // cannot use parallel.forEach with side effects - this thread will continue without waiting for
      // stream to finish
      var totalMatches = rows.stream().filter(FeatureListRow::hasMs2Fragmentation).parallel()
          .mapToInt(row -> {
            if (!isCanceled()) {
              int matches = matchRowToLibraries(entries, row);
              finishedRows.incrementAndGet();
              return matches;
            }
            return 0;
          }).sum();
      logger.info("Total spectral library matches " + totalMatches);
      logger.info(() -> String.format("library matches=%d (Errors:%d); rows=%d; library entries=%d",
          getCount(), getErrorCount(), totalRows, entries.size()));
    }
  }

  private @NotNull List<SpectralLibraryEntry> getSortedSpectralLibraryEntries() {
    // have to check if spectral libraries are all imported
    // cannot run matching if libraries are still imported this is most likely because
    // user loaded manually and started matching to early
    if (TaskService.getController()
        .isTaskInstanceRunningOrQueued(SpectralLibraryImportTask.class)) {
      error(
          "Cannot run spectral library matching while a spectral library is imported. Finish import first.");
      return List.of();
    }

    final List<SpectralLibraryEntry> entries = parameters.getValue(
            SpectralLibrarySearchParameters.libraries)
        .getMatchingLibraryEntriesAndCheckAvailability(project);
    var stream = entries.stream().filter(entry -> entry.getNumberOfDataPoints() >= minMatch);

    if (msLevelFilter.isFragmentationNoMS1()) {
      // remove scans without precursor mz if its MS2.
      // sorted by mz for the binary search and then by further fields, so entries with the same
      // precursor keep a defined order instead of the order their libraries were imported in
      stream = stream.filter(entry -> entry.getPrecursorMZ() != null)
          .sorted(Comparator.comparing(SpectralLibraryEntry::getPrecursorMZ));
    }
    // takes a lot of time due to structure harmonization - better to only call for matching results
//    return stream.sorted(SpectralLibraryEntrySorter.DETERMINISTIC).toList();
    return stream.toList();
  }

  /**
   * Prepares a library search once for all queries, e.g., with an index of the library. Not used
   * with options that change the spectra of each pair: deisotoping, cropping to the overlap and
   * removing the library precursor.
   *
   * @param entries the library entries
   * @return the search, or null to compare each pair with
   * {@link SpectralSimilarityFunction#getSimilarity}
   */
  private @Nullable LibrarySpectralSearch prepareLibrarySearch(
      @NotNull final List<SpectralLibraryEntry> entries) {
    if (entries.isEmpty() || removeIsotopes || cropSpectraToOverlap || (!msLevelFilter.isMs1Only()
        && removePrecursor)) {
      return null;
    }
    return simFunction.prepareLibrarySearch(entries, mzToleranceSpectra, minMatch);
  }

  /**
   * Match a single row against all entries, add matches, sort them by score. Only used if this
   * search is triggered by {@link SingleSpectrumLibrarySearchModule}.
   *
   * @param entries combined library entries
   * @param scan    target scan
   */
  public void matchScan(List<SpectralLibraryEntry> entries, Scan scan,
      final @Nullable Double singleScanPrecursorMZ) {
    if (librarySearch != null) {
      matchScanPrepared(librarySearch, entries, scan, singleScanPrecursorMZ);
      return;
    }
    try {
      // filter entries first if MS2
      // MS1 is never filtered because of missing precursor mz
      entries = binaryFindCandidateEntries(entries, singleScanPrecursorMZ);
      if (entries.isEmpty()) {
        return;
      }

      // get mass list and perform deisotoping if active
      DataPoint[] masses = getDataPoints(scan, scan.getPrecursorMz());

      // get a ccs for the precursor of this scan
      final Float precursorCCS = getPrecursorCCSFromMsMs(scan);

      for (var entry : entries) {
        float rt = scan.getRetentionTime();
        final SpectralSimilarity sim = matchSpectrum(rt, null, singleScanPrecursorMZ, precursorCCS,
            masses, entry);
        if (sim != null) {
          Float ccsError = PercentTolerance.getPercentError(entry.getOrElse(DBEntryField.CCS, null),
              precursorCCS);

          matches.incrementAndGet();
          addIdentities(null, List.of(
              new SpectralDBAnnotation(entry, sim, scan, ccsError, singleScanPrecursorMZ, rt,
                  null)));
        }
      }
    } catch (MissingMassListException e) {
      logger.log(Level.WARNING, "No mass list in spectrum:" + scan, e);
    }
  }

  /**
   * {@link #matchScan} with the prepared search. A single scan has no RI, like in the pairwise
   * {@link #matchScan}.
   *
   * @param search                the prepared search
   * @param entries               the library entries
   * @param scan                  the query scan
   * @param singleScanPrecursorMZ the precursor m/z of the scan, or null
   */
  private void matchScanPrepared(@NotNull final LibrarySpectralSearch search,
      @NotNull final List<SpectralLibraryEntry> entries, @NotNull final Scan scan,
      final @Nullable Double singleScanPrecursorMZ) {
    try {
      final DataPoint[] masses = getDataPoints(scan, scan.getPrecursorMz());
      final Float precursorCCS = getPrecursorCCSFromMsMs(scan);
      final float rt = scan.getRetentionTime();
      final List<LibraryMatch> found = search.search(masses, scanStart(scan),
          index -> passesPrefilters(rt, null, singleScanPrecursorMZ, precursorCCS,
              entries.get(index)));
      final List<SpectralDBAnnotation> ids = new ArrayList<>(found.size());
      for (final LibraryMatch match : found) {
        final SpectralLibraryEntry entry = entries.get(match.entryIndex());
        final Float ccsError = PercentTolerance.getPercentError(
            entry.getOrElse(DBEntryField.CCS, null), precursorCCS);
        ids.add(new SpectralDBAnnotation(entry, match.similarity(), scan, ccsError,
            singleScanPrecursorMZ, rt, null));
      }
      if (!ids.isEmpty()) {
        matches.addAndGet(ids.size());
        addIdentities(null, ids);
      }
    } catch (MissingMassListException e) {
      logger.log(Level.WARNING, "No mass list in spectrum:" + scan, e);
    }
  }

  /**
   * @param scan a scan
   * @return the lowest MS1 scan start m/z of the scan's raw data file, or null if unknown
   */
  private @Nullable Double scanStart(@NotNull final Scan scan) {
    final RawDataFile file = scan.getDataFile();
    if (file == null) {
      return null;
    }
    return scanStarts.computeIfAbsent(file, RawDataFileUtils::lowestMs1ScanStart).orElse(null);
  }

  private Float getPrecursorCCSFromMsMs(Scan scan) {
    if (ccsTolerance == null) {
      return null;
    }

    Float precursorCCS = null;
    if (scan instanceof MobilityScan mobScan
        && mobScan.getMsMsInfo() instanceof DDAMsMsInfo ddaInfo) {
      if (ddaInfo.getPrecursorCharge() != null && (/*
          mobScan.getDataFile().getCCSCalibration() != null // enable after ccs calibration pr is merged
              ||*/ ((IMSRawDataFile) mobScan.getDataFile()).getMobilityType()
          == MobilityType.TIMS)) {
        precursorCCS = CCSUtils.calcCCS(ddaInfo.getIsolationMz(), (float) mobScan.getMobility(),
            MobilityType.TIMS, ddaInfo.getPrecursorCharge(),
            (IMSRawDataFile) mobScan.getDataFile());
      }
    } else if (scan instanceof MergedMsMsSpectrum merged
        && merged.getMsMsInfo() instanceof DDAMsMsInfo ddaInfo) {
      MobilityScan mobScan = (MobilityScan) merged.getSourceSpectra().stream()
          .filter(MobilityScan.class::isInstance).max(Comparator.comparingDouble(
              s -> Objects.requireNonNullElse(((MobilityScan) s).getMobility(), 0d))).orElse(null);

      if (ddaInfo.getPrecursorCharge() != null && mobScan != null && (/*
          mobScan.getDataFile().getCCSCalibration() != null // enable after ccs calibration pr is merged
              ||*/ ((IMSRawDataFile) mobScan.getDataFile()).getMobilityType()
          == MobilityType.TIMS)) {
        precursorCCS = CCSUtils.calcCCS(ddaInfo.getIsolationMz(), (float) mobScan.getMobility(),
            MobilityType.TIMS, ddaInfo.getPrecursorCharge(),
            (IMSRawDataFile) mobScan.getDataFile());
      }
    }
    return precursorCCS;
  }

  /**
   * Match row against all entries, add matches, sort them by score
   *
   * @param entries combined library entries
   * @param row     target row
   */
  public int matchRowToLibraries(List<SpectralLibraryEntry> entries, FeatureListRow row) {
    if (librarySearch != null) {
      return matchRowPrepared(librarySearch, entries, row);
    }
    try {
      // filter entries first if not MS1
      entries = binaryFindCandidateEntries(entries, row.getAverageMZ());
      if (entries.isEmpty()) {
        return 0;
      }

      // All MS2 or only best MS2 scan
      // best MS1 scan
      // check for MS1 or MSMS scan
      List<Scan> scans = getScans(row);
      if (scans.isEmpty()) {
        return 0;
      }

      // prepare data
      List<DataPoint[]> rowMassLists = new ArrayList<>();
      for (Scan scan : scans) {
        // get mass list and perform deisotoping if active
        DataPoint[] rowMassList = getDataPoints(scan, row.getAverageMZ());
        rowMassLists.add(rowMassList);
      }

      final Float rowCCS = row.getAverageCCS();
      List<SpectralDBAnnotation> ids = null;
      // match against all library entries
      for (SpectralLibraryEntry ident : entries) {
        if (isCanceled()) {
          return 0;
        }

        final String entryPolarity = ident.getOrElse(DBEntryField.POLARITY, null);

        final Float libCCS = ident.getOrElse(DBEntryField.CCS, null);
        SpectralDBAnnotation best = null;
        // match all scans against this ident to find best match
        for (int i = 0; i < scans.size(); i++) {
          final PolarityType scanPolarity = scans.get(i).getPolarity();
          if (!weakPolarityCheck(entryPolarity, scanPolarity)) {
            // check each ms2 scan individually, maybe we have grouped pos/neg rows in the future.
            continue;
          }

          SpectralSimilarity sim = matchSpectrum(row.getAverageRT(), row.getAverageRI(),
              row.getAverageMZ(), rowCCS, rowMassLists.get(i), ident);
          if (sim != null && (!needsIsotopePattern || checkForIsotopePattern(sim,
              mzToleranceSpectra, minMatchedIsoSignals)) && (best == null
              || best.getSimilarity().getScore() < sim.getScore())) {

            Float ccsRelativeError = PercentTolerance.getPercentError(rowCCS, libCCS);
            final RIRecord riRecord = ident.getOrElse(DBEntryField.RETENTION_INDEX, null);
            final Float riDiff =
                riTolerance != null && riRecord != null && row.getAverageRI() != null
                    ? riTolerance.getRiDifference(row.getAverageRI(), riRecord) : null;

            best = new SpectralDBAnnotation(ident, sim, scans.get(i), ccsRelativeError,
                row.getAverageMZ(), row.getAverageRT(), riDiff);
          }
        }
        // has match?
        if (best != null) {
          if (ids == null) {
            ids = new ArrayList<>();
          }
          ids.add(best);
          matches.getAndIncrement();
        }
      }

      // add and sort identities based on similarity score
      if (ids != null) {
        addIdentities(row, ids);
        SortSpectralMatchesTask.sortIdentities(row);
        return ids.size();

      }
    } catch (MissingMassListException e) {
      logger.log(Level.WARNING, "No mass list in spectrum for rowID=" + row.getID(), e);
      errorCounter.getAndIncrement();
    }
    return 0;
  }

  /**
   * {@link #matchRowToLibraries} with the prepared search. Each library entry keeps the match of
   * its best scan.
   *
   * @param search  the prepared search
   * @param entries the library entries
   * @param row     the row to match
   * @return the number of matches
   */
  private int matchRowPrepared(@NotNull final LibrarySpectralSearch search,
      @NotNull final List<SpectralLibraryEntry> entries, @NotNull final FeatureListRow row) {
    try {
      final List<Scan> scans = getScans(row);
      if (scans.isEmpty()) {
        return 0;
      }
      final Float rowRT = row.getAverageRT();
      final Float rowRI = row.getAverageRI();
      final Double rowMZ = row.getAverageMZ();
      final Float rowCCS = row.getAverageCCS();
      // by entry index, so equal scores keep the order of the pairwise path
      final Map<Integer, SpectralDBAnnotation> best = new TreeMap<>();
      for (final Scan scan : scans) {
        if (isCanceled()) {
          return 0;
        }
        final PolarityType scanPolarity = scan.getPolarity();
        final DataPoint[] masses = getDataPoints(scan, rowMZ);
        final List<LibraryMatch> found = search.search(masses, scanStart(scan), index -> {
          final SpectralLibraryEntry entry = entries.get(index);
          return weakPolarityCheck(entry.getOrElse(DBEntryField.POLARITY, null), scanPolarity)
              && passesPrefilters(rowRT, rowRI, rowMZ, rowCCS, entry);
        });
        for (final LibraryMatch match : found) {
          final SpectralSimilarity sim = match.similarity();
          if (needsIsotopePattern && !checkForIsotopePattern(sim, mzToleranceSpectra,
              minMatchedIsoSignals)) {
            continue;
          }
          final SpectralDBAnnotation previous = best.get(match.entryIndex());
          if (previous != null && previous.getSimilarity().getScore() >= sim.getScore()) {
            continue;
          }
          final SpectralLibraryEntry ident = entries.get(match.entryIndex());
          final Float ccsRelativeError = PercentTolerance.getPercentError(rowCCS,
              ident.getOrElse(DBEntryField.CCS, null));
          final RIRecord riRecord = ident.getOrElse(DBEntryField.RETENTION_INDEX, null);
          final Float riDiff = riTolerance != null && riRecord != null && rowRI != null
              ? riTolerance.getRiDifference(rowRI, riRecord) : null;
          best.put(match.entryIndex(),
              new SpectralDBAnnotation(ident, sim, scan, ccsRelativeError, rowMZ, rowRT, riDiff));
        }
      }
      if (best.isEmpty()) {
        return 0;
      }
      final List<SpectralDBAnnotation> ids = new ArrayList<>(best.values());
      matches.addAndGet(ids.size());
      addIdentities(row, ids);
      SortSpectralMatchesTask.sortIdentities(row);
      return ids.size();
    } catch (MissingMassListException e) {
      logger.log(Level.WARNING, "No mass list in spectrum for rowID=" + row.getID(), e);
      errorCounter.getAndIncrement();
    }
    return 0;
  }

  /**
   * Does no filtering in MS1 but for all other filters by precursor mz using binary search.
   *
   * @param entries         original entries will not be changed
   * @param scanPrecursorMZ if null returns the initial entries - otherwise used as filter if not
   *                        MS1
   * @return either filtered sublist or the original list if no filters applicable
   */
  private List<SpectralLibraryEntry> binaryFindCandidateEntries(List<SpectralLibraryEntry> entries,
      @Nullable final Double scanPrecursorMZ) {
    if (scanPrecursorMZ == null || msLevelFilter.isMs1Only()) {
      return entries;
    }
    var indexRange = BinarySearch.indexRange(
        mzTolerancePrecursor.getToleranceRange(scanPrecursorMZ), entries,
        SpectralLibraryEntry::getPrecursorMZ);
    // filter
    entries = indexRange.sublist(entries);
    return entries;
  }

  /**
   * Remove 13C isotopes from masslist
   */
  private DataPoint[] removeIsotopes(DataPoint[] a) {
    return MassListDeisotoper.filterIsotopes(a, deisotopeParam);
  }

  /**
   * match row against library entry
   *
   * @param rowRT       retention time of query row
   * @param rowMZ       m/z of query row
   * @param rowMassList mass list (data points) for row
   * @param ident       library entry
   * @return spectral similarity or null if no match
   */
  @Nullable
  private SpectralSimilarity matchSpectrum(Float rowRT, Float rowRI, double rowMZ, Float rowCCS,
      DataPoint[] rowMassList, SpectralLibraryEntry ident) {
    if (!passesPrefilters(rowRT, rowRI, rowMZ, rowCCS, ident)) {
      return null;
    }
    // prefilters matched - score spectrum
    DataPoint[] library = ident.getDataPoints();
    if (removeIsotopes) {
      library = removeIsotopes(library);
    }

    // crop the spectra to their overlapping mz range
    // helpful when comparing spectra, acquired with different
    // fragmentation energy
    DataPoint[] query = rowMassList;
    if (cropSpectraToOverlap) {
      DataPoint[][] cropped = ScanAlignment.cropToOverlap(mzToleranceSpectra, library, query,
          ident.getPrecursorMZ(), rowMZ);
      library = cropped[0];
      query = cropped[1];
    }

    // remove precursor signals
    if (!msLevelFilter.isMs1Only() && removePrecursor && ident.getPrecursorMZ() != null) {
      // precursor mz from library entry for signal filtering
      double precursorMZ = ident.getPrecursorMZ();
      // remove from both spectra
      library = removePrecursor(library, precursorMZ);
    }

    // check spectra similarity
    return createSimilarity(library, query);
  }

  /**
   * Checks the filters before spectra are scored: retention time, retention index, precursor m/z
   * (not for MS1) and CCS.
   *
   * @param rowRT  the retention time of the query, or null
   * @param rowRI  the retention index of the query, or null
   * @param rowMZ  the precursor m/z of the query, or null
   * @param rowCCS the CCS of the query, or null
   * @param ident  the library entry
   * @return true if the entry passes all filters
   */
  private boolean passesPrefilters(@Nullable Float rowRT, @Nullable Float rowRI,
      @Nullable Double rowMZ, @Nullable Float rowCCS, @NotNull SpectralLibraryEntry ident) {
    return checkRT(rowRT, ident) // retention time optional
        && checkRI(rowRI, ident) // retention index optional
        // mz only for MS2 not for MS1
        && (!msLevelFilter.isFragmentationNoMS1() || (rowMZ != null && checkPrecursorMZ(rowMZ,
        ident)))
        // CCS/ion mobility optional
        && checkCCS(rowCCS, ident);
  }

  private boolean checkCCS(Float rowCCS, SpectralLibraryEntry ident) {
    return ccsTolerance == null || ccsTolerance.matches(rowCCS,
        ident.getOrElse(DBEntryField.CCS, null));
  }


  /**
   * Remove precursor +- mzToleranceRemovePrecursor
   */
  private DataPoint[] removePrecursor(DataPoint[] masslist, double precursorMZ) {
    var removeMzRange = mzToleranceRemovePrecursor.getToleranceRange(precursorMZ);
    List<DataPoint> filtered = new ArrayList<>();
    for (DataPoint dp : masslist) {
      double mz = dp.getMZ();
      // skip precursor mz +- 4
      if (!removeMzRange.contains(mz)) {
        filtered.add(dp);
      }
    }
    return filtered.toArray(new DataPoint[0]);
  }

  /**
   * Uses the similarity function and filter to create similarity.
   *
   * @return positive match with similarity or null if criteria was not met
   */
  private SpectralSimilarity createSimilarity(DataPoint[] library, DataPoint[] query) {
    return simFunction.getSimilarity(mzToleranceSpectra, minMatch, library, query);
  }

  private boolean checkPrecursorMZ(double rowMZ, SpectralLibraryEntry ident) {
    if (ident.getPrecursorMZ() == null) {
      return false;
    } else {
      return mzTolerancePrecursor.checkWithinTolerance(ident.getPrecursorMZ(), rowMZ);
    }
  }

  private boolean checkRT(Float retentionTime, SpectralLibraryEntry ident) {
    if (!useRT || retentionTime == null) {
      return true;
    }
    Float rt = (Float) ident.getField(DBEntryField.RT).orElse(null);
    return (rt == null || rtTolerance.checkWithinTolerance(rt, retentionTime));
  }

  private boolean checkRI(@Nullable Float retentionIndex, SpectralLibraryEntry ident) {
    if (!useRI) {
      return true;
    }
    if (retentionIndex == null) {
      return riTolerance.isMatchOnNull();
    }
    final RIRecord riRecord = (RIRecord) ident.getField(DBEntryField.RETENTION_INDEX).orElse(null);
    final boolean shouldIgnore =
        (riRecord == null || riRecord.getRI(riTolerance.getRIType()) == null)
            && riTolerance.isMatchOnNull();
    return shouldIgnore || riTolerance.checkWithinTolerance(retentionIndex, riRecord);
  }

  /**
   * Thresholded masslist
   *
   * @return the mass list data points from scan
   * @throws MissingMassListException if no mass list available
   */
  protected DataPoint[] getDataPoints(Scan scan, Double precursorMz)
      throws MissingMassListException {
    if (scan == null || scan.getMassList() == null) {
      return new DataPoint[0];
    }

    MassList masses = scan.getMassList();
    DataPoint[] dps = masses.getDataPoints();
    if (removeIsotopes) {
      dps = removeIsotopes(dps);
    }
    // remove precursor signals
    if (!msLevelFilter.isMs1Only() && removePrecursor && precursorMz != null) {
      // remove from both spectra
      dps = removePrecursor(dps, precursorMz);
    }
    if (querySignalFilter != null) {
      // MS1 spectra have no precursor to remove
      final DataPoint[] filtered = querySignalFilter.applyFilterAndSortByIntensity(dps,
          msLevelFilter.isMs1Only() ? null : precursorMz);
      dps = filtered == null ? new DataPoint[0] : filtered;
      // back to the m/z order of the mass list
      Arrays.sort(dps, DataPointSorter.DEFAULT_MZ_ASCENDING);
    }
    return dps;
  }

  /**
   * The query spectra of a row. MS1 matching searches the row's GC-EI pseudo spectra from
   * deconvolution, as selected and merged by the spectra merge selection; only rows without them
   * are matched with the MS1 scan of their best feature. MS2 matching searches the selected
   * fragment scans with at least the minimum matched signals.
   *
   * @param row the row to match
   * @return the query spectra, empty if the row has none
   * @throws MissingMassListException if a merged spectrum needs a missing mass list
   */
  public @NotNull List<Scan> getScans(@NotNull final FeatureListRow row)
      throws MissingMassListException {
    var allFragmentScans = fragmentScanSelection.getAllFragmentSpectra(row);
    if (msLevelFilter.isMs1Only()) {
      // merging the pseudo spectra of several samples creates merged spectra, which isGcEiScan
      // recognizes by their sources. Otherwise the raw MS1 scan would replace them.
      final List<Scan> gcEiSpectra = allFragmentScans.stream().filter(ScanUtils::isGcEiScan)
          .toList();
      if (!gcEiSpectra.isEmpty()) {
        return gcEiSpectra;
      } else {
        // assumption: a row without GC-EI spectra comes from MS1 data that was not deconvoluted
        var scan = row.getBestFeature().getRepresentativeScan();
        return scan == null ? List.of() : List.of(scan);
      }
    } else {
      // merge spectra by energy and total - or just use all scans
      // depending on selected option
      return allFragmentScans.stream().filter(scan -> scan.getNumberOfDataPoints() >= minMatch)
          .toList();
    }
  }

  protected void addIdentities(FeatureListRow row, List<SpectralDBAnnotation> matches) {
    // add new identity to the row
    if (row != null) {
      row.addSpectralLibraryMatches(matches);
    }
  }

  public int getCount() {
    return matches.get();
  }

  public int getErrorCount() {
    return errorCounter.get();
  }

  /**
   * Weak polarity check. If in doubt (e.g. either the entryPolarityString or scanPolarity is null
   * or unknown) this returns true.
   *
   * @param entryPolarityString the scanPolarity string
   * @param scanPolarity        The spectrum scanPolarity
   * @return false if both polarities are defined and do not match, true otherwise.
   */
  public boolean weakPolarityCheck(String entryPolarityString, PolarityType scanPolarity) {
    // only if filter was defined
    if (!PolarityType.isDefined(scanPolarity)) {
      return true;
    }
    final PolarityType entryPolarity = PolarityType.parseFromString(entryPolarityString);

    return switch (entryPolarity) {
      case POSITIVE, NEGATIVE -> scanPolarity == entryPolarity;
      case ANY, NEUTRAL, UNKNOWN -> true;
    };
  }
}
