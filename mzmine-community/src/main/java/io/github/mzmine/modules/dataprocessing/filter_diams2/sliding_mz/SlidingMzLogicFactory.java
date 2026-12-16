package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrTask;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.taskcontrol.operations.TaskSubProcessor;
import org.jetbrains.annotations.NotNull;

/**
 * Creates the sliding m/z deconvolution of one sample. The implementation is provided by mzmine pro
 * and registered at startup with {@link DiaSlidingMzModule#registerLogic(SlidingMzLogicFactory)}.
 */
@FunctionalInterface
public interface SlidingMzLogicFactory {

  /**
   * @param flist       single-sample feature list
   * @param mainParam   parameters of the DIA pseudo MS2 builder
   * @param moduleParam {@link DiaSlidingMzParameters} of this run
   * @param mainTask    the sample task that runs the logic
   * @return the logic of this sample
   */
  @NotNull TaskSubProcessor create(@NotNull ModularFeatureList flist,
      @NotNull DiaMs2CorrParameters mainParam, @NotNull ParameterSet moduleParam,
      @NotNull DiaMs2CorrTask mainTask);
}
