package io.github.mzmine.util.spectraldb.entry;

import com.github.benmanes.caffeine.cache.Interner;
import java.io.File;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable source metadata shared by entries from the same library.
 */
public final class SpectralLibraryReference {

  // decision: Reuse equal metadata while it is still referenced by a library or entry.
  private static final Interner<SpectralLibraryReference> REFERENCES = Interner.newWeakInterner();

  private final @NotNull String name;
  private final @Nullable File path;
  private final @Nullable String version;

  private SpectralLibraryReference(@NotNull final String name, @Nullable final File path,
      @Nullable final String version) {
    this.name = name;
    this.path = path;
    this.version = version;
  }

  /**
   * @param name    the library name
   * @param path    the source file, if known
   * @param version the library version, if known
   * @return the shared reference for this source
   */
  public static @NotNull SpectralLibraryReference of(@NotNull final String name,
      @Nullable final File path, @Nullable final String version) {
    return REFERENCES.intern(new SpectralLibraryReference(name, path, version));
  }

  /**
   * @return the library name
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
   * @return the library version, if known
   */
  public @Nullable String version() {
    return version;
  }

  @Override
  public boolean equals(@Nullable final Object obj) {
    return this == obj || obj instanceof SpectralLibraryReference other && name.equals(other.name)
        && Objects.equals(path, other.path) && Objects.equals(version, other.version);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, path, version);
  }
}
