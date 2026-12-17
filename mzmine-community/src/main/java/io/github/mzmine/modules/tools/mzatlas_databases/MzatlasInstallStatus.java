package io.github.mzmine.modules.tools.mzatlas_databases;

import java.util.Arrays;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Status of a release in a database file compared to the installed database with the same id.
 * Newer and older follow the last update dates ({@link MzatlasArchiveRelease#date()}), since
 * version strings are free text.
 */
public enum MzatlasInstallStatus {
  /**
   * The database is not installed.
   */
  NEW,
  /**
   * A release built earlier is installed.
   */
  NEWER,
  /**
   * The same release is installed (identical manifest).
   */
  SAME,
  /**
   * A different release with the same date is installed.
   */
  DIFFERENT,
  /**
   * A release built later is installed.
   */
  OLDER;

  /**
   * Compares a release with the installed database.
   *
   * @param release   a release in a database file
   * @param installed the installed database with the same id and schema, or {@code null} if none
   * @return the status of {@code release} compared to {@code installed}
   */
  public static @NotNull MzatlasInstallStatus of(@NotNull MzatlasArchiveRelease release,
      @Nullable MzatlasInstalledDatabase installed) {
    if (installed == null) {
      return NEW;
    }
    if (Arrays.equals(release.manifest().bytes(), installed.manifest().bytes())) {
      return SAME;
    }
    // decision: without a date in the manifest, zip entry times are used. They have a resolution
    // of 2 s, so closer times count as equal.
    final long seconds = release.date().getEpochSecond() - installed.date().getEpochSecond();
    if (Math.abs(seconds) <= 2) {
      return DIFFERENT;
    }
    return seconds > 0 ? NEWER : OLDER;
  }

  @Override
  public String toString() {
    return switch (this) {
      case NEW -> "New";
      case NEWER -> "Update (newer)";
      case SAME -> "Same release (reinstall)";
      case DIFFERENT -> "Different release, same date";
      case OLDER -> "Older than installed";
    };
  }
}
