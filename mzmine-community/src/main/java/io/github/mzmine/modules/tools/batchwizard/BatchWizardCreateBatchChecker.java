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

package io.github.mzmine.modules.tools.batchwizard;

import static io.github.mzmine.modules.tools.batchwizard.WizardPart.DATA_IMPORT;
import static io.github.mzmine.modules.tools.batchwizard.WizardPart.FILTER;
import static io.github.mzmine.modules.tools.batchwizard.builders.WizardBatchBuilder.getOptional;
import static io.github.mzmine.modules.tools.batchwizard.builders.WizardBatchBuilder.getOrElse;
import static io.github.mzmine.modules.tools.batchwizard.builders.WizardBatchBuilder.getValue;

import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.gui.preferences.MZminePreferences;
import io.github.mzmine.gui.preferences.VendorImportParameters;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.main.MZmineConfiguration;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportParameters;
import io.github.mzmine.modules.io.import_rawdata_all.ImportFile;
import io.github.mzmine.modules.tools.batchwizard.subparameters.DataImportWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.FilterWizardParameters;
import io.github.mzmine.modules.tools.batchwizard.subparameters.WizardStepParameters;
import io.github.mzmine.modules.visualization.projectmetadata.SampleType;
import io.github.mzmine.modules.visualization.projectmetadata.SampleTypeFilter;
import io.github.mzmine.modules.visualization.projectmetadata.io.ProjectMetadataReader;
import io.github.mzmine.modules.visualization.projectmetadata.table.MetadataTable;
import io.github.mzmine.modules.visualization.projectmetadata.table.MetadataTableUtils;
import io.github.mzmine.modules.visualization.projectmetadata.table.columns.MetadataColumn;
import io.github.mzmine.parameters.parametertypes.MinimumSamplesFilter;
import io.github.mzmine.parameters.parametertypes.MinimumSamplesFilterConfig;
import io.github.mzmine.parameters.parametertypes.absoluterelative.AbsoluteAndRelativeInt;
import io.github.mzmine.project.ProjectService;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class BatchWizardCreateBatchChecker {

  private static final Logger logger = Logger.getLogger(
      BatchWizardCreateBatchChecker.class.getName());

  private final WizardSequence sequenceSteps;

  private final List<String> warnings = new ArrayList<>();
  private boolean warningsChecked;
  private final @Nullable File metadata;
  private final File[] dataFiles;
  private final boolean rsdQcFilter;
  private final @Nullable MetadataTable table;
  // only present if metadata loaded
  private final @NotNull Map<String, RawDataFile> nameFileMap;
  // only present if metadata loaded
  private final List<RawDataFile> rawFilesInMetadata;

  public BatchWizardCreateBatchChecker(WizardSequence sequenceSteps) {
    this.sequenceSteps = sequenceSteps;
    //
    final Optional<WizardStepParameters> importStep = sequenceSteps.get(DATA_IMPORT);
    metadata = getOptional(importStep, DataImportWizardParameters.metadataFile).orElse(null);

    // map to actual filenames that will be the name after import
    File[] importFiles = getValue(importStep, DataImportWizardParameters.fileNames);
    dataFiles = AllSpectralDataImportParameters.streamValidatedFiles(importFiles,
            VendorImportParameters.createFromPreferences())
        .map(ImportFile::importedFile).toArray(File[]::new);

    // qc filter needs qc samples by filename or by
    rsdQcFilter = sequenceSteps.get(FILTER).get().getValue(FilterWizardParameters.rsdQcFilter);

    table = readTable();
    nameFileMap = table == null ? Map.of() : MetadataTableUtils.matchFileNames(table, dataFiles);
    rawFilesInMetadata = List.copyOf(nameFileMap.values());
  }

  private @Nullable MetadataTable readTable() {
    if (metadata == null) {
      return null;
    }
    if (metadata.getName().isBlank()) {
      warnings.add("Metadata file name is empty.");
      warnings.add("");
      return null;
    }
    try {
      // use placeholders so that RawDataFiles do not need to be present.
      ProjectMetadataReader reader = new ProjectMetadataReader(ProjectService.getProject(), false,
          false, true);
      MetadataTable table = reader.readFile(metadata);

      if (!reader.getErrors().isEmpty()) {
        warnings.add("Issues when reading metadata file from path: " + metadata.getAbsolutePath());
        warnings.addAll(reader.getErrors());
        warnings.add("");
      }
      return table;
    } catch (Exception e) {
      warnings.add("Error reading metadata file: " + e.getMessage());
      warnings.add("");
      logger.log(Level.WARNING, "Error reading metadata file: " + e.getMessage(), e);
    }
    return null;
  }

  /**
   * Will open dialogs if needed
   *
   * @return true if all checks run
   */
  public boolean checks() {
    final List<String> messages = warnings();
    if (!messages.isEmpty()) {
      // continue? y/n
      return DialogLoggerUtil.showDialogYesNo("Warning", """
          %s
          Continue anyway?""".formatted(String.join("\n", messages)));
    }
    return true;
  }

  /**
   * Returns the warnings that native batch creation shows before it builds a queue.
   *
   * <p>The result is cached because reading metadata can be expensive and callers may first show
   * the warnings and then run {@link #checks()}.</p>
   */
  public @NotNull List<String> warnings() {
    if (!warningsChecked) {
      checkMetadataTableValid();
      checkSampleFilterValid();
      checkMinSamplesAnyGroup();
      checkRsdQcFilter();
      warningsChecked = true;
    }
    return warnings;
  }

  private void checkMetadataTableValid() {
    if (table == null) {
      return;
    }

    final List<String> missingInMetadata = new ArrayList<>();

    for (File file : dataFiles) {
      final RawDataFile raw = getRaw(file);
      if (raw == null) {
        missingInMetadata.add(file.getName());
      }
    }
    if (!missingInMetadata.isEmpty()) {
      warnings.add("The following files are not present in the metadata file: %s".formatted(
          String.join(", ", missingInMetadata)));
      warnings.add("");
    }
  }

  private RawDataFile getRaw(File file) {
    return nameFileMap.get(file.getName());
  }

  /**
   * If RSD QC filter active: Check QC samples available
   */
  private void checkRsdQcFilter() {
    if (!rsdQcFilter) {
      return;
    }

    // two files need to match the QC sample type. Runs before data and metadata are imported, so
    // the file name heuristic is all there is - the same one that seeds the metadata column later
    long rsdFilterMatched = Arrays.stream(dataFiles).map(f -> SampleType.guessFromName(f.getName()))
        .filter(type -> type == SampleType.QC).count();

    if (rsdFilterMatched >= 2 || (table != null && checkAtLeastTwoQcSampleInMetadataTable())) {
      return;
    }

    // qc issue
    warnings.add("""
        No QC samples found in the filenames or metadata file. Add _qc to the filename or define the metadata column as "%s" with value "%s".""".formatted(
        MetadataColumn.SAMPLE_TYPE_HEADER, SampleType.QC));
  }

  private void checkMinSamplesAnyGroup() {
    // also check
    var minSamplesAnyGroup = getOptional(sequenceSteps.get(FILTER),
        FilterWizardParameters.minNumberOfSamplesInAnyGroup);
    if (!minSamplesAnyGroup.active()) {
      return;
    }
    final MinimumSamplesFilterConfig config = minSamplesAnyGroup.value();

    if (table == null) {
      warnings.add(
          "Metadata file missing. To use %s (Filters tab), a metadata table needs to be imported. Define one in the Data tab.");
      warnings.add("");
      return;
    }
    final MetadataColumn<?> column = table.getColumnByName(config.columnName());

    if (column == null) {
      warnings.add("""
          Metadata column missing. To use using "%s" (Filters tab), the metadata file must contain a column named "%s".""".formatted(
          FilterWizardParameters.minNumberOfSamples.getName(), config.columnName()));
      warnings.add("");
      return;
    }

    try {
      final MinimumSamplesFilter filter = config.createFilter(rawFilesInMetadata, table);

      final int maxGroupSize = table.groupFilesByColumn(column).values().stream()
          .mapToInt(List::size).max().orElse(0);

      final AbsoluteAndRelativeInt minSamples = filter.minSamples();

      if (minSamples.getMaximumValue(maxGroupSize) > maxGroupSize) {
        final String error = """
            The minimum samples number of "%s" (Filters tab; %s) does not match the number of imported data files per group (max=%d). This may cause issues like empty feature lists.""".formatted(
            FilterWizardParameters.minNumberOfSamplesInAnyGroup.getName(), minSamples,
            maxGroupSize);
        warnings.add(error);
        warnings.add("");
      }
    } catch (Exception e) {
      logger.log(Level.WARNING, "Error creating filter for %s (Filters tab).".formatted(
          FilterWizardParameters.minNumberOfSamplesInAnyGroup.getName()));
    }
  }

  private boolean checkAtLeastTwoQcSampleInMetadataTable() {
    if (table == null) {
      return false;
    }

    int qcSamples = 0;

    // actually imported raw data files
    final MetadataColumn<String> sampleTypeColumn = table.getSampleTypeColumn();
    // the metadata value is authoritative - match it exactly (ignoring case), the same way the
    // RSD filter this check is about will match it
    final SampleTypeFilter qcFilter = SampleTypeFilter.qc();
    for (RawDataFile raw : nameFileMap.values()) {
      final String value = table.getValue(sampleTypeColumn, raw);
      if (qcFilter.matchesValue(value)) {
        qcSamples++;
      }
      if (qcSamples >= 2) {
        return true;
      }
    }
    return false;
  }

  /**
   *
   */
  private void checkSampleFilterValid() {
    int numFiles = dataFiles.length;

    var minSamples = getOrElse(sequenceSteps.get(FILTER), FilterWizardParameters.minNumberOfSamples,
        new AbsoluteAndRelativeInt(0, 0));
    if (minSamples.getMaximumValue(numFiles) > numFiles) {
      final String error = """
          The minimum samples of "%s" (Filters tab; %s) does not match the number of imported data files %d. This may cause issues like empty feature lists.""".formatted(
          FilterWizardParameters.minNumberOfSamples.getName(), minSamples, numFiles);
      warnings.add(error);
      warnings.add("");
    }
  }
}
