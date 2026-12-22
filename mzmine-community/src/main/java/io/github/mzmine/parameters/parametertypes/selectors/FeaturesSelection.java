package io.github.mzmine.parameters.parametertypes.selectors;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.Feature;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Selection of single features. Only keeps references, so that the features are always evaluated on
 * a specific project and are not kept in memory by parameters.
 *
 * @param references the selected features in selection order
 */
public record FeaturesSelection(@NotNull List<@NotNull FeatureReference> references) {

  public FeaturesSelection {
    references = List.copyOf(references);
  }

  /**
   * An empty selection
   */
  public FeaturesSelection() {
    this(List.of());
  }

  /**
   * @param features features that are assigned to a row of a feature list
   * @return a selection of these features
   */
  public static @NotNull FeaturesSelection of(
      @NotNull final Collection<? extends @NotNull Feature> features) {
    return new FeaturesSelection(features.stream().map(FeatureReference::of).toList());
  }

  /**
   * @param project the features are searched in this project
   * @return the selected features that are in the project. May be fewer than {@link #references()}
   */
  public @NotNull List<@NotNull Feature> getMatchingFeatures(@NotNull final MZmineProject project) {
    return references.stream().map(reference -> reference.getMatchingFeature(project))
        .filter(Objects::nonNull).toList();
  }

  /**
   * Identifies a feature by its feature list, row, and raw data file.
   *
   * @param featureList the feature list, found by name if the original instance is not available
   * @param rowId       the row ID in the feature list
   * @param rawFileName the name of the raw data file
   */
  public record FeatureReference(@NotNull FeatureListPlaceholder featureList, int rowId,
                                 @NotNull String rawFileName) {

    /**
     * @param feature a feature that is assigned to a row of a feature list
     * @return a reference to the feature
     */
    public static @NotNull FeatureReference of(@NotNull final Feature feature) {
      final FeatureListRow row = feature.getRow();
      final RawDataFile file = feature.getRawDataFile();
      if (row == null || file == null) {
        throw new IllegalArgumentException(
            "Can only select features that are assigned to a row and a raw data file.");
      }
      return new FeatureReference(
          new FeatureListPlaceholder((ModularFeatureList) feature.getFeatureList()), row.getID(),
          file.getName());
    }

    /**
     * @param project the feature is searched in this project
     * @return the feature or null if it is not in the project
     */
    public @Nullable Feature getMatchingFeature(@NotNull final MZmineProject project) {
      final ModularFeatureList flist = featureList.getMatchingFeatureList(project);
      final FeatureListRow row = flist == null ? null : flist.findRowByID(rowId);
      if (row == null) {
        return null;
      }
      return flist.getRawDataFiles().stream().filter(file -> file.getName().equals(rawFileName))
          .findFirst().map(row::getFeature).orElse(null);
    }

    // placeholders have no equals, compare by name so that a loaded reference equals the saved one
    @Override
    public boolean equals(@Nullable final Object o) {
      return o instanceof FeatureReference that && rowId == that.rowId && rawFileName.equals(
          that.rawFileName) && Objects.equals(featureList.getName(), that.featureList.getName());
    }

    @Override
    public int hashCode() {
      return Objects.hash(featureList.getName(), rowId, rawFileName);
    }

    @Override
    public @NotNull String toString() {
      return "%s, row %d: %s".formatted(featureList.getName(), rowId, rawFileName);
    }
  }
}
