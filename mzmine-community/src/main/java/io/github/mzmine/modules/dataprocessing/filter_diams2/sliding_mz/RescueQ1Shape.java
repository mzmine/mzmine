package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import org.jetbrains.annotations.NotNull;

public enum RescueQ1Shape implements UniqueIdSupplier {
  STRICT("Q1 – Strict (4/4)", 4), MILD("Q1 – Mild (4/2)", 2);

  private final String label;
  private final int shorterFlank;

  RescueQ1Shape(final @NotNull String label, final int shorterFlank) {
    this.label = label;
    this.shorterFlank = shorterFlank;
  }

  /**
   * @return the minimum number of non-increasing steps on the shorter Q1 flank
   */
  public int getShorterFlank() {
    return shorterFlank;
  }


  @Override
  public @NotNull String getUniqueID() {
    return name();
  }

  @Override
  public @NotNull String toString() {
    return label;
  }
}
