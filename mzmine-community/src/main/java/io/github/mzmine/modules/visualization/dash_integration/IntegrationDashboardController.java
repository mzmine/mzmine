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

package io.github.mzmine.modules.visualization.dash_integration;

import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.featuredata.FeatureDataUtils;
import io.github.mzmine.datamodel.featuredata.IonTimeSeries;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.FeatureList.FeatureListAppliedMethod;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.SimpleFeatureListAppliedMethod;
import io.github.mzmine.javafx.mvci.FxController;
import io.github.mzmine.javafx.mvci.FxViewBuilder;
import io.github.mzmine.javafx.properties.PropertyUtils;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.modules.dataprocessing.featdet_baselinecorrection.BaselineCorrectionModule;
import io.github.mzmine.modules.dataprocessing.featdet_baselinecorrection.BaselineCorrectionParameters;
import io.github.mzmine.modules.dataprocessing.featdet_baselinecorrection.BaselineCorrector;
import io.github.mzmine.modules.dataprocessing.featdet_baselinecorrection.BaselineCorrectors;
import io.github.mzmine.modules.dataprocessing.featdet_manualintegration.ManualIntegrationModule;
import io.github.mzmine.modules.dataprocessing.featdet_manualintegration.ManualIntegrationParameters;
import io.github.mzmine.modules.dataprocessing.featdet_smoothing.FeatureSmoothingOptions;
import io.github.mzmine.modules.dataprocessing.featdet_smoothing.SmoothingAlgorithm;
import io.github.mzmine.modules.dataprocessing.featdet_smoothing.SmoothingModule;
import io.github.mzmine.modules.dataprocessing.featdet_smoothing.SmoothingParameters;
import io.github.mzmine.modules.dataprocessing.featdet_smoothing.loess.LoessSmoothingParameters;
import io.github.mzmine.modules.visualization.projectmetadata.table.columns.MetadataColumn;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.parametertypes.IntegerParameter;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnumComboParameter;
import io.github.mzmine.project.ProjectService;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import javafx.collections.MapChangeListener;
import javafx.collections.ObservableList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class IntegrationDashboardController extends FxController<IntegrationDashboardModel> {

  // hands each dashboard instance (= session) a unique id, so an applied method can be tied to the
  // session that produced it
  private static final AtomicInteger SESSION_COUNTER = new AtomicInteger(0);

  private final int sessionId = SESSION_COUNTER.incrementAndGet();

  public IntegrationDashboardController() {
    super(new IntegrationDashboardModel());

    model.featureListProperty().subscribe(flist -> {
      model.getFeatureTableFx().setFeatureList(flist);
      model.postProcessingMethodProperty().set(extractPostProcessingMethod(flist));
      updateSortedFiles();
    });

    // commit pending manual integrations to the old feature list before switching, then start fresh
    model.featureListProperty().addListener((_, oldFlist, _) -> {
      commitManualIntegrationsTo(oldFlist);
      model.clearManualIntegrations();
    });

    // commit accumulated manual integrations as a single applied method when the selected row changes
    model.rowProperty().addListener((_, _, _) -> commitAppliedMethod());

    model.sortOptionProperty().subscribe(_ -> updateSortedFiles());

    // re-sort when feature data entries change (area values may have updated)
    model.featureDataEntriesProperty().addListener(
        (MapChangeListener<RawDataFile, FeatureIntegrationData>) _ -> {
          if (model.getSortOption().isArea()) {
            updateSortedFiles();
          }
        });

    // the offset may never be larger than the number of files
    model.sortedFilesProperty().subscribe(files -> model.setGridPaneFileOffset(
        Math.max(Math.min(model.getGridPaneFileOffset(), files.size() - 1), 0)));
    PropertyUtils.onChange(() -> onTaskThread(new FeatureIntegrationDataCalcTask(model)),
        model.rowProperty(), model.applyPostProcessingProperty());
  }

  private void updateSortedFiles() {
    final List<io.github.mzmine.datamodel.RawDataFile> files = model.getFeatureList()
        .getRawDataFiles();
    final IntegrationDashboardSortOption sort = model.getSortOption();

    if (sort.isMetadata()) {
      final MetadataColumn<?> sortingCol = sort.metadataColumn();
      model.setSortedFiles(files.stream().sorted(Comparator.comparing(
          file -> Objects.requireNonNullElse(
              ProjectService.getMetadata().getValue(sortingCol, file), "").toString())).toList());
    } else if (sort.isArea()) {
      final IntegrationDashboardAreaSortDirection areaSort = sort.areaSortDirection();
      final Map<io.github.mzmine.datamodel.RawDataFile, Float> areaMap = new HashMap<>();
      for (final io.github.mzmine.datamodel.RawDataFile file : files) {
        final FeatureIntegrationData data = model.getFeatureDataEntries().get(file);
        final float area =
            (data != null && data.feature() != null) ? FeatureDataUtils.calculateArea(
                data.feature()) : 0f;
        areaMap.put(file, area);
      }
      final Comparator<io.github.mzmine.datamodel.RawDataFile> cmp = Comparator.comparingDouble(
          f -> areaMap.getOrDefault(f, 0f));
      model.setSortedFiles(
          files.stream().sorted(areaSort == IntegrationDashboardAreaSortDirection.ASCENDING ? cmp : cmp.reversed())
              .toList());
    } else {
      model.setSortedFiles(List.copyOf(files));
    }
  }

  /**
   * @param flist the feature list with applied methods
   * @return the smoother of the first smoothing step that smoothed RT, null if there is none
   */
  private static @Nullable SmoothingAlgorithm extractSmoother(
      @NotNull final ModularFeatureList flist) {
    final List<ParameterSet> smoothingParams = ParameterUtils.getModuleCalls(
            flist.getAppliedMethods(), SmoothingModule.class).stream()
        .map(FeatureListAppliedMethod::getParameters).toList();
    for (ParameterSet ps : smoothingParams) {
      // find the smoothing step that smoothed RT
      final ModuleOptionsEnumComboParameter<FeatureSmoothingOptions> smoothingParam = ps.getParameter(
          SmoothingParameters.smoothingAlgorithm);
      final ParameterSet smootherParams = smoothingParam.getEmbeddedParameters();
      if (smootherParams == null) {
        // no algorithm selected, e.g., an option removed after the project was saved
        continue;
      }
      OptionalParameter<IntegerParameter> rtSmoothing = smootherParams.getParameter(
          LoessSmoothingParameters.rtSmoothing);
      if (!rtSmoothing.getValue()) {
        continue;
      }
      return FeatureSmoothingOptions.createSmoother(ps);
    }
    return null;
  }

  /**
   * @param flist the feature list with applied methods
   * @return the baseline corrector of the latest baseline correction step, null if there is none
   * or its algorithm is not selected
   */
  private static @Nullable BaselineCorrector extractBaselineCorrector(
      @NotNull final ModularFeatureList flist) {
    final FeatureListAppliedMethod blMethod = ParameterUtils.getLatestModuleCall(
        flist.getAppliedMethods(), BaselineCorrectionModule.class);
    BaselineCorrector corrector = null;
    if (blMethod != null) {
      final BaselineCorrectors correctorParam = blMethod.getParameters()
          .getParameter(BaselineCorrectionParameters.correctionAlgorithm).getValue();
      // null if no algorithm is selected, e.g., an option removed after the project was saved
      if (correctorParam != null) {
        corrector = correctorParam.getModuleInstance()
            .newInstance(blMethod.getParameters(), flist.getMemoryMapStorage(), flist);
      }
    }
    return corrector;
  }

  @Override
  protected @NotNull FxViewBuilder<IntegrationDashboardModel> getViewBuilder() {
    return new IntegrationDashboardViewBuilder(model);
  }

  public void setFeatureList(@Nullable ModularFeatureList flist) {
    if (flist == null) {
      return;
    }
    model.setFeatureList(flist);
  }

  /** Selects a row on the JavaFX thread without changing the active feature list. */
  public void selectRow(final @NotNull FeatureListRow row) {
    onGuiThread(() -> model.setRow(row));
  }


  /**
   * Commits the manual integrations accumulated in this session to the current feature list as a
   * single {@link ManualIntegrationModule} applied method. Safe to call repeatedly - a previous
   * dashboard applied method is replaced rather than duplicated.
   */
  public void commitAppliedMethod() {
    commitManualIntegrationsTo(model.getFeatureList());
  }

  private void commitManualIntegrationsTo(@Nullable ModularFeatureList flist) {
    if (flist == null || !model.hasManualIntegrations()) {
      return;
    }

    final ParameterSet params = ConfigService.getConfiguration()
        .getModuleParameters(ManualIntegrationModule.class).cloneParameterSet();
    params.getParameter(ManualIntegrationParameters.flists)
        .setValue(FeatureListsSelectionType.SPECIFIC_FEATURELISTS, new FeatureList[]{flist});
    params.getParameter(ManualIntegrationParameters.entries)
        .setValue(model.getManualIntegrations());
    params.setParameter(ManualIntegrationParameters.applyPostProcessing,
        model.isApplyPostProcessing());
    params.setParameter(ManualIntegrationParameters.sessionId, sessionId);

    // replace, not duplicate, but only this session's own record and only if it is still the last
    // applied method. A reopened dashboard (new session id) or a record buried under later steps is
    // left untouched, so a new record is appended instead.
    final ObservableList<FeatureListAppliedMethod> methods = flist.getAppliedMethods();
    if (!methods.isEmpty()) {
      final FeatureListAppliedMethod last = methods.getLast();
      if (last.getModule() instanceof ManualIntegrationModule && Objects.equals(sessionId,
          last.getParameters().getValue(ManualIntegrationParameters.sessionId))) {
        methods.removeLast();
      }
    }
    flist.addDescriptionOfAppliedTask(
        new SimpleFeatureListAppliedMethod(ManualIntegrationModule.class, params, Instant.now()));
  }

  public <S extends Scan, T extends IonTimeSeries<S>> Function<@NotNull T, @NotNull T> extractPostProcessingMethod(
      ModularFeatureList flist) {
    final SmoothingAlgorithm smoother = extractSmoother(flist);
    // todo: baseline corrector needs the full chromatogram, only a subset is computed in the dashboard
    final BaselineCorrector corrector = null;
//    final BaselineCorrector corrector = extractBaselineCorrector(flist);

    return its -> {
      if (!model.isApplyPostProcessing()) {
        return its;
      }

      final T smoothedRt;
      if (smoother != null) {
        final double @Nullable [] rtSmoothedIntensities = smoother.smoothRt(its);
        smoothedRt = (T) its.copyAndReplace(flist.getMemoryMapStorage(), rtSmoothedIntensities);
      } else {
        smoothedRt = its;
      }

      final T blCorrected;
      if (corrector != null) {
        blCorrected = corrector.correctBaseline(smoothedRt);
      } else {
        blCorrected = smoothedRt;
      }
      return blCorrected;
    };
  }
}
