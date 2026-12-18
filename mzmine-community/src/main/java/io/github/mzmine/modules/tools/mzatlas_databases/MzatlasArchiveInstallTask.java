package io.github.mzmine.modules.tools.mzatlas_databases;

import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.TaskStatus;
import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.jetbrains.annotations.NotNull;

/**
 * Installs the databases selected in the install dialog into one database folder, one after the
 * other ({@link MzatlasArchiveInstaller}). A database that fails does not stop the others.
 */
public class MzatlasArchiveInstallTask extends AbstractTask {

  private static final Logger logger = Logger.getLogger(MzatlasArchiveInstallTask.class.getName());

  private final @NotNull File folder;
  private final @NotNull List<MzatlasArchiveRelease> releases;
  private volatile @NotNull String description;
  private volatile double progress;

  /**
   * @param folder   the database folder; it must exist and be one of the configured folders
   * @param releases the releases to install, at most one per database id
   */
  public MzatlasArchiveInstallTask(@NotNull File folder,
      @NotNull List<MzatlasArchiveRelease> releases) {
    super(Instant.now(), "Install mzatlas databases");
    this.folder = folder;
    this.releases = List.copyOf(releases);
    this.description = "Install mzatlas databases into " + folder;
  }

  @Override
  public String getTaskDescription() {
    return description;
  }

  @Override
  public double getFinishedPercentage() {
    return progress;
  }

  @Override
  public void run() {
    setStatus(TaskStatus.PROCESSING);
    final MzatlasDatabasesHooks hooks = MzatlasDatabasesHooks.HOOKS.get();
    final List<MzatlasArchiveRelease> installed = new ArrayList<>();
    final List<String> failures = new ArrayList<>();
    final List<String> notes = new ArrayList<>();
    try {
      hooks.beforeInstall(folder, releases);
      final double total = Math.max(1,
          releases.stream().mapToLong(MzatlasArchiveRelease::sizeBytes).sum());
      long done = 0;
      for (final MzatlasArchiveRelease release : releases) {
        if (isCanceled()) {
          break;
        }
        final long before = done;
        try {
          MzatlasArchiveInstaller.install(release, folder.toPath(), (step, fraction) -> {
            description = step;
            progress = (before + fraction * release.sizeBytes()) / total;
          }, this::isCanceled);
          installed.add(release);
        } catch (CancellationException e) {
          break;
        } catch (IOException | RuntimeException e) {
          logger.log(Level.WARNING, "could not install mzatlas database " + release.databaseId()
              + " from " + release.archive(), e);
          failures.add(release.databaseId() + " " + release.databaseVersion() + ": "
              + e.getMessage());
        }
        done += release.sizeBytes();
      }
      notes.addAll(shadowingNotes(installed));
    } catch (RuntimeException e) {
      logger.log(Level.WARNING, "could not prepare the mzatlas database install", e);
      failures.add(e.getMessage());
    } finally {
      try {
        hooks.afterInstall(folder, List.copyOf(installed));
      } catch (RuntimeException e) {
        logger.log(Level.WARNING, "the mzatlas database view could not be updated", e);
      }
    }
    if (isCanceled()) {
      return;
    }
    final String summary = summary(installed, notes);
    if (!failures.isEmpty()) {
      error("Could not install " + String.join("; ", failures)
          + (installed.isEmpty() ? "" : "\n" + summary), null);
      return;
    }
    progress = 1;
    setStatus(TaskStatus.FINISHED);
    if (notes.isEmpty()) {
      DialogLoggerUtil.showInfoNotification("mzatlas databases installed", summary);
    } else {
      DialogLoggerUtil.showMessageDialog("mzatlas databases installed", false, summary);
    }
  }

  private @NotNull String summary(@NotNull List<MzatlasArchiveRelease> installed,
      @NotNull List<String> notes) {
    final String names = installed.stream()
        .map(release -> release.databaseId() + " " + release.databaseVersion())
        .collect(Collectors.joining(", "));
    final StringBuilder text = new StringBuilder(
        "Installed " + (names.isEmpty() ? "nothing" : names) + " into " + folder + ".");
    for (final String note : notes) {
      text.append("\n").append(note);
    }
    return text.toString();
  }

  /**
   * Finds installed databases that hide the new ones. The engine uses the first database folder
   * that holds a database, so a new version in a later folder is not used.
   *
   * @param installed the databases installed now
   * @return one message per hidden database
   */
  private @NotNull List<String> shadowingNotes(@NotNull List<MzatlasArchiveRelease> installed) {
    final List<File> earlier = new ArrayList<>();
    for (final File configured : MzatlasDatabasesParameters.configuredDirectories()) {
      if (configured.getAbsoluteFile().toPath().normalize()
          .equals(folder.getAbsoluteFile().toPath().normalize())) {
        break;
      }
      earlier.add(configured);
    }
    final List<MzatlasInstalledDatabase> present = MzatlasInstalledDatabase.scan(earlier);
    final List<String> notes = new ArrayList<>();
    for (final MzatlasArchiveRelease release : installed) {
      present.stream().filter(other -> other.isSameDatabaseFormat(release.manifest()))
          .findFirst().ifPresent(other -> {
            final String old = other.databaseId() + " " + other.databaseVersion();
            notes.add(old + " in " + other.folder() + " hides the new " + release.databaseId()
                + " " + release.databaseVersion() + ", because mzatlas uses the first database"
                + " folder that holds a database. Remove " + old
                + " from there or install into that folder.");
          });
    }
    return notes;
  }
}
