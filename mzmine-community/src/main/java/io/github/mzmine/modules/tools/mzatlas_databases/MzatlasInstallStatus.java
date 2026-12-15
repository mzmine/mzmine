package io.github.mzmine.modules.tools.mzatlas_databases;

import java.util.Arrays;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * How a release in an archive relates to the release of the same database that is installed
 * already. Version strings are free text and never decide precedence, so newer and older follow
 * the release dates: when each release was last updated ({@link MzatlasArchiveRelease#date()}).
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
   * The same release is installed: identical manifests.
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
   * @param release   a release in an archive
   * @param installed the installed release of the same database and schema major, or {@code null}
   *                  if there is none
   * @return the status of {@code release} against {@code installed}
   */
  public static @NotNull MzatlasInstallStatus of(@NotNull MzatlasArchiveRelease release,
      @Nullable MzatlasInstalledRelease installed) {
    if (installed == null) {
      return NEW;
    }
    if (Arrays.equals(release.manifest().bytes(), installed.manifest().bytes())) {
      return SAME;
    }
    // decision: releases without an update time in the manifest fall back to zip entry times,
    // which have a resolution of 2 s, so closer times count as equal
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
