package io.github.mzmine.modules.tools.mzatlas_databases;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.jetbrains.annotations.NotNull;

/**
 * The release formats an mzatlas engine reads: the manifest schemas and spectral shard format
 * versions it accepts. The engine skips every other release, so mzmine checks releases against
 * these formats before installing them and when listing them.
 *
 * @param databaseSchemas     the manifest schemas the engine reads
 * @param shardFormatVersions the spectral shard format versions the engine reads
 */
public record MzatlasReleaseFormats(@NotNull Set<Integer> databaseSchemas,
                                    @NotNull Set<Integer> shardFormatVersions) {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  /**
   * @param databaseSchemas     the manifest schemas the engine reads
   * @param shardFormatVersions the spectral shard format versions the engine reads
   */
  public MzatlasReleaseFormats {
    databaseSchemas = Set.copyOf(databaseSchemas);
    shardFormatVersions = Set.copyOf(shardFormatVersions);
  }

  /**
   * Parse the output of {@code mzatlas-engine --release-formats}:
   * {@code {"database_schemas":[2],"shard_format_versions":[2]}}.
   *
   * @param json the printed JSON
   * @return the formats
   * @throws IOException if the output is not such a JSON object or lists no format
   */
  public static @NotNull MzatlasReleaseFormats parse(@NotNull String json) throws IOException {
    final JsonNode root = MAPPER.readTree(json);
    if (root == null || !root.isObject()) {
      throw new IOException("release formats are not a JSON object: " + json);
    }
    return new MzatlasReleaseFormats(versions(root, "database_schemas"),
        versions(root, "shard_format_versions"));
  }

  private static @NotNull Set<Integer> versions(@NotNull JsonNode root, @NotNull String field)
      throws IOException {
    final JsonNode array = root.get(field);
    final Set<Integer> versions = new TreeSet<>();
    if (array != null && array.isArray()) {
      for (final JsonNode value : array) {
        if (value.canConvertToInt()) {
          versions.add(value.intValue());
        }
      }
    }
    if (versions.isEmpty()) {
      throw new IOException("release formats list no " + field);
    }
    return versions;
  }

  /**
   * A release is readable if the engine reads its manifest schema and the format of every shard.
   * Otherwise a version above all the engine reads means the release needs a newer mzmine, and
   * any other mismatch that the release is outdated.
   *
   * @param manifest the release's manifest
   * @return whether the engine can read the release
   */
  public @NotNull MzatlasReleaseCompatibility compatibilityOf(
      @NotNull MzatlasReleaseManifest manifest) {
    final List<Integer> shardFormats = manifest.shardFormats();
    final boolean readable = databaseSchemas.contains(manifest.schema())
        && shardFormatVersions.containsAll(shardFormats);
    if (readable) {
      return MzatlasReleaseCompatibility.COMPATIBLE;
    }
    // decision: a newer version wins over an older one, since only a newer mzmine can read it
    final boolean newerSchema = manifest.schema() > max(databaseSchemas);
    final int maxShardFormat = max(shardFormatVersions);
    final boolean newerShard = shardFormats.stream().anyMatch(format -> format > maxShardFormat);
    return newerSchema || newerShard ? MzatlasReleaseCompatibility.NEEDS_NEWER_MZMINE
        : MzatlasReleaseCompatibility.OUTDATED_RELEASE;
  }

  private static int max(@NotNull Set<Integer> versions) {
    return versions.stream().mapToInt(Integer::intValue).max().orElse(0);
  }
}
