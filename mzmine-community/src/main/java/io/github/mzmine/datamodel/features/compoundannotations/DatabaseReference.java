package io.github.mzmine.datamodel.features.compoundannotations;

import com.github.benmanes.caffeine.cache.Interner;
import java.io.File;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable provenance shared by annotations from the same source.
 */
public final class DatabaseReference {

  // decision: Share equal metadata while it is still referenced by an annotation or library.
  private static final Interner<DatabaseReference> REFERENCES = Interner.newWeakInterner();

  private final @NotNull String name;
  private final @Nullable File path;
  private final @Nullable String version;

  private DatabaseReference(@NotNull final String name, @Nullable final File path,
      @Nullable final String version) {
    this.name = name;
    this.path = path;
    this.version = version;
  }

  /**
   * @param name    the source name
   * @param path    the source file, if known
   * @param version the source version, if known
   * @return the shared reference for this source
   */
  public static @NotNull DatabaseReference of(@NotNull final String name,
      @Nullable final File path, @Nullable final String version) {
    return REFERENCES.intern(new DatabaseReference(name, path, version));
  }

  /**
   * @param file the database file
   * @return its reference with the last-modified timestamp in ISO 8601 UTC, if available
   */
  public static @NotNull DatabaseReference forFile(@NotNull final File file) {
    final long modified = file.lastModified();
    final String version = modified == 0 ? null
        : DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(modified));
    return of(file.getName(), file, version);
  }

  /**
   * @return the source name
   */
  public @NotNull String name() {
    return name;
  }

  /**
   * @return the source file, if known
   */
  public @Nullable File path() {
    return path;
  }

  /**
   * @return the source version, if known
   */
  public @Nullable String version() {
    return version;
  }

  @Override
  public boolean equals(@Nullable final Object obj) {
    return this == obj || obj instanceof DatabaseReference other && name.equals(other.name)
        && Objects.equals(path, other.path) && Objects.equals(version, other.version);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, path, version);
  }

  @Override
  public @NotNull String toString() {
    return name;
  }
}
