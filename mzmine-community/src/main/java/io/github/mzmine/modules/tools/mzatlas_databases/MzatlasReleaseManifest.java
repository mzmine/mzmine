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
 * The manifest ({@code manifest.json}) of an mzatlas database release: its id, version, last update
 * time and all files with their SHA-256 checksums. Parsing checks that the file paths stay inside
 * the release folder.
 *
 * @param databaseId      the database id, also the name of the release folder
 * @param databaseVersion the release version, free text
 * @param updatedAt       the last update time, or {@code null} if the manifest does not state it
 * @param components      all files of the release except the manifest
 * @param schema          the manifest schema version, {@code 0} if not stated
 * @param shardFormats    the format version of each spectral data file (shard), {@code 0} if not
 *                        stated
 * @param bytes           the content of the manifest file, installed unchanged
 */
public record MzatlasReleaseManifest(@NotNull String databaseId, @NotNull String databaseVersion,
                                     @Nullable Instant updatedAt,
                                     @NotNull List<Component> components, int schema,
                                     @NotNull List<Integer> shardFormats,
                                     byte @NotNull [] bytes) {

  /**
   * File name of the manifest in a release folder.
   */
  public static final String FILE_NAME = "manifest.json";
  /**
   * Maximum size of a manifest in bytes. Larger files are rejected.
   */
  public static final int MAX_BYTES = 16 * 1024 * 1024;

  /**
   * Valid database ids: 1-128 lowercase letters, digits or hyphens, not starting or ending with a
   * hyphen.
   */
  private static final Pattern DATABASE_ID = Pattern.compile(
      "[a-z0-9](?:[a-z0-9-]{0,126}[a-z0-9])?");
  private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
  private static final ObjectMapper MAPPER = new ObjectMapper();

  /**
   * One file of a release.
   *
   * @param path   path relative to the release folder, {@code /}-separated
   * @param sha256 lowercase hex SHA-256 of the file
   */
  public record Component(@NotNull String path, @NotNull String sha256) {

  }

  /**
   * Checks if an id is a valid database id.
   *
   * @param id the id to check
   * @return true if {@code id} is a valid database id
   */
  public static boolean isValidDatabaseId(@NotNull String id) {
    return DATABASE_ID.matcher(id).matches();
  }

  /**
   * Parses and validates a release manifest.
   *
   * @param bytes the content of the manifest file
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

    // assumption: a manifest without a schema has the oldest format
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
   * Returns the last update time from the manifest, or {@code fileTime} if the manifest has none.
   *
   * @param fileTime the time of the manifest file or zip entry
   * @return the last update time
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
   * Checks that a file path from the manifest stays inside the release folder. The path must be
   * relative and {@code /}-separated, without empty, {@code .} or {@code ..} parts, without
   * backslashes or colons, and must not be the manifest itself.
   *
   * @param path the file path
   * @throws IOException if the path is unsafe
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
