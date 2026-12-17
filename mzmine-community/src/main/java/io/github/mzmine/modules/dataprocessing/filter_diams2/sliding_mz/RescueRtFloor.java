package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import org.jetbrains.annotations.NotNull;

public enum RescueRtFloor implements UniqueIdSupplier {
  STRICT("RT – Strict (r ≥ 0)", 0d), MILD("RT – Mild (r ≥ −0.2)", -0.2d);

  private final String label;
  private final double minPearson;

  RescueRtFloor(final @NotNull String label, final double minPearson) {
    this.label = label;
    this.minPearson = minPearson;
  }

  /**
   * @return the minimum RT Pearson correlation of a rescue candidate
   */
  public double getMinPearson() {
    return minPearson;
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
