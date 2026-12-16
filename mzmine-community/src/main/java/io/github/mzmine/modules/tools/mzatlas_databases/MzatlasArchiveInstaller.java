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
 * Installs an mzatlas database file into a database folder as
 * {@code <folder>/<database_id>.f<schema>.mzatlas}. The file is copied or unpacked into
 * {@code .staging/} and checked against the SHA-256 values of its manifest first. Then it replaces
 * the installed versions of the same database and schema; other schema versions stay for other
 * mzmine versions. On failure, the previous versions are restored. The engine must close replaced
 * files first ({@link MzatlasDatabasesHooks#beforeInstall}).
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
   * Installs one database into a database folder and replaces the installed versions of the same
   * database there.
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
   * The file name contains the schema version, so each mzmine version finds the version it can
   * read.
   *
   * @param folder   a database folder
   * @param manifest the manifest of a database
   * @return the installed file: {@code <folder>/<database_id>.f<schema>.mzatlas}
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
   * Copies the {@code .mzatlas} file or unpacks it from the {@code .mzatlas.zip} file.
   *
   * @param release the database to copy
   * @param target  the new file
   * @param steps   the progress and cancel check
   * @throws IOException if copying fails or the file changed since it was read
   */
  private static void copy(@NotNull MzatlasArchiveRelease release, @NotNull Path target,
      @NotNull Steps steps) throws IOException {
    final String compressedEntry = release.compressedEntry();
    if (compressedEntry == null) {
      try (InputStream in = Files.newInputStream(release.archive().toPath())) {
        transfer(release, in, target, "Copying", steps);
      }
    } else {
      try (ZipFile zip = new ZipFile(release.archive()); InputStream in = zip.getInputStream(
          entry(zip, compressedEntry))) {
        transfer(release, in, target, "Unpacking", steps);
      }
    }
    if (Files.size(target) != release.sizeBytes()) {
      throw new IOException(release.archive().getName() + " changed since it was read");
    }
  }

  /**
   * Writes the data to a new file. Stops when the data gets larger than the expected size, so a
   * damaged file cannot fill the disk.
   *
   * @param release the database with the expected size
   * @param in      the data
   * @param target  the new file
   * @param step    the progress text
   * @param steps   the progress and cancel check
   * @throws IOException if writing fails or the data is larger than expected
   */
  private static void transfer(@NotNull MzatlasArchiveRelease release, @NotNull InputStream in,
      @NotNull Path target, @NotNull String step, @NotNull Steps steps) throws IOException {
    try (OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW,
        StandardOpenOption.WRITE)) {
      final byte[] buffer = new byte[BUFFER];
      long written = 0;
      int read;
      while ((read = in.read(buffer)) >= 0) {
        steps.checkCanceled();
        written += read;
        if (written > release.sizeBytes()) {
          throw new IOException(release.archive().getName() + " is larger than expected and may"
              + " be damaged");
        }
        out.write(buffer, 0, read);
        steps.advance(step, read);
      }
    }
  }

  /**
   * Checks that the copy holds the database that was read before and that every file matches its
   * SHA-256 in the manifest.
   *
   * @param release the database read from the dropped file
   * @param copy    the copy
   * @param steps   the progress and cancel check
   * @throws IOException if the copy differs or is damaged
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
   * Moves the installed versions of the same database and schema into a backup folder and renames
   * the copy into place. Restores the previous versions on failure.
   *
   * @param folder   the database folder
   * @param manifest the manifest of the new database
   * @param staging  the checked copy
   * @throws IOException if a file cannot be moved
   */
  private static void activate(@NotNull Path folder, @NotNull MzatlasReleaseManifest manifest,
      @NotNull Path staging) throws IOException {
    final String id = manifest.databaseId();
    final Path target = installedPath(folder, manifest);
    final List<Path> replaced = new ArrayList<>();
    for (final MzatlasInstalledDatabase present : MzatlasInstalledDatabase.scan(
        List.of(folder.toFile()))) {
      // also finds older installs named <id>.mzatlas without the schema version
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
   * Renames a file. Retries while Windows still locks the file of a process that just closed it.
   *
   * @param from the file
   * @param to   the new path
   * @throws IOException if the file cannot be moved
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
