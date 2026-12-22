/*
 * Copyright (c) 2004-2026 The mzmine Development Team
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 */

package io.github.mzmine.modules.dataanalysis.pca_new;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.datamodel.features.compoundlist.CompoundRow;
import io.github.mzmine.datamodel.features.compoundlist.CompoundRowSelection;
import io.github.mzmine.datamodel.statistics.FeaturesDataTable;
import io.github.mzmine.gui.chartbasics.listener.RegionSelectionListener;
import io.github.mzmine.gui.chartbasics.simplechart.datasets.DatasetAndRenderer;
import io.github.mzmine.modules.MZmineModule;
import io.github.mzmine.modules.dataanalysis.utils.StatisticUtils;
import io.github.mzmine.modules.dataanalysis.utils.scaling.ScalingFunctions;
import io.github.mzmine.modules.visualization.projectmetadata.SampleTypeFilter;
import io.github.mzmine.modules.visualization.projectmetadata.table.MetadataTable;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.statistics.AbundanceDataTablePreparationConfig;
import io.github.mzmine.taskcontrol.AbstractFeatureListTask;
import io.github.mzmine.util.FeatureListUtils;
import io.github.mzmine.util.MemoryMapStorage;
import java.awt.geom.Path2D;
import java.time.Instant;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class PCALoadingsExtractionTask extends AbstractFeatureListTask {

  private final MZmineProject project;
  private final ModularFeatureList sourceFlist;
  private final ModularFeatureList resultFlist;

  protected PCALoadingsExtractionTask(@Nullable MemoryMapStorage storage,
      @NotNull Instant moduleCallDate, @NotNull ParameterSet parameters,
      @NotNull Class<? extends MZmineModule> moduleClass, MZmineProject project) {
    super(storage, moduleCallDate, parameters, moduleClass);
    this.project = project;
    sourceFlist = parameters.getValue(PCALoadingsExtractionParameters.flist)
        .getMatchingFeatureLists(project)[0];
    resultFlist = FeatureListUtils.createCopy(sourceFlist, " extracted", storage, false);
  }

  @Override
  protected @NotNull List<FeatureList> getProcessedFeatureLists() {
    return List.of(resultFlist);
  }

  @Override
  protected void process() {
    final var param = (PCALoadingsExtractionParameters) parameters;
    final PCAModel pcaModel = param.toPcaModel(project);

    // prepare data
    prepareData(project.getProjectMetadata(), pcaModel, param.getValue(PCALoadingsExtractionParameters.rowSelection));

    final PCAUpdateTask task = new PCAUpdateTask("task", pcaModel);
    if (!task.checkPreConditions()) {
      error("Cannot build PCA. Please check the parameters, metadata may be missing.");
      return;
    }

    task.process();
    task.updateGuiModel();
    final List<PCALoadingsProvider> loadingProviders = pcaModel.getLoadingsDatasets().stream()
        .map(DatasetAndRenderer::dataset)
        .filter(ds -> ds.getValueProvider() instanceof PCALoadingsProvider)
        .map(ds -> (PCALoadingsProvider) ds.getValueProvider()).toList();
    final List<Path2D> regions = param.getValue(PCALoadingsExtractionParameters.regions).stream()
        .map(RegionSelectionListener::getShape).toList();

    // identity map, so a row that falls into several regions is only copied once
    final Map<FeatureListRow, ModularFeatureListRow> rowMapping = new IdentityHashMap<>();
    for (Path2D region : regions) {
      for (PCALoadingsProvider loadings : loadingProviders) {
        for (int i = 0; i < loadings.getValueCount(); i++) {
          if (!region.contains(loadings.getDomainValue(i), loadings.getRangeValue(i))) {
            continue;
          }
          final FeatureListRow plotted = loadings.getItemObject(i);
          // decision: compounds are extracted as their member feature rows
          final List<FeatureListRow> rows =
              plotted instanceof CompoundRow compound ? compound.getMemberRows() : List.of(plotted);
          for (FeatureListRow row : rows) {
            rowMapping.computeIfAbsent(row,
                src -> new ModularFeatureListRow(resultFlist, (ModularFeatureListRow) src, true));
          }
        }
      }
    }
    resultFlist.setRowsApplySort(rowMapping.values().toArray(FeatureListRow[]::new));

    // the relationship maps and the ion identity networks reference rows directly
    FeatureListUtils.transferRowRelationsAndIIN(sourceFlist, resultFlist, rowMapping::get);
    // after all rows are set, row copies keep the source IDs
    FeatureListUtils.copyCompoundListByRowId(sourceFlist, resultFlist, getMemoryMapStorage());
    project.addFeatureList(resultFlist);
  }

  /**
   * Prepares the data table on the same rows as the PCA plot shows.
   *
   * @param pcaModel     the model to set the data table to
   * @param rowSelection the rows used in the plot, only applied if a compound list is present
   */
  private static void prepareData(@NotNull MetadataTable metadata, @NotNull PCAModel pcaModel,
      @NotNull CompoundRowSelection rowSelection) {
    // always apply mean centering for PCA
    final var config = new AbundanceDataTablePreparationConfig(pcaModel.getAbundance(),
        pcaModel.getImputationFunction(), pcaModel.getScalingFunction(),
        ScalingFunctions.MeanCentering);

    // only on samples
    final FeatureList featureList = pcaModel.getFlists().getFirst();

    final SampleTypeFilter sampleFilter = pcaModel.getSampleTypeFilter();
    final List<RawDataFile> selectedSamples = sampleFilter.filterFiles(metadata,
        featureList.getRawDataFiles());
    if (selectedSamples.isEmpty()) {
      pcaModel.setFeatureDataTable(null);
      return;
    }

    // same row choice as PCAController
    final List<FeatureListRow> rows =
        featureList.hasCompoundList() ? List.copyOf(featureList.getRowsCopy(rowSelection))
            : featureList.getRows();
    // only prepare data for list of files
    final FeaturesDataTable dataTable = StatisticUtils.extractAbundancesPrepareData(rows,
        selectedSamples, config);

    pcaModel.setFeatureDataTable(dataTable);
  }

  @Override
  public String getTaskDescription() {
    return "Extracting regions from PCA plot. Recalculating PCA...";
  }
}
