package io.github.mzmine.modules.tools.mzatlas_databases;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.ObjDoubleConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.jetbrains.annotations.NotNull;

/**
 * Installs the release of an mzatlas database file into a database folder as
 * {@code <folder>/<database_id>.f<schema>.mzatlas} ({@link #installedPath}). A {@code .mzatlas}
 * file is copied and a {@code .mzatlas.zip} file unpacked into {@code <folder>/.staging/}; the
 * copy must hold the release that was read from the dropped file, and every file in it must match
 * the SHA-256 in the manifest. Then every release of the same database and schema major in the
 * folder (a {@code .mzatlas} file or a release folder) is moved into {@code .backup/} and the copy
 * is renamed into place; releases in other majors stay for other mzmine versions. On failure the
 * previous releases are restored. {@code .staging/} and {@code .backup/} are folders without a
 * manifest, and a staged copy does not end in {@code .mzatlas}, so neither is listed as a release.
 * Whatever holds the files of a replaced release open must release them first
 * ({@link MzatlasDatabasesHooks#beforeInstall}).
 */
public final class MzatlasArchiveInstaller {

  private static final Logger logger = Logger.getLogger(MzatlasArchiveInstaller.class.getName());

  static final String STAGING_DIR = ".staging";
  static final String BACKUP_DIR = ".backup";
  /**
   * Free space kept beyond the release size for file system overhead.
   */
  private static final long FREE_SPACE_MARGIN = 64L << 20;
  private static final int BUFFER = 1 << 20;
  /**
   * Windows releases a just-unmapped file with a delay; renames retry for about five seconds.
   */
  private static final int MOVE_ATTEMPTS = 20;
  private static final long MOVE_RETRY_MILLIS = 250;

  private MzatlasArchiveInstaller() {
  }

  /**
   * Install one release into a database folder, replacing the releases of the same database
   * there.
   *
   * @param release  the release to install
   * @param folder   the database folder; it must exist
   * @param progress receives a description and the progress of this release in {@code [0, 1]}
   * @param canceled polled while copying and checking; when true the install stops and cleans up
   * @throws IOException           if the release cannot be installed; the folder is as before
   * @throws CancellationException if {@code canceled} turned true; the folder is as before
   */
  public static void install(@NotNull MzatlasArchiveRelease release, @NotNull Path folder,
      @NotNull ObjDoubleConsumer<String> progress, @NotNull BooleanSupplier canceled)
      throws IOException {
    final String id = release.databaseId();
    if (release.problem() != null) {
      throw new IOException(id + ": " + release.problem());
    }
    if (!Files.isDirectory(folder)) {
      throw new IOException("the database folder " + folder + " does not exist");
    }
    checkFreeSpace(folder, release.sizeBytes());

    final Path stagingRoot = folder.resolve(STAGING_DIR);
    final Path staging = stagingRoot.resolve(id + "-" + UUID.randomUUID() + ".partial");
    // copying and checking each read the whole file
    final Steps steps = new Steps(id, 2d * Math.max(1, release.sizeBytes()), progress, canceled);
    try {
      Files.createDirectories(stagingRoot);
      copy(release, staging, steps);
      check(release, staging, steps);
    } catch (IOException | RuntimeException e) {
      try {
        Files.deleteIfExists(staging);
      } catch (IOException cleanup) {
        e.addSuppressed(cleanup);
      }
      deleteIfEmpty(stagingRoot);
      throw e;
    }

    progress.accept("Activating " + id + " " + release.databaseVersion(), 1);
    activate(folder, release.manifest(), staging);
    deleteIfEmpty(stagingRoot);
    logger.info(() -> "installed mzatlas database " + id + " " + release.databaseVersion()
        + " from " + release.archive() + " into " + folder);
  }

  /**
   * The file name carries the schema major, so releases of one database in several formats stay
   * side by side and each mzmine version's engine finds the one it reads. Only the engine's
   * discovery reads the manifest; the name itself means nothing to it.
   *
   * @param folder   a database folder
   * @param manifest the manifest of a release
   * @return where the release is installed in {@code folder}:
   * {@code <database_id>.f<schema>.mzatlas}
   */
  public static @NotNull Path installedPath(@NotNull Path folder,
      @NotNull MzatlasReleaseManifest manifest) {
    return folder.resolve(
        manifest.databaseId() + ".f" + manifest.schema() + "." + MzatlasArchive.EXTENSION);
  }

  private static void checkFreeSpace(@NotNull Path folder, long sizeBytes) throws IOException {
    final long usable = Files.getFileStore(folder).getUsableSpace();
    if (usable < sizeBytes + FREE_SPACE_MARGIN) {
      throw new IOException(
          "not enough free space in %s: %.2f GB needed, %.2f GB free".formatted(folder,
              MzatlasArchiveInstallRow.gigabytes(sizeBytes + FREE_SPACE_MARGIN),
              MzatlasArchiveInstallRow.gigabytes(usable)));
    }
  }

  /**
   * Copy the {@code .mzatlas} file, or unpack it from its {@code .mzatlas.zip} file, to
   * {@code target}.
   */
  private static void copy(@NotNull MzatlasArchiveRelease release, @NotNull Path target,
      @NotNull Steps steps) throws IOException {
    final String compressedEntry = release.compressedEntry();
    if (compressedEntry == null) {
      try (InputStream in = Files.newInputStream(release.archive().toPath())) {
        transfer(in, target, "Copying", steps);
      }
    } else {
      try (ZipFile zip = new ZipFile(release.archive()); InputStream in = zip.getInputStream(
          entry(zip, compressedEntry))) {
        transfer(in, target, "Unpacking", steps);
      }
    }
    if (Files.size(target) != release.sizeBytes()) {
      throw new IOException(release.archive().getName() + " changed since it was read");
    }
  }

  private static void transfer(@NotNull InputStream in, @NotNull Path target,
      @NotNull String step, @NotNull Steps steps) throws IOException {
    try (OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW,
        StandardOpenOption.WRITE)) {
      final byte[] buffer = new byte[BUFFER];
      int read;
      while ((read = in.read(buffer)) >= 0) {
        steps.checkCanceled();
        out.write(buffer, 0, read);
        steps.advance(step, read);
      }
    }
  }

  /**
   * Check the copy: the release read from the dropped file, installable, and every file matching
   * its SHA-256 in the manifest.
   */
  private static void check(@NotNull MzatlasArchiveRelease release, @NotNull Path copy,
      @NotNull Steps steps) throws IOException {
    final String name = release.archive().getName();
    final MzatlasArchiveRelease copied = MzatlasArchive.readArchive(copy.toFile());
    if (copied.problem() != null) {
      throw new IOException(name + ": " + copied.problem());
    }
    if (!Arrays.equals(copied.manifest().bytes(), release.manifest().bytes())) {
      throw new IOException(name + " changed since it was read");
    }
    final byte[] buffer = new byte[BUFFER];
    final MessageDigest sha256 = sha256();
    try (ZipFile zip = new ZipFile(copy.toFile())) {
      for (final MzatlasReleaseManifest.Component component : copied.manifest().components()) {
        final ZipEntry entry = entry(zip, copied.componentEntries().get(component.path()));
        sha256.reset();
        try (InputStream in = zip.getInputStream(entry)) {
          int read;
          while ((read = in.read(buffer)) >= 0) {
            steps.checkCanceled();
            sha256.update(buffer, 0, read);
            steps.advance("Checking", read);
          }
        }
        if (!HexFormat.of().formatHex(sha256.digest()).equals(component.sha256())) {
          throw new IOException(
              component.path() + " in " + name + " is damaged: its SHA-256 differs from the"
                  + " manifest");
        }
      }
    }
  }

  /**
   * Swap the checked copy into place: move every release of the same database and schema major in
   * the folder into a backup, rename the copy. Releases in other majors stay for the mzmine
   * versions that read them. Restores the previous releases on failure.
   */
  private static void activate(@NotNull Path folder, @NotNull MzatlasReleaseManifest manifest,
      @NotNull Path staging) throws IOException {
    final String id = manifest.databaseId();
    final Path target = installedPath(folder, manifest);
    final List<Path> replaced = new ArrayList<>();
    for (final MzatlasInstalledRelease present : MzatlasInstalledRelease.scan(
        List.of(folder.toFile()))) {
      // this includes a release installed as <id>.mzatlas before the name carried the major
      if (present.isSameDatabaseFormat(manifest)) {
        replaced.add(present.path());
      }
    }
    // an unreadable file of that name is replaced as well
    if (Files.exists(target, LinkOption.NOFOLLOW_LINKS) && !replaced.contains(target)) {
      replaced.add(target);
    }
    final Path backupRoot = folder.resolve(BACKUP_DIR);
    final Path backup = backupRoot.resolve(id + "-" + UUID.randomUUID());
    final List<Path> moved = new ArrayList<>();
    try {
      for (final Path old : replaced) {
        Files.createDirectories(backup);
        move(old, backup.resolve(old.getFileName()));
        moved.add(old);
      }
      move(staging, target);
    } catch (IOException | RuntimeException e) {
      try {
        Files.deleteIfExists(staging);
      } catch (IOException cleanup) {
        e.addSuppressed(cleanup);
      }
      for (final Path old : moved.reversed()) {
        try {
          move(backup.resolve(old.getFileName()), old);
        } catch (IOException | RuntimeException restoreFailure) {
          e.addSuppressed(restoreFailure);
        }
      }
      deleteIfEmpty(backup);
      deleteIfEmpty(backupRoot);
      throw e;
    }
    if (!moved.isEmpty()) {
      try {
        deleteTree(backup);
        deleteIfEmpty(backupRoot);
      } catch (IOException e) {
        logger.log(Level.WARNING,
            "could not delete the replaced release of " + id + " in " + backup, e);
      }
    }
  }

  /**
   * Rename within the folder's file system, retrying while Windows still holds the files of a
   * process that just released them.
   */
  private static void move(@NotNull Path from, @NotNull Path to) throws IOException {
    for (int attempt = 1; ; attempt++) {
      try {
        Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
        return;
      } catch (NoSuchFileException e) {
        throw e;
      } catch (FileSystemException e) {
        if (attempt >= MOVE_ATTEMPTS) {
          throw new IOException("could not move " + from + " to " + to
              + ": a program may still use its files (" + e.getMessage() + ")", e);
        }
        try {
          Thread.sleep(MOVE_RETRY_MILLIS);
        } catch (InterruptedException interrupted) {
          Thread.currentThread().interrupt();
          throw new IOException("interrupted while moving " + from, interrupted);
        }
      }
    }
  }

  private static @NotNull ZipEntry entry(@NotNull ZipFile zip, @NotNull String name)
      throws IOException {
    final ZipEntry entry = zip.getEntry(name);
    if (entry == null) {
      throw new IOException(zip.getName() + " lacks " + name);
    }
    return entry;
  }

  private static @NotNull MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      // every Java platform provides SHA-256
      throw new IllegalStateException(e);
    }
  }

  private static void deleteTree(@NotNull Path root) throws IOException {
    if (!Files.exists(root)) {
      return;
    }
    try (Stream<Path> paths = Files.walk(root)) {
      for (final Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(path);
      }
    }
  }

  private static void deleteIfEmpty(@NotNull Path directory) {
    try {
      Files.deleteIfExists(directory);
    } catch (DirectoryNotEmptyException e) {
      // other installs or leftovers remain
    } catch (IOException e) {
      logger.log(Level.FINE, "could not delete " + directory, e);
    }
  }

  /**
   * Progress over the bytes copied and checked, and the cancel check.
   */
  private static final class Steps {

    private final @NotNull String id;
    private final double total;
    private final @NotNull ObjDoubleConsumer<String> progress;
    private final @NotNull BooleanSupplier canceled;
    private long done;

    private Steps(@NotNull String id, double total, @NotNull ObjDoubleConsumer<String> progress,
        @NotNull BooleanSupplier canceled) {
      this.id = id;
      this.total = total;
      this.progress = progress;
      this.canceled = canceled;
    }

    private void advance(@NotNull String step, long bytes) {
      done += bytes;
      progress.accept(step + " " + id, Math.min(1, done / total));
    }

    private void checkCanceled() {
      if (canceled.getAsBoolean()) {
        throw new CancellationException("canceled");
      }
    }
  }
}
