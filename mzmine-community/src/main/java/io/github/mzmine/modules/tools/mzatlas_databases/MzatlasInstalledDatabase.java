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
 * An mzatlas database installed in a database folder: a {@code .mzatlas} file, or a subfolder with
 * a {@code manifest.json}.
 *
 * @param path     the {@code .mzatlas} file or the database subfolder
 * @param manifest the manifest of the database
 * @param date     the last update time from the manifest, or the manifest file time for older
 *                 databases without it
 */
public record MzatlasInstalledDatabase(@NotNull Path path, @NotNull MzatlasReleaseManifest manifest,
                                       @NotNull Instant date) {

  private static final Logger logger = Logger.getLogger(MzatlasInstalledDatabase.class.getName());

  /**
   * @return the database folder that holds this database
   */
  public @NotNull File folder() {
    return path.toAbsolutePath().getParent().toFile();
  }

  /**
   * @return the database id
   */
  public @NotNull String databaseId() {
    return manifest.databaseId();
  }

  /**
   * @return the database version
   */
  public @NotNull String databaseVersion() {
    return manifest.databaseVersion();
  }

  /**
   * Versions of a database with different schema versions are installed side by side, so each
   * mzmine version finds one it can read.
   *
   * @param other the manifest of another database, for example one to install
   * @return true if both have the same database id and schema, so installing {@code other}
   * replaces this one
   */
  public boolean isSameDatabaseFormat(@NotNull MzatlasReleaseManifest other) {
    return databaseId().equals(other.databaseId()) && manifest.schema() == other.schema();
  }

  /**
   * Finds the databases installed in database folders. Skips missing folders and unreadable
   * databases.
   *
   * @param folders the database folders, in the order the engine scans them
   * @return the databases, sorted by folder in the given order, then by path
   */
  public static @NotNull List<MzatlasInstalledDatabase> scan(@NotNull List<File> folders) {
    final List<MzatlasInstalledDatabase> releases = new ArrayList<>();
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
          releases.add(read(candidate));
        } catch (IOException e) {
          logger.log(Level.WARNING, "skipping the unreadable mzatlas database " + candidate, e);
        }
      }
    }
    return releases;
  }

  private static boolean isArchiveFile(@NotNull Path path) {
    return path.getFileName().toString().toLowerCase(Locale.ROOT)
        .endsWith("." + MzatlasArchive.EXTENSION) && Files.isRegularFile(path);
  }

  private static @NotNull MzatlasInstalledDatabase read(@NotNull Path path)
      throws IOException {
    if (isArchiveFile(path)) {
      final MzatlasArchiveRelease release = MzatlasArchive.readArchive(path.toFile());
      return new MzatlasInstalledDatabase(path, release.manifest(), release.date());
    }
    final Path manifest = path.resolve(MzatlasReleaseManifest.FILE_NAME);
    final MzatlasReleaseManifest parsed = MzatlasReleaseManifest.parse(
        Files.readAllBytes(manifest));
    return new MzatlasInstalledDatabase(path, parsed,
        parsed.updatedAtOr(Files.getLastModifiedTime(manifest).toInstant()));
  }
}
