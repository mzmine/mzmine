package io.github.mzmine.modules.tools.mzatlas_databases;

import java.io.File;
import java.time.Instant;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The database release of an mzatlas database file ({@link MzatlasArchive}).
 *
 * @param archive          the dropped file, a {@code .mzatlas} or {@code .mzatlas.zip} file
 * @param manifest         the release manifest
 * @param manifestEntry    the entry name of the manifest in the {@code .mzatlas} file
 * @param componentEntries the entry name of each file in the {@code .mzatlas} file, by its path in
 *                         the manifest
 * @param compressedEntry  the entry of a {@code .mzatlas.zip} file that holds the {@code .mzatlas}
 *                         file, or {@code null} if {@code archive} is the {@code .mzatlas} file
 * @param date             when the release was last updated, as its manifest states; for older
 *                         releases without that, the time of the manifest entry
 * @param sizeBytes        the installed size: the size of the {@code .mzatlas} file
 * @param problem          why the release cannot be installed, or {@code null} if it can
 */
public record MzatlasArchiveRelease(@NotNull File archive, @NotNull MzatlasReleaseManifest manifest,
                                    @NotNull String manifestEntry,
                                    @NotNull Map<String, String> componentEntries,
                                    @Nullable String compressedEntry, @NotNull Instant date,
                                    long sizeBytes, @Nullable String problem) {

  /**
   * @param added another reason the release cannot be installed
   * @return this release with {@code added} after its other problems
   */
  public @NotNull MzatlasArchiveRelease withProblem(@NotNull String added) {
    final String combined = problem == null ? added : problem + "; " + added;
    return new MzatlasArchiveRelease(archive, manifest, manifestEntry, componentEntries,
        compressedEntry, date, sizeBytes, combined);
  }

  /**
   * @return the database id, also the name of the installed {@code <database_id>.mzatlas} file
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
