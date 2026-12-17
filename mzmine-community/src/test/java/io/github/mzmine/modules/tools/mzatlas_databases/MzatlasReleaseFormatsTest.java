package io.github.mzmine.modules.tools.mzatlas_databases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MzatlasReleaseFormatsTest {

  private static final String SHA = "0".repeat(64);
  private static final MzatlasReleaseFormats CURRENT = new MzatlasReleaseFormats(Set.of(2),
      Set.of(2));

  /**
   * @param schema        the manifest schema, or null to leave it out
   * @param shardFormats  the format version of each shard
   */
  private static MzatlasReleaseManifest manifest(Integer schema, int... shardFormats)
      throws IOException {
    final StringBuilder shards = new StringBuilder();
    for (int i = 0; i < shardFormats.length; i++) {
      shards.append(i == 0 ? "" : ",").append("""
          {"asset_file": "spectra/%d.mzspec", "asset_sha256": "%s", "format_version": %d,
           "indexes": []}""".formatted(i, SHA, shardFormats[i]));
    }
    final String json = """
        {%s "database_id": "testdb", "database_version": "1",
         "catalog": {"file": "catalog.mzcat", "sha256": "%s"}, "shards": [%s]}
        """.formatted(schema == null ? "" : "\"schema\": " + schema + ",", SHA, shards);
    return MzatlasReleaseManifest.parse(json.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void parsesTheEngineOutput() throws IOException {
    final MzatlasReleaseFormats formats = MzatlasReleaseFormats.parse(
        "{\"database_schemas\":[2,3],\"shard_format_versions\":[2]}\n");
    assertEquals(Set.of(2, 3), formats.databaseSchemas());
    assertEquals(Set.of(2), formats.shardFormatVersions());
  }

  @Test
  void outputWithoutFormatsIsRejected() {
    for (final String invalid : List.of("mzatlas-engine 0.10.0", "[]", "{}",
        "{\"database_schemas\":[2]}", "{\"database_schemas\":[],\"shard_format_versions\":[2]}")) {
      assertThrows(IOException.class, () -> MzatlasReleaseFormats.parse(invalid), invalid);
    }
  }

  @Test
  void theManifestStatesItsFormats() throws IOException {
    final MzatlasReleaseManifest manifest = manifest(2, 2, 3);
    assertEquals(2, manifest.schema());
    assertEquals(List.of(2, 3), manifest.shardFormats());
    assertEquals(0, manifest(null).schema());
  }

  @Test
  void compatibilityTellsWhichSideIsOutdated() throws IOException {
    assertEquals(MzatlasReleaseCompatibility.COMPATIBLE,
        CURRENT.compatibilityOf(manifest(2, 2, 2)));
    assertNull(MzatlasReleaseCompatibility.COMPATIBLE.problem());

    assertEquals(MzatlasReleaseCompatibility.OUTDATED_RELEASE,
        CURRENT.compatibilityOf(manifest(1, 2)));
    assertEquals(MzatlasReleaseCompatibility.OUTDATED_RELEASE,
        CURRENT.compatibilityOf(manifest(null, 2)));
    assertEquals(MzatlasReleaseCompatibility.OUTDATED_RELEASE,
        CURRENT.compatibilityOf(manifest(2, 2, 1)));

    assertEquals(MzatlasReleaseCompatibility.NEEDS_NEWER_MZMINE,
        CURRENT.compatibilityOf(manifest(3, 2)));
    assertEquals(MzatlasReleaseCompatibility.NEEDS_NEWER_MZMINE,
        CURRENT.compatibilityOf(manifest(2, 3)));
    // only a newer mzmine reads a newer format, even if another part is outdated
    assertEquals(MzatlasReleaseCompatibility.NEEDS_NEWER_MZMINE,
        CURRENT.compatibilityOf(manifest(1, 3)));
    assertNotNull(MzatlasReleaseCompatibility.NEEDS_NEWER_MZMINE.problem());
  }

  @Test
  void anEngineThatReadsSeveralFormatsAcceptsEach() throws IOException {
    final MzatlasReleaseFormats formats = new MzatlasReleaseFormats(Set.of(2, 3), Set.of(2, 3));
    assertEquals(MzatlasReleaseCompatibility.COMPATIBLE, formats.compatibilityOf(manifest(2, 3)));
    assertEquals(MzatlasReleaseCompatibility.COMPATIBLE, formats.compatibilityOf(manifest(3, 2)));
    assertEquals(MzatlasReleaseCompatibility.OUTDATED_RELEASE,
        formats.compatibilityOf(manifest(1, 2)));
  }
}
