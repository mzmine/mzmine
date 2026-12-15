package io.github.mzmine.modules.tools.mzatlas_databases;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The parts of an mzatlas release manifest ({@code manifest.json}) that installing needs: identity,
 * when the release was last updated, and every component file with its SHA-256. Component paths
 * are checked to stay inside the release directory.
 *
 * @param databaseId      the database id, also the name of the release directory
 * @param databaseVersion the release version, free text
 * @param updatedAt       when the release was last updated, or {@code null} for releases whose
 *                        manifest does not state it
 * @param components      every file of the release besides the manifest
 * @param schema          the manifest schema, {@code 0} if the manifest does not state it
 * @param shardFormats    the format version of each spectral shard, {@code 0} for a shard that
 *                        does not state it; with {@code schema}, {@link MzatlasReleaseFormats}
 *                        tells if the engine can read the release
 * @param bytes           the manifest as read; installed byte for byte
 */
public record MzatlasReleaseManifest(@NotNull String databaseId, @NotNull String databaseVersion,
                                     @Nullable Instant updatedAt,
                                     @NotNull List<Component> components, int schema,
                                     @NotNull List<Integer> shardFormats,
                                     byte @NotNull [] bytes) {

  /**
   * The manifest file name, the readiness marker of a release directory.
   */
  public static final String FILE_NAME = "manifest.json";
  /**
   * Manifests are small; anything larger is not a manifest.
   */
  public static final int MAX_BYTES = 16 * 1024 * 1024;

  /**
   * Database ids: 1–128 lowercase ASCII letters, digits, or internal hyphens.
   */
  private static final Pattern DATABASE_ID = Pattern.compile(
      "[a-z0-9](?:[a-z0-9-]{0,126}[a-z0-9])?");
  private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
  private static final ObjectMapper MAPPER = new ObjectMapper();

  /**
   * One release file.
   *
   * @param path   path relative to the release directory, {@code /}-separated
   * @param sha256 lowercase hex SHA-256 of the file
   */
  public record Component(@NotNull String path, @NotNull String sha256) {

  }

  /**
   * @param id a database id candidate
   * @return true if {@code id} is a valid database id
   */
  public static boolean isValidDatabaseId(@NotNull String id) {
    return DATABASE_ID.matcher(id).matches();
  }

  /**
   * Parse and validate a release manifest.
   *
   * @param bytes the manifest file
   * @return the parsed manifest
   * @throws IOException if it is not a valid release manifest
   */
  public static @NotNull MzatlasReleaseManifest parse(byte @NotNull [] bytes) throws IOException {
    if (bytes.length > MAX_BYTES) {
      throw new IOException("manifest is larger than " + MAX_BYTES + " bytes");
    }
    final JsonNode root = MAPPER.readTree(bytes);
    if (root == null || !root.isObject()) {
      throw new IOException("manifest is not a JSON object");
    }
    final String id = text(root, "database_id");
    if (!isValidDatabaseId(id)) {
      throw new IOException("manifest has an invalid database_id: " + id);
    }
    final String version = text(root, "database_version");
    final Instant updatedAt;
    try {
      updatedAt = root.has("updated_at") ? Instant.parse(text(root, "updated_at")) : null;
    } catch (DateTimeParseException e) {
      throw new IOException("manifest has an invalid updated_at: " + root.get("updated_at"), e);
    }

    // assumption: a manifest without a schema predates schemas, so it reads as the oldest format
    final int schema = root.path("schema").asInt(0);
    final List<Integer> shardFormats = new ArrayList<>();
    final List<Component> components = new ArrayList<>();
    components.add(component(root.path("catalog"), "file", "sha256"));
    for (final JsonNode shard : root.path("shards")) {
      shardFormats.add(shard.path("format_version").asInt(0));
      components.add(component(shard, "asset_file", "asset_sha256"));
      for (final JsonNode index : shard.path("indexes")) {
        components.add(component(index, "file", "sha256"));
      }
    }
    final Set<String> seen = new HashSet<>();
    for (final Component component : components) {
      if (!seen.add(component.path().toLowerCase(Locale.ROOT))) {
        throw new IOException("manifest lists " + component.path() + " twice");
      }
    }
    return new MzatlasReleaseManifest(id, version, updatedAt, List.copyOf(components), schema,
        List.copyOf(shardFormats), bytes.clone());
  }

  /**
   * @param fileTime the time of the manifest file or archive entry
   * @return when the release was last updated: the time the manifest states, else
   * {@code fileTime}, which older releases keep from their build
   */
  public @NotNull Instant updatedAtOr(@NotNull Instant fileTime) {
    return updatedAt != null ? updatedAt : fileTime;
  }

  private static @NotNull String text(@NotNull JsonNode node, @NotNull String field)
      throws IOException {
    final JsonNode value = node.get(field);
    if (value == null || !value.isTextual() || value.asText().isEmpty()) {
      throw new IOException("manifest lacks " + field);
    }
    return value.asText();
  }

  private static @NotNull Component component(@NotNull JsonNode node, @NotNull String pathField,
      @NotNull String shaField) throws IOException {
    final String path = text(node, pathField);
    checkRelativePath(path);
    final String sha = text(node, shaField);
    if (!SHA256.matcher(sha).matches()) {
      throw new IOException("manifest has an invalid SHA-256 for " + path);
    }
    return new Component(path, sha);
  }

  /**
   * A component path must name a file below the release directory: relative, {@code /}-separated,
   * no empty, {@code .}, or {@code ..} segments, and no characters that change meaning on Windows.
   *
   * @param path the component path
   * @throws IOException if the path could leave the release directory
   */
  static void checkRelativePath(@NotNull String path) throws IOException {
    final boolean unsafeChars = path.contains("\\") || path.contains(":") || path.startsWith("/");
    boolean unsafeSegment = false;
    for (final String segment : path.split("/", -1)) {
      unsafeSegment |= segment.isEmpty() || segment.equals(".") || segment.equals("..");
    }
    if (unsafeChars || unsafeSegment || path.equals(FILE_NAME)) {
      throw new IOException("manifest names an unsafe component path: " + path);
    }
  }
}
