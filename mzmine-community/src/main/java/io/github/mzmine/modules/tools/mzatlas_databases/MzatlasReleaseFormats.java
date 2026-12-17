package io.github.mzmine.modules.tools.mzatlas_databases;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.jetbrains.annotations.NotNull;

/**
 * The mzatlas database formats that this mzmine can read. Releases in other formats cannot be
 * used, so mzmine checks releases before it installs or lists them.
 *
 * @param databaseSchemas     the readable manifest schema versions
 * @param shardFormatVersions the readable format versions of the spectral data files (shards)
 */
public record MzatlasReleaseFormats(@NotNull Set<Integer> databaseSchemas,
                                    @NotNull Set<Integer> shardFormatVersions) {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  /**
   * @param databaseSchemas     the readable manifest schema versions
   * @param shardFormatVersions the readable format versions of the spectral data files
   */
  public MzatlasReleaseFormats {
    databaseSchemas = Set.copyOf(databaseSchemas);
    shardFormatVersions = Set.copyOf(shardFormatVersions);
  }

  /**
   * Parses the formats from JSON, e.g.,
   * {@code {"database_schemas":[2],"shard_format_versions":[2]}}.
   *
   * @param json the JSON text
   * @return the formats
   * @throws IOException if the text is not such a JSON object or lists no format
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
   * Checks if this mzmine can read a release. A schema or file format newer than all supported
   * ones needs a newer mzmine. Any other mismatch means the release is outdated.
   *
   * @param manifest the manifest of the release
   * @return the compatibility of the release
   */
  public @NotNull MzatlasReleaseCompatibility compatibilityOf(
      @NotNull MzatlasReleaseManifest manifest) {
    final List<Integer> shardFormats = manifest.shardFormats();
    final boolean readable = databaseSchemas.contains(manifest.schema())
        && shardFormatVersions.containsAll(shardFormats);
    if (readable) {
      return MzatlasReleaseCompatibility.COMPATIBLE;
    }
    // decision: report a newer mzmine as needed even if another version is outdated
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
