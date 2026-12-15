package io.github.mzmine.modules.tools.mzatlas_databases;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MzatlasArchiveInstallerTest {

  private static final Instant BUILT = Instant.parse("2026-12-10T22:35:00Z");

  @TempDir
  Path root;

  /**
   * The files of a release, by path. The entries carry {@code date}; the manifest states it as the
   * update time unless {@code statesDate} is false, as in older releases.
   */
  private record Release(String id, String version, Map<String, byte[]> files, Instant date,
                         boolean statesDate, int schema) {

    static Release of(String id, String version, Instant date, String content) {
      final Map<String, byte[]> files = new LinkedHashMap<>();
      files.put("catalog.mzcat", ("catalog " + content).getBytes(StandardCharsets.UTF_8));
      files.put("spectra/a.mzspec", ("spectra " + content).getBytes(StandardCharsets.UTF_8));
      files.put("indexes/a.mzidx", ("index " + content).getBytes(StandardCharsets.UTF_8));
      return new Release(id, version, files, date, true, 2);
    }

    Release withoutStatedDate() {
      return new Release(id, version, files, date, false, schema);
    }

    Release withSchema(int schema) {
      return new Release(id, version, files, date, statesDate, schema);
    }

    byte[] manifest() {
      return manifest(statesDate ? "\"" + date + "\"" : null);
    }

    /**
     * @param updatedAt the JSON value of the update time, or null to leave it out
     */
    byte[] manifest(String updatedAt) {
      return """
          {"schema": %d, "database_id": "%s", "database_version": "%s",%s
           "catalog": {"file": "catalog.mzcat", "sha256": "%s", "n_compounds": 2},
           "shards": [{"asset_file": "spectra/a.mzspec", "asset_sha256": "%s", "format_version": 2,
             "indexes": [{"file": "indexes/a.mzidx", "sha256": "%s"}]}]}
          """.formatted(schema, id, version,
          updatedAt == null ? "" : " \"updated_at\": " + updatedAt + ",",
          sha(files.get("catalog.mzcat")), sha(files.get("spectra/a.mzspec")),
          sha(files.get("indexes/a.mzidx"))).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * @return the entries of its {@code .mzatlas} file: the manifest first, under
     * {@code <id>/}
     */
    Map<String, byte[]> entries() {
      final Map<String, byte[]> entries = new LinkedHashMap<>();
      entries.put(id + "/manifest.json", manifest());
      files.forEach((path, bytes) -> entries.put(id + "/" + path, bytes));
      return entries;
    }
  }

  @Test
  void readsAReleaseWithItsDateAndSize() throws IOException {
    final Release release = Release.of("testdb", "20261210", BUILT, "v1");
    final File archive = archive("testdb.mzatlas", release);

    final MzatlasArchiveRelease read = MzatlasArchive.read(archive);
    assertEquals("testdb", read.databaseId());
    assertEquals("20261210", read.databaseVersion());
    assertEquals(BUILT, read.date());
    assertNull(read.problem());
    assertFalse(read.isCompressed());
    assertEquals(archive.length(), read.sizeBytes());
    assertTrue(MzatlasArchive.isArchive(archive));
    assertTrue(MzatlasArchive.isArchive(root.resolve("testdb.MZATLAS.zip").toFile()));
    assertTrue(MzatlasArchive.isCompressed(root.resolve("testdb.mzatlas.zip").toFile()));
    assertFalse(MzatlasArchive.isArchive(root.resolve("testdb.zip").toFile()));
    assertFalse(MzatlasArchive.isCompressed(archive));
  }

  @Test
  void theUpdateTimeComesFromTheManifest() throws IOException {
    final Release release = Release.of("testdb", "20261210", BUILT, "v1");
    final File archive = root.resolve("copied.mzatlas").toFile();
    // the file was packed a day after the build
    stored(archive, release.entries(), BUILT.plusSeconds(86_400));

    final MzatlasArchiveRelease read = MzatlasArchive.read(archive);
    assertEquals(BUILT, read.manifest().updatedAt());
    assertEquals(BUILT, read.date());
    final Path folder = Files.createDirectories(root.resolve("library"));
    install(archive, folder);
    final MzatlasInstalledRelease installed = MzatlasInstalledRelease.scan(
        List.of(folder.toFile())).getFirst();
    assertEquals(BUILT, installed.date());
  }

  @Test
  void releasesThatStateNoUpdateTimeUseTheManifestEntryTime() throws IOException {
    final Release release = Release.of("testdb", "20261120", BUILT, "v1").withoutStatedDate();
    final MzatlasArchiveRelease read = MzatlasArchive.read(archive("old.mzatlas", release));
    assertNull(read.manifest().updatedAt());
    assertEquals(BUILT, read.date());
    final Path folder = Files.createDirectories(root.resolve("library"));
    MzatlasArchiveInstaller.install(read, folder, (_, _) -> {
    }, () -> false);
    assertEquals(BUILT, MzatlasInstalledRelease.scan(List.of(folder.toFile())).getFirst().date());
  }

  @Test
  void anInvalidUpdateTimeIsRejected() {
    final Release release = Release.of("testdb", "1", BUILT, "v1");
    for (final String invalid : List.of("\"2026-12-10\"", "\"yesterday\"", "1797010325",
        "\"\"")) {
      assertThrows(IOException.class, () -> MzatlasReleaseManifest.parse(release.manifest(invalid)),
          invalid);
    }
  }

  @Test
  void aFileIsInstalledAsItIs() throws IOException {
    final Release release = Release.of("testdb", "20261210", BUILT, "v1");
    final File archive = archive("downloaded-copy.mzatlas", release);
    final Path folder = Files.createDirectories(root.resolve("library"));

    install(archive, folder);

    final Path installedFile = folder.resolve("testdb.f2.mzatlas");
    assertArrayEquals(Files.readAllBytes(archive.toPath()), Files.readAllBytes(installedFile));
    assertFolderHolds(folder, installedFile);

    final List<MzatlasInstalledRelease> installed = MzatlasInstalledRelease.scan(
        List.of(folder.toFile(), root.resolve("unplugged").toFile()));
    assertEquals(1, installed.size());
    assertEquals(installedFile, installed.getFirst().path());
    assertEquals(BUILT, installed.getFirst().date());
    assertEquals(MzatlasInstallStatus.SAME,
        MzatlasInstallStatus.of(MzatlasArchive.read(archive), installed.getFirst()));
  }

  @Test
  void aCompressedFileIsUnpacked() throws IOException {
    final Release release = Release.of("testdb", "20261210", BUILT, "v1");
    final byte[] archive = storedBytes(release.entries(), BUILT);
    final File download = root.resolve("testdb.mzatlas.zip").toFile();
    deflated(download, Map.of("testdb.mzatlas", archive), BUILT);

    final MzatlasArchiveRelease read = MzatlasArchive.read(download);
    assertTrue(read.isCompressed());
    assertEquals("testdb", read.databaseId());
    assertEquals(BUILT, read.date());
    assertEquals(archive.length, read.sizeBytes());
    assertNull(read.problem());

    final Path folder = Files.createDirectories(root.resolve("library"));
    install(download, folder);
    final Path installedFile = folder.resolve("testdb.f2.mzatlas");
    assertArrayEquals(archive, Files.readAllBytes(installedFile));
    assertFolderHolds(folder, installedFile);
  }

  @Test
  void anUpdateReplacesTheReleaseFolderAndFilesOfTheDatabase() throws IOException {
    final Path folder = Files.createDirectories(root.resolve("library"));
    final Release old = Release.of("testdb", "20261120", BUILT, "v1");
    // an older release folder, and an older file under another name
    final Path oldFolder = Files.createDirectories(folder.resolve("testdb"));
    for (final Map.Entry<String, byte[]> file : old.files().entrySet()) {
      Files.createDirectories(oldFolder.resolve(file.getKey()).getParent());
      Files.write(oldFolder.resolve(file.getKey()), file.getValue());
    }
    Files.write(oldFolder.resolve("manifest.json"), old.manifest());
    stored(folder.resolve("testdb-copy.mzatlas").toFile(), old.entries(), BUILT);
    final Release other = Release.of("otherdb", "1", BUILT, "other");
    stored(folder.resolve("otherdb.mzatlas").toFile(), other.entries(), BUILT);
    assertEquals(3, MzatlasInstalledRelease.scan(List.of(folder.toFile())).size());

    final Release update = Release.of("testdb", "20261210", BUILT.plusSeconds(86_400), "v2");
    final MzatlasArchiveRelease newer = MzatlasArchive.read(archive("new.mzatlas", update));
    final MzatlasInstalledRelease present = MzatlasInstalledRelease.scan(
        List.of(folder.toFile())).stream().filter(r -> r.databaseId().equals("testdb"))
        .findFirst().orElseThrow();
    assertEquals(oldFolder, present.path(), "the folder comes first");
    assertEquals(MzatlasInstallStatus.NEWER, MzatlasInstallStatus.of(newer, present));

    MzatlasArchiveInstaller.install(newer, folder, (_, _) -> {
    }, () -> false);
    assertFolderHolds(folder, folder.resolve("otherdb.mzatlas"),
        folder.resolve("testdb.f2.mzatlas"));
    final List<MzatlasInstalledRelease> installed = MzatlasInstalledRelease.scan(
        List.of(folder.toFile()));
    assertEquals(List.of("otherdb", "testdb"),
        installed.stream().map(MzatlasInstalledRelease::databaseId).toList());
    assertEquals("20261210", installed.getLast().databaseVersion());

    final MzatlasArchiveRelease older = MzatlasArchive.read(archive("old.mzatlas", old));
    assertEquals(MzatlasInstallStatus.OLDER, MzatlasInstallStatus.of(older, installed.getLast()));
  }

  @Test
  void releasesOfOtherSchemaMajorsStaySideBySide() throws IOException {
    final Path folder = Files.createDirectories(root.resolve("library"));
    // installed before the file name carried the major
    final Release legacy = Release.of("testdb", "20261120", BUILT, "v1");
    final Path legacyFile = stored(folder.resolve("testdb.mzatlas").toFile(), legacy.entries(),
        BUILT).toPath();

    final Release nextFormat = Release.of("testdb", "20270101", BUILT.plusSeconds(86_400), "v3")
        .withSchema(3);
    install(archive("next.mzatlas", nextFormat), folder);
    // the schema 2 release stays for mzmine versions that read only schema 2
    assertFolderHolds(folder, folder.resolve("testdb.f3.mzatlas"), legacyFile);
    final MzatlasArchiveRelease update = MzatlasArchive.read(
        archive("update.mzatlas", Release.of("testdb", "20261210", BUILT.plusSeconds(60), "v2")));
    final List<MzatlasArchiveInstallRow> rows = MzatlasArchiveInstallRow.of(List.of(update),
        MzatlasInstalledRelease.scan(List.of(folder.toFile())));
    assertEquals(legacyFile, rows.getFirst().installed().path(), "compared with schema 2 only");
    assertEquals(MzatlasInstallStatus.NEWER, rows.getFirst().status());

    // a schema 2 update replaces the schema 2 release, also under its old name, and nothing else
    MzatlasArchiveInstaller.install(update, folder, (_, _) -> {
    }, () -> false);
    assertFolderHolds(folder, folder.resolve("testdb.f2.mzatlas"),
        folder.resolve("testdb.f3.mzatlas"));
    assertEquals(List.of("20261210", "20270101"),
        MzatlasInstalledRelease.scan(List.of(folder.toFile())).stream()
            .map(MzatlasInstalledRelease::databaseVersion).toList());
  }

  @Test
  void aDamagedFileLeavesTheInstalledReleaseAlone() throws IOException {
    final Path folder = Files.createDirectories(root.resolve("library"));
    final Release good = Release.of("testdb", "20261120", BUILT, "v1");
    final File goodFile = archive("good.mzatlas", good);
    install(goodFile, folder);

    final Release update = Release.of("testdb", "20261210", BUILT.plusSeconds(60), "v2");
    final Map<String, byte[]> entries = update.entries();
    entries.put("testdb/spectra/a.mzspec", "tampered".getBytes(StandardCharsets.UTF_8));
    final File download = root.resolve("damaged.mzatlas.zip").toFile();
    deflated(download, Map.of("testdb.mzatlas", storedBytes(entries, update.date())), BUILT);

    final MzatlasArchiveRelease read = MzatlasArchive.read(download);
    assertNull(read.problem(), "the files are checked while installing");
    final IOException failure = assertThrows(IOException.class,
        () -> MzatlasArchiveInstaller.install(read, folder, (_, _) -> {
        }, () -> false));
    assertTrue(failure.getMessage().contains("spectra/a.mzspec"), failure.getMessage());
    assertArrayEquals(Files.readAllBytes(goodFile.toPath()),
        Files.readAllBytes(folder.resolve("testdb.f2.mzatlas")));
    assertFolderHolds(folder, folder.resolve("testdb.f2.mzatlas"));
  }

  @Test
  void aCanceledInstallCleansUp() throws IOException {
    final Path folder = Files.createDirectories(root.resolve("library"));
    final File archive = archive("testdb.mzatlas", Release.of("testdb", "1", BUILT, "v1"));
    assertThrows(CancellationException.class,
        () -> MzatlasArchiveInstaller.install(MzatlasArchive.read(archive), folder, (_, _) -> {
        }, () -> true));
    assertFolderHolds(folder);
  }

  @Test
  void filesThatMzatlasCannotReadCannotBeInstalled() throws IOException {
    final Release release = Release.of("testdb", "1", BUILT, "v1");
    final Path folder = Files.createDirectories(root.resolve("library"));

    final Map<String, byte[]> lacking = release.entries();
    lacking.remove("testdb/spectra/a.mzspec");
    assertProblem(stored(root.resolve("lacking.mzatlas").toFile(), lacking, BUILT),
        "spectra/a.mzspec", folder);

    final Map<String, byte[]> extra = release.entries();
    extra.put("readme.txt", "not part of the release".getBytes(StandardCharsets.UTF_8));
    assertProblem(stored(root.resolve("extra.mzatlas").toFile(), extra, BUILT), "does not list",
        folder);

    final File deflatedInside = root.resolve("zipped-by-hand.mzatlas").toFile();
    deflated(deflatedInside, release.entries(), BUILT);
    assertProblem(deflatedInside, "build tool", folder);

    final Map<String, byte[]> renamed = new LinkedHashMap<>();
    release.entries().forEach((name, bytes) -> renamed.put(name.replace("testdb/", "other/"),
        bytes));
    assertProblem(stored(root.resolve("renamed.mzatlas").toFile(), renamed, BUILT),
        "not named testdb", folder);

    // a release at the root of the file is fine
    final Map<String, byte[]> atRoot = new LinkedHashMap<>();
    release.entries().forEach((name, bytes) -> atRoot.put(name.replace("testdb/", ""), bytes));
    assertNull(MzatlasArchive.read(stored(root.resolve("root.mzatlas").toFile(), atRoot, BUILT))
        .problem());
  }

  @Test
  void releasesTheEngineCannotReadCannotBeInstalled() throws IOException {
    final File archive = archive("testdb.mzatlas", Release.of("testdb", "1", BUILT, "v1"));
    final Path folder = Files.createDirectories(root.resolve("library"));
    final MzatlasDatabasesHooks previous = MzatlasDatabasesHooks.HOOKS.get();
    try {
      // the release has schema 2 and shard format 2
      useFormats(Set.of(2), Set.of(2));
      assertNull(MzatlasArchive.read(archive).problem());
      useFormats(Set.of(3), Set.of(2));
      assertProblem(archive, "install a newer release", folder);
      useFormats(Set.of(2), Set.of(1));
      assertProblem(archive, "needs a newer mzmine", folder);
    } finally {
      MzatlasDatabasesHooks.HOOKS.set(previous);
    }
    // unknown formats flag nothing
    assertNull(MzatlasArchive.read(archive).problem());
  }

  private static void useFormats(Set<Integer> schemas, Set<Integer> shardFormats) {
    final MzatlasReleaseFormats formats = new MzatlasReleaseFormats(schemas, shardFormats);
    MzatlasDatabasesHooks.HOOKS.set(new MzatlasDatabasesHooks() {
      @Override
      public MzatlasReleaseFormats supportedReleaseFormats() {
        return formats;
      }
    });
  }

  @Test
  void filesWithoutOneSafeReleaseAreRejected() throws IOException {
    final File empty = stored(root.resolve("empty.mzatlas").toFile(),
        Map.of("readme.txt", new byte[]{1}), BUILT);
    assertThrows(IOException.class, () -> MzatlasArchive.read(empty));

    final Map<String, byte[]> two = Release.of("testdb", "1", BUILT, "v1").entries();
    two.putAll(Release.of("otherdb", "1", BUILT, "v1").entries());
    final File twoReleases = stored(root.resolve("two.mzatlas").toFile(), two, BUILT);
    assertThrows(IOException.class, () -> MzatlasArchive.read(twoReleases));

    final String manifest = """
        {"database_id": "testdb", "database_version": "1",
         "catalog": {"file": "../catalog.mzcat", "sha256": "%s"}, "shards": []}
        """.formatted("0".repeat(64));
    final File unsafe = stored(root.resolve("unsafe.mzatlas").toFile(),
        Map.of("testdb/manifest.json", manifest.getBytes(StandardCharsets.UTF_8)), BUILT);
    assertThrows(IOException.class, () -> MzatlasArchive.read(unsafe));

    final File noArchive = root.resolve("none.mzatlas.zip").toFile();
    deflated(noArchive, Map.of("readme.txt", new byte[]{1}), BUILT);
    assertThrows(IOException.class, () -> MzatlasArchive.read(noArchive));

    // the manifest must come first, so the release can be listed without unpacking it all
    final Release release = Release.of("testdb", "1", BUILT, "v1");
    final Map<String, byte[]> manifestLast = new LinkedHashMap<>();
    release.files().forEach((path, bytes) -> manifestLast.put("testdb/" + path, bytes));
    manifestLast.put("testdb/manifest.json", release.manifest());
    final File late = root.resolve("late.mzatlas.zip").toFile();
    deflated(late, Map.of("testdb.mzatlas", storedBytes(manifestLast, BUILT)), BUILT);
    assertThrows(IOException.class, () -> MzatlasArchive.read(late));
  }

  @Test
  void statusFollowsTheReleaseDates() throws IOException {
    final MzatlasArchiveRelease release = MzatlasArchive.read(
        archive("a.mzatlas", Release.of("testdb", "2", BUILT, "v2")));
    final MzatlasReleaseManifest otherManifest = MzatlasReleaseManifest.parse(
        Release.of("testdb", "1", BUILT, "v1").manifest());
    final File folder = root.toFile();
    final Path path = root.resolve("testdb.mzatlas");
    assertEquals(MzatlasInstallStatus.NEW, MzatlasInstallStatus.of(release, null));
    assertEquals(MzatlasInstallStatus.NEWER, MzatlasInstallStatus.of(release,
        new MzatlasInstalledRelease(folder, path, otherManifest, BUILT.minusSeconds(60))));
    assertEquals(MzatlasInstallStatus.OLDER, MzatlasInstallStatus.of(release,
        new MzatlasInstalledRelease(folder, path, otherManifest, BUILT.plusSeconds(60))));
    assertEquals(MzatlasInstallStatus.DIFFERENT, MzatlasInstallStatus.of(release,
        new MzatlasInstalledRelease(folder, path, otherManifest, BUILT.plusSeconds(1))));
    assertEquals(MzatlasInstallStatus.SAME, MzatlasInstallStatus.of(release,
        new MzatlasInstalledRelease(folder, path, release.manifest(), BUILT.plusSeconds(600))));
  }

  private static void assertProblem(File file, String problem, Path folder) throws IOException {
    final MzatlasArchiveRelease read = MzatlasArchive.read(file);
    assertNotNull(read.problem(), file.getName());
    assertTrue(read.problem().contains(problem), read.problem());
    assertFalse(read.isInstallable());
    assertThrows(IOException.class,
        () -> MzatlasArchiveInstaller.install(read, folder, (_, _) -> {
        }, () -> false));
    assertFolderHolds(folder);
  }

  /**
   * The folder holds exactly {@code expected}: no staging or backup left behind.
   */
  private static void assertFolderHolds(Path folder, Path... expected) throws IOException {
    try (Stream<Path> files = Files.list(folder)) {
      assertEquals(List.of(expected), files.sorted().toList());
    }
  }

  private static void install(File archive, Path folder) throws IOException {
    MzatlasArchiveInstaller.install(MzatlasArchive.read(archive), folder, (_, _) -> {
    }, () -> false);
  }

  /**
   * The {@code .mzatlas} file of a release.
   */
  private File archive(String name, Release release) throws IOException {
    return stored(root.resolve(name).toFile(), release.entries(), release.date());
  }

  private static File stored(File file, Map<String, byte[]> entries, Instant date)
      throws IOException {
    Files.write(file.toPath(), storedBytes(entries, date));
    return file;
  }

  /**
   * A zip whose entries are stored, not compressed, as in {@code .mzatlas} files.
   */
  private static byte[] storedBytes(Map<String, byte[]> entries, Instant date) throws IOException {
    final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
      for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
        final ZipEntry zipEntry = new ZipEntry(entry.getKey());
        final CRC32 crc = new CRC32();
        crc.update(entry.getValue());
        zipEntry.setMethod(ZipEntry.STORED);
        zipEntry.setSize(entry.getValue().length);
        zipEntry.setCompressedSize(entry.getValue().length);
        zipEntry.setCrc(crc.getValue());
        zipEntry.setLastModifiedTime(FileTime.from(date));
        zip.putNextEntry(zipEntry);
        zip.write(entry.getValue());
        zip.closeEntry();
      }
    }
    return bytes.toByteArray();
  }

  private static void deflated(File file, Map<String, byte[]> entries, Instant date)
      throws IOException {
    try (OutputStream out = Files.newOutputStream(file.toPath());
        ZipOutputStream zip = new ZipOutputStream(out)) {
      for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
        final ZipEntry zipEntry = new ZipEntry(entry.getKey());
        zipEntry.setLastModifiedTime(FileTime.from(date));
        zip.putNextEntry(zipEntry);
        zip.write(entry.getValue());
        zip.closeEntry();
      }
    }
  }

  private static String sha(byte[] bytes) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
