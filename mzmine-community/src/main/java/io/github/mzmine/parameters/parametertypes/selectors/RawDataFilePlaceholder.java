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

package io.github.mzmine.parameters.parametertypes.selectors;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.MassList;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.RawFileWarning;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.FeatureList.FeatureListAppliedMethod;
import io.github.mzmine.datamodel.features.ModularDataModel;
import io.github.mzmine.datamodel.otherdetectors.OtherDataFile;
import io.github.mzmine.modules.io.projectload.version_3_0.CONST;
import io.github.mzmine.util.MemoryMapStorage;
import io.github.mzmine.util.XMLUtils;
import java.awt.Color;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import javafx.beans.property.ObjectProperty;
import javafx.collections.ObservableList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Element;

/**
 * Keeps a {@link WeakReference} to {@link RawDataFile} and its name and file hashcode to find the
 * raw file in the project in case it is not in the weak reference
 */
public class RawDataFilePlaceholder implements RawDataFile {

  private WeakReference<RawDataFile> weakRawRef;
  private final String name;
  private final String absPath;
  @Nullable
  private final Integer fileHashCode;

  public RawDataFilePlaceholder(@NotNull final RawDataFile file) {
    weakRawRef = new WeakReference<>(file);
    name = file.getName();
    absPath = file.getAbsolutePath();
    if (file instanceof RawDataFilePlaceholder rfp) {
      if (rfp.fileHashCode == null) {
        fileHashCode = null;
      } else {
        fileHashCode = rfp.fileHashCode;
      }
    } else {
      fileHashCode = file.hashCode();
    }
  }

  public RawDataFilePlaceholder(@NotNull String name, @Nullable String absPath) {
    this(name, absPath, null);
  }

  public RawDataFilePlaceholder(@NotNull String name, @Nullable String absPath,
      @Nullable Integer fileHashCode) {
    weakRawRef = new WeakReference<>(null);
    this.name = name;
    this.absPath = absPath;
    this.fileHashCode = fileHashCode;
  }

  @NotNull
  public static RawDataFilePlaceholder[] of(@Nullable RawDataFile[] raws) {
    if (raws == null) {
      return new RawDataFilePlaceholder[0];
    }
    RawDataFilePlaceholder[] placeholders = new RawDataFilePlaceholder[raws.length];
    for (int i = 0; i < raws.length; i++) {
      RawDataFile raw = raws[i];
      if (raw instanceof RawDataFilePlaceholder ph) {
        placeholders[i] = ph;
      } else {
        placeholders[i] = new RawDataFilePlaceholder(raw);
      }
    }
    return placeholders;
  }

  public @Nullable Integer getFileHashCode() {
    return fileHashCode;
  }

  public void saveToXML(final @NotNull Element xmlElement) {
    xmlElement.setAttribute(CONST.XML_RAW_FILE_NAME_ELEMENT, getName());

    final String absolutePath = getAbsolutePath();
    if (absolutePath != null) {
      xmlElement.setAttribute(CONST.XML_RAW_FILE_PATH_ELEMENT, absolutePath);
    }

  }

  public static @NotNull RawDataFilePlaceholder loadFromXML(final @NotNull Element xmlElement) {
    final String rawFileName = XMLUtils.requireAttribute(xmlElement,
        CONST.XML_RAW_FILE_NAME_ELEMENT);
    final String rawFilePath = xmlElement.getAttribute(CONST.XML_RAW_FILE_PATH_ELEMENT);

    final String pathOrNull = rawFilePath == null || rawFilePath.isBlank() ? null : rawFilePath;
    return new RawDataFilePlaceholder(rawFileName, pathOrNull, null);
  }

  /**
   * @param project the raw data file is searched in this project
   * @return The first matching raw data file of the project.
   */
  @Nullable
  public RawDataFile getMatchingFile(@NotNull final MZmineProject project) {
    // must filter for null as findFirst throws npe otherwise
    return streamMatchingFiles(project, new RawDataFilePlaceholder[]{this}).filter(Objects::nonNull)
        .findFirst().orElse(null);
  }

  public boolean matches(@Nullable final RawDataFile file) {
    return file != null && file.getName().equals(name) && (absPath == null || Objects.equals(
        absPath, file.getAbsolutePath())) && (fileHashCode == null || Objects.equals(fileHashCode,
        file.hashCode()));
  }

  /**
   * Matching raw data files. May contain null if a file was not found. This points to files being
   * removed from the project.
   *
   * @param project the raw data files are searched in this project
   * @return of matching raw data files. null for missing files.
   */
  public static @NotNull Stream<@Nullable RawDataFile> streamMatchingFiles(
      @NotNull final MZmineProject project,
      @NotNull RawDataFilePlaceholder @Nullable [] placeholders) {
    if (placeholders == null) {
      return Stream.empty();
    }

    // get all files once
    final List<RawDataFile> allFiles = project.getCurrentRawDataFiles();
    final Set<RawDataFile> projectFiles = Collections.newSetFromMap(new IdentityHashMap<>());
    projectFiles.addAll(allFiles);

    // find all raw files and use the same allFiles instance
    return Arrays.stream(placeholders)
        .map(placeholder -> {
          final RawDataFile direct = placeholder.weakRawRef.get();
          // decision: a referenced file of another project, e.g., a replaced project, does not match
          if (direct != null && projectFiles.contains(direct)) {
            return direct;
          }
          // find in all files
          for (RawDataFile file : allFiles) {
            if (placeholder.matches(file)) {
              return file;
            }
          }
          return null; // missing file
        });
  }

  /**
   * Matching raw data files. May contain null if a file was not found. This points to files being
   * removed from the project.
   *
   * @return array of matching raw data files. null for missing files.
   */
  public static @Nullable RawDataFile @NotNull [] getMatchingFilesNullable(
      @NotNull final MZmineProject project,
      @NotNull RawDataFilePlaceholder @Nullable [] placeholders) {
    return streamMatchingFiles(project, placeholders).toArray(RawDataFile[]::new);
  }

  /**
   * Non null matching raw data files. This may be an empty array if no data file is in memory
   *
   * @return array of matching raw data files. null filtered
   */
  public static @NotNull RawDataFile @NotNull [] getMatchingFilesFilterNull(
      @NotNull final MZmineProject project,
      @NotNull RawDataFilePlaceholder @Nullable [] placeholders) {
    return streamMatchingFiles(project, placeholders).filter(Objects::nonNull)
        .toArray(RawDataFile[]::new);
  }

  @Override
  public String toString() {
    return name;
  }

  @Override
  public @NotNull String getName() {
    return name;
  }

  @Override
  public @Nullable String getAbsolutePath() {
    return absPath;
  }

  @Override
  public int getNumOfScans() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public int getNumOfScans(int msLevel) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public int getMaxCentroidDataPoints() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public int getMaxRawDataPoints() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull int[] getMSLevels() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull List<Scan> getScanNumbers(int msLevel) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull Scan[] getScanNumbers(int msLevel, @NotNull Range<Float> rtRange) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public Scan binarySearchClosestScan(float rt, int mslevel) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public Scan binarySearchClosestScan(float rt) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public int binarySearchClosestScanIndex(final float rt) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public int binarySearchClosestScanIndex(final float rt, final int mslevel) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull Range<Double> getDataMZRange() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public boolean isContainsZeroIntensity() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public boolean isContainsEmptyScans() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull List<RawFileWarning> getWarnings() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public MassSpectrumType getSpectraType() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull Range<Float> getDataRTRange() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull Range<Double> getDataMZRange(int msLevel) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull Range<Float> getDataRTRange(Integer msLevel) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public double getDataMaxBasePeakIntensity(int msLevel) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public double getDataMaxTotalIonCurrent(int msLevel) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull List<PolarityType> getDataPolarity() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public Color getColorAWT() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public javafx.scene.paint.Color getColor() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public void setColor(javafx.scene.paint.Color color) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public ObjectProperty<javafx.scene.paint.Color> colorProperty() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public void close() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @Nullable MemoryMapStorage getMemoryMapStorage() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public void addScan(Scan newScan) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull ObservableList<Scan> getScans() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public void applyMassListChanged(Scan scan, MassList old, MassList masses) {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull ObservableList<FeatureListAppliedMethod> getAppliedMethods() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull ModularDataModel getFileMetadata() {
    throw new UnsupportedOperationException(
        "This class is only to be used in the RawDataFilesSelection and does not support the required operation.");
  }

  @Override
  public @NotNull List<OtherDataFile> getOtherDataFiles() {
    // decision: no project available here, only use the referenced file
    final RawDataFile file = weakRawRef.get();
    if (file != null) {
      return file.getOtherDataFiles();
    }
    return List.of();
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    RawDataFilePlaceholder that = (RawDataFilePlaceholder) o;
    return Objects.equals(getName(), that.getName()) && Objects.equals(absPath, that.absPath)
        && Objects.equals(fileHashCode, that.fileHashCode);
  }

  @Override
  public int hashCode() {
    return Objects.hash(getName(), absPath, fileHashCode);
  }
}
