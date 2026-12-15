package io.github.mzmine.modules.tools.mzatlas_databases;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * One release in the archive install dialog ({@link MzatlasArchiveInstallDialog}): whether it is
 * selected, and how it relates to the release installed already.
 */
public final class MzatlasArchiveInstallRow {

  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
      .withZone(ZoneId.systemDefault());
  private static final double BYTES_PER_GIGABYTE = 1024d * 1024 * 1024;

  private final @NotNull MzatlasArchiveRelease release;
  private final @Nullable MzatlasInstalledRelease installed;
  private final @NotNull MzatlasInstallStatus status;
  private final BooleanProperty selected;

  /**
   * @param release   the release in an archive
   * @param installed the release of the same database and schema major the engine uses now (the
   *                  first database folder holding it), or {@code null} if it is not installed
   */
  public MzatlasArchiveInstallRow(@NotNull MzatlasArchiveRelease release,
      @Nullable MzatlasInstalledRelease installed) {
    this.release = release;
    this.installed = installed;
    this.status = MzatlasInstallStatus.of(release, installed);
    // decision: every installable release is selected at first
    this.selected = new SimpleBooleanProperty(release.isInstallable());
  }

  /**
   * Create the rows of the dialog.
   *
   * @param releases  the releases of the dropped archives
   * @param installed the releases installed in the database folders, in the engine's order
   * @return one row per release
   */
  public static @NotNull List<MzatlasArchiveInstallRow> of(
      @NotNull List<MzatlasArchiveRelease> releases,
      @NotNull List<MzatlasInstalledRelease> installed) {
    return releases.stream().map(release -> new MzatlasArchiveInstallRow(release,
        installed.stream().filter(present -> present.isSameDatabaseFormat(release.manifest()))
            .findFirst().orElse(null))).toList();
  }

  /**
   * @return the release in the archive
   */
  public @NotNull MzatlasArchiveRelease release() {
    return release;
  }

  /**
   * @return the installed release of the same database and schema major, or {@code null}
   */
  public @Nullable MzatlasInstalledRelease installed() {
    return installed;
  }

  /**
   * @return how the release relates to the installed one
   */
  public @NotNull MzatlasInstallStatus status() {
    return status;
  }

  /**
   * @return whether the release is selected for installation
   */
  public @NotNull BooleanProperty selectedProperty() {
    return selected;
  }

  /**
   * @return the status shown in the dialog: why the release cannot be installed, or its status
   */
  public @NotNull String statusText() {
    final String problem = release.problem();
    return problem != null ? "Cannot install: " + problem : status.toString();
  }

  /**
   * @return the installed release as version, date, and folder, or an empty string
   */
  public @NotNull String installedText() {
    if (installed == null) {
      return "";
    }
    return installed.databaseVersion() + " (" + formatDate(installed.date()) + ") in "
        + installed.folder().getAbsolutePath();
  }

  /**
   * @param date a release date
   * @return the date in local time, to the minute
   */
  public static @NotNull String formatDate(@NotNull Instant date) {
    return DATE.format(date);
  }

  /**
   * @param bytes a size in bytes
   * @return the size in GB as file managers show it (1 GB = 1024³ bytes)
   */
  public static double gigabytes(long bytes) {
    return bytes / BYTES_PER_GIGABYTE;
  }
}
