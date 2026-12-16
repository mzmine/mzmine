package io.github.mzmine.modules.tools.mzatlas_databases;

import org.jetbrains.annotations.Nullable;

/**
 * Whether this mzmine can read an mzatlas database release, and if not, which side is outdated.
 * See {@link MzatlasReleaseFormats#compatibilityOf(MzatlasReleaseManifest)}.
 */
public enum MzatlasReleaseCompatibility {
  /**
   * This mzmine can read the release, or the supported formats are unknown.
   */
  COMPATIBLE,
  /**
   * The release is too old for this mzmine. A newer release of the database is needed.
   */
  OUTDATED_RELEASE,
  /**
   * The release needs a newer mzmine version.
   */
  NEEDS_NEWER_MZMINE;

  /**
   * Returns a message for the user.
   *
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
