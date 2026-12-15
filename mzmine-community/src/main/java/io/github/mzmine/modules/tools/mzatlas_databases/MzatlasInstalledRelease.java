package io.github.mzmine.modules.tools.mzatlas_databases;

import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;

/**
 * A release installed in a database folder: a {@code .mzatlas} file, or a subfolder holding a
 * {@code manifest.json}.
 *
 * @param folder   the database folder
 * @param path     the {@code .mzatlas} file or the release folder
 * @param manifest the installed manifest
 * @param date     when the release was last updated, as its manifest states; for older releases
 *                 without that, the time of the manifest
 */
public record MzatlasInstalledRelease(@NotNull File folder, @NotNull Path path,
                                      @NotNull MzatlasReleaseManifest manifest,
                                      @NotNull Instant date) {

  private static final Logger logger = Logger.getLogger(MzatlasInstalledRelease.class.getName());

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
   * Releases of one database in different schema majors stay side by side, one per major, so each
   * mzmine version finds the release its engine reads (mzatlas doc 07 §4).
   *
   * @param other the manifest of another release, for example one to install
   * @return true if both are releases of the same database and schema major, so installing
   * {@code other} replaces this release
   */
  public boolean isSameDatabaseFormat(@NotNull MzatlasReleaseManifest other) {
    return databaseId().equals(other.databaseId()) && manifest.schema() == other.schema();
  }

  /**
   * Find the releases installed in database folders. Folders that do not exist and unreadable
   * releases are skipped.
   *
   * @param folders the database folders, in the order the engine scans them
   * @return the releases, by folder in the given order, by path within a folder
   */
  public static @NotNull List<MzatlasInstalledRelease> scan(@NotNull List<File> folders) {
    final List<MzatlasInstalledRelease> releases = new ArrayList<>();
    for (final File folder : folders) {
      if (!folder.isDirectory()) {
        continue;
      }
      final List<Path> candidates = new ArrayList<>();
      try (DirectoryStream<Path> children = Files.newDirectoryStream(folder.toPath())) {
        for (final Path child : children) {
          if (Files.isRegularFile(child.resolve(MzatlasReleaseManifest.FILE_NAME))
              || isArchiveFile(child)) {
            candidates.add(child);
          }
        }
      } catch (IOException e) {
        logger.log(Level.WARNING, "cannot list the mzatlas database folder " + folder, e);
        continue;
      }
      candidates.sort(null);
      for (final Path candidate : candidates) {
        try {
          releases.add(read(folder, candidate));
        } catch (IOException e) {
          logger.log(Level.WARNING, "skipping the unreadable mzatlas release " + candidate, e);
        }
      }
    }
    return releases;
  }

  private static boolean isArchiveFile(@NotNull Path path) {
    return path.getFileName().toString().toLowerCase(Locale.ROOT)
        .endsWith("." + MzatlasArchive.EXTENSION) && Files.isRegularFile(path);
  }

  private static @NotNull MzatlasInstalledRelease read(@NotNull File folder, @NotNull Path path)
      throws IOException {
    if (isArchiveFile(path)) {
      final MzatlasArchiveRelease release = MzatlasArchive.readArchive(path.toFile());
      return new MzatlasInstalledRelease(folder, path, release.manifest(), release.date());
    }
    final Path manifest = path.resolve(MzatlasReleaseManifest.FILE_NAME);
    final MzatlasReleaseManifest parsed = MzatlasReleaseManifest.parse(
        Files.readAllBytes(manifest));
    return new MzatlasInstalledRelease(folder, path, parsed,
        parsed.updatedAtOr(Files.getLastModifiedTime(manifest).toInstant()));
  }
}
