package io.github.mzmine.modules.tools.mzatlas_databases;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Reads mzatlas database files. A {@code .mzatlas} file holds one database release, a folder named
 * after the database with its {@code manifest.json} and the files it lists (or the release at the
 * file's root), and is installed as it is. A {@code .mzatlas.zip} file is the compressed download
 * of one {@code .mzatlas} file; installing unpacks it. Only the manifest is read here; installing
 * checks every file ({@link MzatlasArchiveInstaller}).
 */
public final class MzatlasArchive {

  /**
   * The file extension of mzatlas database files, without the dot.
   */
  public static final String EXTENSION = "mzatlas";
  /**
   * The file name ending of compressed mzatlas database files.
   */
  public static final String COMPRESSED_SUFFIX = "." + EXTENSION + ".zip";

  private MzatlasArchive() {
  }

  /**
   * @param file a file
   * @return true if the file is an mzatlas database file, compressed or not
   */
  public static boolean isArchive(@NotNull File file) {
    final String name = file.getName().toLowerCase(Locale.ROOT);
    return name.endsWith("." + EXTENSION) || name.endsWith(COMPRESSED_SUFFIX);
  }

  /**
   * @param file a file
   * @return true if the file is a compressed mzatlas database file ({@code .mzatlas.zip})
   */
  public static boolean isCompressed(@NotNull File file) {
    return file.getName().toLowerCase(Locale.ROOT).endsWith(COMPRESSED_SUFFIX);
  }

  /**
   * Read the release of an mzatlas database file. A release in a format the bundled engine does
   * not read ({@link MzatlasDatabasesHooks#supportedReleaseFormats()}) cannot be installed, so it
   * does not replace an installed release the engine can use.
   *
   * @param file a {@code .mzatlas} or {@code .mzatlas.zip} file
   * @return its release; {@link MzatlasArchiveRelease#problem()} says why it cannot be installed
   * @throws IOException if the file is not readable or holds no valid manifest
   */
  public static @NotNull MzatlasArchiveRelease read(@NotNull File file) throws IOException {
    final MzatlasArchiveRelease release =
        isCompressed(file) ? readCompressed(file) : readArchive(file);
    final MzatlasReleaseFormats formats = MzatlasDatabasesHooks.HOOKS.get()
        .supportedReleaseFormats();
    final String incompatible =
        formats == null ? null : formats.compatibilityOf(release.manifest()).problem();
    return incompatible == null ? release : release.withProblem(incompatible);
  }

  /**
   * Read a {@code .mzatlas} file: exactly one release, every listed file present and not
   * compressed, nothing else.
   */
  static @NotNull MzatlasArchiveRelease readArchive(@NotNull File archive) throws IOException {
    try (ZipFile zip = new ZipFile(archive)) {
      final Map<String, ZipEntry> entries = new LinkedHashMap<>();
      for (final Enumeration<? extends ZipEntry> all = zip.entries(); all.hasMoreElements(); ) {
        final ZipEntry entry = all.nextElement();
        if (entries.putIfAbsent(entry.getName(), entry) != null) {
          throw new IOException(archive.getName() + " holds " + entry.getName() + " twice");
        }
      }
      final List<String> manifests = entries.keySet().stream()
          .filter(name -> releasePrefix(name) != null).toList();
      if (manifests.isEmpty()) {
        throw new IOException(
            "no mzatlas database in " + archive.getName() + ": no folder with a "
                + MzatlasReleaseManifest.FILE_NAME);
      }
      if (manifests.size() > 1) {
        throw new IOException(archive.getName() + " holds more than one database");
      }
      final ZipEntry manifestEntry = entries.get(manifests.getFirst());
      final String prefix = releasePrefix(manifestEntry.getName());
      final MzatlasReleaseManifest manifest = parseManifest(archive, manifestEntry.getName(),
          readSmall(zip, manifestEntry, MzatlasReleaseManifest.MAX_BYTES));

      final Map<String, String> componentEntries = new HashMap<>();
      final List<String> missing = new ArrayList<>();
      boolean compressed = manifestEntry.getMethod() != ZipEntry.STORED;
      for (final MzatlasReleaseManifest.Component component : manifest.components()) {
        final ZipEntry entry = entries.get(prefix + component.path());
        if (entry == null) {
          missing.add(component.path());
          continue;
        }
        compressed |= entry.getMethod() != ZipEntry.STORED;
        componentEntries.put(component.path(), entry.getName());
      }
      final List<String> problems = new ArrayList<>();
      if (!prefix.isEmpty() && !prefix.equals(manifest.databaseId() + "/")) {
        problems.add("its folder is not named " + manifest.databaseId());
      }
      if (!missing.isEmpty()) {
        problems.add("the file lacks " + String.join(", ", missing));
      }
      if (entries.size() > componentEntries.size() + 1) {
        problems.add("the file holds files its manifest does not list");
      }
      if (compressed) {
        // decision: compressed entries mean another tool rewrote the file; mzatlas cannot use it
        problems.add("the file was not written by the mzatlas build tool");
      }
      return new MzatlasArchiveRelease(archive, manifest, manifestEntry.getName(),
          Map.copyOf(componentEntries), null, date(manifest, manifestEntry), archive.length(),
          problems.isEmpty() ? null : String.join("; ", problems));
    }
  }

  /**
   * Read a {@code .mzatlas.zip} file: one {@code .mzatlas} file, of which only the start is
   * unpacked here, since its manifest comes first.
   */
  static @NotNull MzatlasArchiveRelease readCompressed(@NotNull File file) throws IOException {
    try (ZipFile zip = new ZipFile(file)) {
      final List<ZipEntry> archives = new ArrayList<>();
      for (final Enumeration<? extends ZipEntry> all = zip.entries(); all.hasMoreElements(); ) {
        final ZipEntry entry = all.nextElement();
        if (!entry.isDirectory() && !isHidden(entry.getName()) && entry.getName()
            .toLowerCase(Locale.ROOT).endsWith("." + EXTENSION)) {
          archives.add(entry);
        }
      }
      if (archives.size() != 1) {
        throw new IOException(
            file.getName() + " must hold exactly one ." + EXTENSION + " file, not "
                + archives.size());
      }
      final ZipEntry archive = archives.getFirst();
      if (archive.getSize() < 0) {
        throw new IOException(file.getName() + " does not state the size of " + archive.getName());
      }
      try (ZipInputStream inner = new ZipInputStream(zip.getInputStream(archive))) {
        final ZipEntry manifestEntry = inner.getNextEntry();
        final String prefix =
            manifestEntry == null ? null : releasePrefix(manifestEntry.getName());
        if (prefix == null) {
          throw new IOException(
              archive.getName() + " in " + file.getName() + " is not an mzatlas database: it does"
                  + " not start with its " + MzatlasReleaseManifest.FILE_NAME);
        }
        final byte[] bytes = inner.readNBytes(MzatlasReleaseManifest.MAX_BYTES + 1);
        if (bytes.length > MzatlasReleaseManifest.MAX_BYTES) {
          throw new IOException(manifestEntry.getName() + " is larger than "
              + MzatlasReleaseManifest.MAX_BYTES + " bytes");
        }
        final MzatlasReleaseManifest manifest = parseManifest(file, manifestEntry.getName(),
            bytes);
        final Map<String, String> componentEntries = new HashMap<>();
        for (final MzatlasReleaseManifest.Component component : manifest.components()) {
          componentEntries.put(component.path(), prefix + component.path());
        }
        final String problem =
            prefix.isEmpty() || prefix.equals(manifest.databaseId() + "/") ? null
                : "its folder is not named " + manifest.databaseId();
        return new MzatlasArchiveRelease(file, manifest, manifestEntry.getName(),
            Map.copyOf(componentEntries), archive.getName(), date(manifest, manifestEntry),
            archive.getSize(), problem);
      }
    }
  }

  private static @NotNull MzatlasReleaseManifest parseManifest(@NotNull File file,
      @NotNull String entryName, byte @NotNull [] bytes) throws IOException {
    try {
      return MzatlasReleaseManifest.parse(bytes);
    } catch (IOException e) {
      throw new IOException(
          "invalid manifest " + entryName + " in " + file.getName() + ": " + e.getMessage(), e);
    }
  }

  private static @NotNull Instant date(@NotNull MzatlasReleaseManifest manifest,
      @NotNull ZipEntry manifestEntry) {
    return manifest.updatedAtOr(manifestEntry.getLastModifiedTime() != null
        ? manifestEntry.getLastModifiedTime().toInstant() : Instant.EPOCH);
  }

  /**
   * @return the release folder prefix ("" or "folder/") if {@code name} is a release manifest at
   * the root or one folder below it, otherwise {@code null}
   */
  private static @Nullable String releasePrefix(@NotNull String name) {
    if (name.equals(MzatlasReleaseManifest.FILE_NAME)) {
      return "";
    }
    final int slash = name.indexOf('/');
    final boolean oneLevel = slash > 0 && name.indexOf('/', slash + 1) < 0;
    if (oneLevel && name.endsWith("/" + MzatlasReleaseManifest.FILE_NAME) && !isHidden(name)) {
      return name.substring(0, slash + 1);
    }
    return null;
  }

  /**
   * @return true for entries that zip tools add on their own: macOS resource forks in
   * {@code __MACOSX/} and files or folders whose name starts with a dot
   */
  private static boolean isHidden(@NotNull String name) {
    for (final String segment : name.split("/")) {
      if (segment.startsWith(".") || segment.equals("__MACOSX")) {
        return true;
      }
    }
    return false;
  }

  /**
   * Read a small entry, failing if it is larger than {@code maxBytes}.
   *
   * @param zip      the zip file
   * @param entry    the entry
   * @param maxBytes the largest accepted size
   * @return the entry's bytes
   * @throws IOException if the entry cannot be read or is too large
   */
  static byte @NotNull [] readSmall(@NotNull ZipFile zip, @NotNull ZipEntry entry, int maxBytes)
      throws IOException {
    try (InputStream in = zip.getInputStream(entry)) {
      final byte[] bytes = in.readNBytes(maxBytes + 1);
      if (bytes.length > maxBytes) {
        throw new IOException(entry.getName() + " is larger than " + maxBytes + " bytes");
      }
      return bytes;
    }
  }
}
