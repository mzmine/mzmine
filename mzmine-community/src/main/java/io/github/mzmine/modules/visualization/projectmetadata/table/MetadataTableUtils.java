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

package io.github.mzmine.modules.visualization.projectmetadata.table;

import static io.github.mzmine.util.files.FileAndPathUtil.eraseFormat;

import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.modules.dataprocessing.norm_rtcalibration2.FileHasNoRunDateException;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportParameters;
import io.github.mzmine.modules.visualization.projectmetadata.table.InterpolationWeights.InterpolationWeight;
import io.github.mzmine.modules.visualization.projectmetadata.table.columns.DateMetadataColumn;
import io.github.mzmine.modules.visualization.projectmetadata.table.columns.MetadataColumn;
import io.github.mzmine.project.ProjectService;
import java.io.File;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class MetadataTableUtils {

  private static final Logger logger = Logger.getLogger(MetadataTableUtils.class.getName());

  /**
   * Only maps files that actually have a raw data file in metadata table
   *
   * @param table     metadata table
   * @param dataFiles data files that may be already loaded or will be loaded. Remember to apply
   *                  {@link AllSpectralDataImportParameters#streamValidatedFiles(File[])} if the
   *                  files are not yet loaded to use the actually loaded file
   * @return a map of all dataFiles that have an entry in the table, key is the dataFiles.getName
   */
  @NotNull
  public static Map<String, RawDataFile> matchFileNames(MetadataTable table, File[] dataFiles) {
    final Map<String, RawDataFile> nameMap = HashMap.newHashMap(dataFiles.length);

    // create map of names as they may be full names with format or without
    // raw files may be placeholders here
    final List<RawDataFile> rawFiles = table.getRawDataFilesUnsorted();

    // check for files missing in metadata
    List<String> filesMissingInTable = new ArrayList<>();
    for (File file : dataFiles) {
      // match with the same method that is used during metadata import and raw file matching
      final Optional<RawDataFile> actualFile = rawFiles.stream()
          .filter(raw -> matchesFilename(file.getName(), raw)).findFirst();

      actualFile.ifPresent(raw -> nameMap.put(file.getName(), raw));
    }

    return nameMap;
  }

  /**
   * @param table     metadata table
   * @param dataFiles data files that may be already loaded or will be loaded. Remember to apply
   *                  {@link AllSpectralDataImportParameters#streamValidatedFiles(File[])} if the
   *                  files are not yet loaded to use the actually loaded file
   * @return list of error messages
   */
  @NotNull
  public static List<String> checkTableAgainstFiles(MetadataTable table, File[] dataFiles) {
    List<String> errors = new ArrayList<>();

    // create map of names as they may be full names with format or without
    // raw files may be placeholders here
    final List<RawDataFile> rawFiles = table.getRawDataFilesUnsorted();

    // check for files missing in metadata
    List<String> filesMissingInTable = new ArrayList<>();
    for (File file : dataFiles) {
      // match with the same method that is used during metadata import and raw file matching
      final Optional<RawDataFile> actualFile = rawFiles.stream()
          .filter(raw -> matchesFilename(file.getName(), raw)).findFirst();

      if (actualFile.isEmpty()) {
        filesMissingInTable.add(file.getName());
      }
    }
    if (!filesMissingInTable.isEmpty()) {
      errors.add("Low severity warning: The following files are not present in the metadata table: "
          + String.join(", ", filesMissingInTable));
    }

    // do not check if all rows in the table are actually imported.
    // metadata table may be longer than actual data import list

    return errors;
  }

  /**
   * Logic to match the a name against the {@link RawDataFile#getName()}. This is used to match
   * metadata to raw files
   */
  public static boolean matchesFilename(final @Nullable String name, @NotNull RawDataFile raw) {
    if (name == null) {
      return false;
    }
    final String target = raw.getName();
    final String noFormatName = eraseFormat(name).trim();

    return name.equalsIgnoreCase(target) || name.equalsIgnoreCase(eraseFormat(target))
        || noFormatName.equalsIgnoreCase(target) || noFormatName.equalsIgnoreCase(
        eraseFormat(target));
  }

  public static @Nullable RawDataFile getPreviousRun(@NotNull RawDataFile file,
      @NotNull Collection<@NotNull RawDataFile> otherFiles, @NotNull MetadataTable metadata) {
    final LocalDateTime runDate = MetadataTableUtils.getRunDate(metadata, file);
    if (runDate == null) {
      throw new FileHasNoRunDateException(file);
    }

    long minPreviousRun = Long.MIN_VALUE;
    RawDataFile previousRun = null;

    for (final RawDataFile thatFile : otherFiles) {
      final LocalDateTime thatDate = MetadataTableUtils.getRunDate(metadata, thatFile);
      if (thatDate == null) {
        continue;
      }

      final long diff = runDate.until(thatDate, ChronoUnit.NANOS);
      if (diff < 0 && diff > minPreviousRun) {
        minPreviousRun = diff;
        previousRun = thatFile;
      }
    }

    return previousRun;
  }

  public static @Nullable RawDataFile getNextRun(@NotNull RawDataFile file,
      @NotNull Collection<@NotNull RawDataFile> otherFiles, @NotNull MetadataTable metadata) {
    final DateMetadataColumn runDateColumn = metadata.getRunDateColumn();
    final LocalDateTime runDate = MetadataTableUtils.getRunDate(metadata, file);
    if (runDate == null) {
      throw new FileHasNoRunDateException(file);
    }

    long minNextRun = Long.MAX_VALUE;
    RawDataFile nextRun = null;

    for (RawDataFile thatFile : otherFiles) {
      final LocalDateTime thatDate = MetadataTableUtils.getRunDate(metadata, thatFile);
      if (thatDate == null) {
        continue;
      }

      final long diff = runDate.until(thatDate, ChronoUnit.NANOS);
      if (diff > 0 && diff < minNextRun) {
        minNextRun = diff;
        nextRun = thatFile;
      }
    }

    return nextRun;
  }

  /**
   * Finds the two closest reference files. If a reference is only available on one side of the
   * acquisition, only this side will be returned. This allows for warnings and to either fully stop
   * normalization or to base it 100% on this one sided reference.
   *
   * @param fileToInterpolate The file to search the closest reference files for
   * @param referenceFiles    The reference files.
   * @param metadata          The current metadata table.
   * @return {@link InterpolationWeights} for the two neighbouring files.
   * @throws FileHasNoRunDateException, if a file that shall be interpolated has no run date.
   * @throws IllegalStateException,     if no previous or next run could be found.
   */
  public static @NotNull InterpolationWeights extractAcquisitionDateInterpolationWeights(
      @NotNull final RawDataFile fileToInterpolate,
      @NotNull List<@NotNull RawDataFile> referenceFiles, @NotNull MetadataTable metadata) {
    final LocalDateTime runDate = MetadataTableUtils.getRunDate(metadata, fileToInterpolate);
    if (runDate == null) {
      throw new FileHasNoRunDateException(fileToInterpolate);
    }

    RawDataFile nextRun = getNextRun(fileToInterpolate, referenceFiles, metadata);
    RawDataFile previousRun = getPreviousRun(fileToInterpolate, referenceFiles, metadata);

    if (nextRun == null && previousRun == null) {
      throw new IllegalStateException("""
          Neither previous or next reference run found for sample "%s" in %d reference files. Cannot normalize that file. \
          Remove from processing or provide appropriate reference samples for normalization.""".formatted(
          fileToInterpolate.getName(), referenceFiles.size()));
    } else // only next run is found
      // only next run is found
      if (nextRun != null && previousRun != null) {
        final LocalDateTime previousRunDate = MetadataTableUtils.getRunDate(metadata, previousRun);
        final LocalDateTime nextRunDate = MetadataTableUtils.getRunDate(metadata, nextRun);

        final long totalTimeDistance = Math.abs(
            previousRunDate.until(nextRunDate, ChronoUnit.SECONDS));
        final double previousWeight =
            (double) Math.abs(runDate.until(nextRunDate, ChronoUnit.SECONDS)) / totalTimeDistance;
        final double nextRunWeight =
            (double) Math.abs(runDate.until(previousRunDate, ChronoUnit.SECONDS))
                / totalTimeDistance;
        // binary
        return InterpolationWeights.create(new InterpolationWeight(previousRun, previousWeight),
            new InterpolationWeight(nextRun, nextRunWeight));
      } else {
        // only one is not null so create single interpolation weights
        return InterpolationWeights.createSingle(Objects.requireNonNullElse(previousRun, nextRun));
      }
  }

  /**
   * Get the run date from the file or the metadata table or null if none provide a run date.
   */
  public static @Nullable LocalDateTime getRunDate(@NotNull MetadataTable metadata,
      @NotNull RawDataFile file) {
    LocalDateTime runDate = file.getStartTimeStamp();
    runDate = runDate == null ? metadata.getValue(metadata.getRunDateColumn(), file) : runDate;
    return runDate;
  }

  /**
   * Get the run date from the file or the metadata table or null if none provide a run date.
   */
  public static @Nullable LocalDateTime getRunDate(@NotNull RawDataFile file) {
    return getRunDate(ProjectService.getMetadata(), file);
  }

  /**
   * Converts the values of one column to the type of another column. Values that cannot be
   * converted are logged and left out.
   *
   * @param source the column of the values
   * @param target defines the type of the returned values
   * @param values file to value mapping of the source column
   * @param <S>    type of the source column
   * @param <T>    type of the target column
   * @return the values that match the type of the target column
   */
  @SuppressWarnings("unchecked")
  static <S, T> @NotNull Map<RawDataFile, T> convertValues(final @NotNull MetadataColumn<S> source,
      final @NotNull MetadataColumn<T> target, final @NotNull Map<RawDataFile, Object> values) {
    if (source.getType() == target.getType()) {
      return (Map<RawDataFile, T>) values;
    }

    final Map<RawDataFile, T> converted = HashMap.newHashMap(values.size());
    final List<String> skipped = new ArrayList<>();
    values.forEach((file, value) -> {
      final String text = source.toText((S) value);
      final T typed = target.convertOrElse(text, null);
      if (typed != null) {
        converted.put(file, typed);
      } else if (!text.isBlank()) {
        skipped.add("%s: %s".formatted(file.getName(), text));
      }
    });
    if (!skipped.isEmpty()) {
      logger.warning(
          "Skipped %d metadata values that do not match the type %s of the existing column %s: %s".formatted(
              skipped.size(), target.getType(), target.getTitle(), String.join(", ", skipped)));
    }
    return converted;
  }
}
