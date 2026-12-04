package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import org.jetbrains.annotations.NotNull;

public enum FragmentRescueMode implements UniqueIdSupplier {
  OFF("Off"), LIPIDOMICS("Lipidomics"), METABOLOMICS("Metabolomics"), CUSTOM("Custom");

  private final String label;

  FragmentRescueMode(final @NotNull String label) {
    this.label = label;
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
