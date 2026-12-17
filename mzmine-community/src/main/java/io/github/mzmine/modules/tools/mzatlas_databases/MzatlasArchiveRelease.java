package io.github.mzmine.modules.tools.mzatlas_databases;

import java.io.File;
import java.time.Instant;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * One version (release) of an mzatlas database, read from a database file
 * ({@link MzatlasArchive}).
 *
 * @param archive          the database file, a {@code .mzatlas} or {@code .mzatlas.zip} file
 * @param manifest         the release manifest
 * @param manifestEntry    the zip entry name of the manifest in the {@code .mzatlas} file
 * @param componentEntries the zip entry name of each file listed in the manifest, by its path in
 *                         the manifest
 * @param compressedEntry  the entry name of the {@code .mzatlas} file in a {@code .mzatlas.zip}
 *                         file, or {@code null} if {@code archive} is a {@code .mzatlas} file
 * @param date             the last update time from the manifest, or the time of the manifest
 *                         entry if the manifest has none
 * @param sizeBytes        the size of the {@code .mzatlas} file, which is also the installed size
 * @param problem          why the release cannot be installed, or {@code null} if it can
 */
public record MzatlasArchiveRelease(@NotNull File archive, @NotNull MzatlasReleaseManifest manifest,
                                    @NotNull String manifestEntry,
                                    @NotNull Map<String, String> componentEntries,
                                    @Nullable String compressedEntry, @NotNull Instant date,
                                    long sizeBytes, @Nullable String problem) {

  /**
   * Returns a copy of this release with another reason why it cannot be installed.
   *
   * @param added the reason to add
   * @return a copy with {@code added} appended to the existing problems
   */
  public @NotNull MzatlasArchiveRelease withProblem(@NotNull String added) {
    final String combined = problem == null ? added : problem + "; " + added;
    return new MzatlasArchiveRelease(archive, manifest, manifestEntry, componentEntries,
        compressedEntry, date, sizeBytes, combined);
  }

  /**
   * @return the database id
   */
  public @NotNull String databaseId() {
    return manifest.databaseId();
  }

  /**
   * @return the release version
   */
  public @NotNull String databaseVersion() {
    return manifest.databaseVersion();
  }

  /**
   * @return true if the release can be installed
   */
  public boolean isInstallable() {
    return problem == null;
  }

  /**
   * @return true if installing unpacks a {@code .mzatlas.zip} file
   */
  public boolean isCompressed() {
    return compressedEntry != null;
  }
}
