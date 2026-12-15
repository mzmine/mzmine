package io.github.mzmine.modules.tools.mzatlas_databases;

import org.jetbrains.annotations.Nullable;

/**
 * Whether the mzatlas engine of this mzmine can read a release, and if not, which side is outdated.
 * See {@link MzatlasReleaseFormats#compatibilityOf(MzatlasReleaseManifest)}.
 */
public enum MzatlasReleaseCompatibility {
  /**
   * The engine reads the release, or its formats are not known.
   */
  COMPATIBLE,
  /**
   * The release was built for an older mzmine: a newer release of the database fixes it.
   */
  OUTDATED_RELEASE,
  /**
   * The release was built for a newer mzmine: updating mzmine fixes it.
   */
  NEEDS_NEWER_MZMINE;

  /**
   * @return why the release cannot be used, or {@code null} if it can
   */
  public @Nullable String problem() {
    return switch (this) {
      case COMPATIBLE -> null;
      case OUTDATED_RELEASE -> "built for an older mzmine, install a newer release of the database";
      case NEEDS_NEWER_MZMINE -> "needs a newer mzmine, update mzmine to use it";
    };
  }
}
