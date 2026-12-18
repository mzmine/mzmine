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

package io.github.mzmine.modules.dataprocessing.filter_diams2;

import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.SimpleFeatureListAppliedMethod;
import io.github.mzmine.modules.dataprocessing.filter_diams2.auto.DiaAutoModule;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.parametertypes.submodules.ValueWithParameters;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.taskcontrol.operations.TaskSubProcessor;
import io.github.mzmine.util.MemoryMapStorage;
import java.time.Instant;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class DiaMs2CorrTask extends AbstractTask {

  private static final Logger logger = Logger.getLogger(DiaMs2CorrTask.class.getName());

  private final ModularFeatureList flist;
  private final DiaMs2CorrParameters parameters;
  private final int workers;
  /**
   * Created in {@link #run()} after the algorithm was selected for this file
   */
  private volatile @Nullable TaskSubProcessor logic;

  /**
   * @param storage destination for generated spectra and features
   * @param moduleCallDate processing timestamp
   * @param flist single-sample feature list
   * @param parameters selected DIA algorithm and parameters
   * @param workers thread budget for this sample including its own thread
   */
  protected DiaMs2CorrTask(final @Nullable MemoryMapStorage storage, final @NotNull Instant moduleCallDate,
      final @NotNull ModularFeatureList flist, final @NotNull ParameterSet parameters, final int workers) {
    super(storage, moduleCallDate);

    this.workers = workers;
    this.flist = flist;
    this.parameters = (DiaMs2CorrParameters) parameters;
  }

  /** @return the worker budget for this sample, including the thread executing this task */
  public int getWorkers() {
    return workers;
  }

  @Override
  public String getTaskDescription() {
    final TaskSubProcessor current = logic;
    return current != null ? current.getTaskDescription()
        : "Selecting DIA algorithm for " + flist.getName();
  }

  @Override
  public double getFinishedPercentage() {
    final TaskSubProcessor current = logic;
    return current != null ? current.getFinishedPercentage() : 0d;
  }

  @Override
  public void run() {
    setStatus(TaskStatus.PROCESSING);

    if (flist.getNumberOfRawDataFiles() != 1) {
      error(
          "Cannot build DIA MS2 for feature lists with more than one raw data file. Run DIA pseudo MS2 builder before alignment.");
      return;
    }

    // auto selects the algorithm per file, the applied method records the selected one
    final RawDataFile file = flist.getRawDataFile(0);
    final DiaMs2CorrParameters appliedParameters = DiaAutoModule.resolve(file, parameters);
    if (appliedParameters == null) {
      // auto skips non DIA files, nothing was processed so no applied method
      setStatus(TaskStatus.FINISHED);
      return;
    }
    final ValueWithParameters<DiaCorrelationOptions> corrModule = appliedParameters.getParameter(
        DiaMs2CorrParameters.algorithm).getValueWithParameters();
    logger.info(() -> "%s: building DIA pseudo MS2 with %s. Parameters: %s".formatted(
        file.getName(), corrModule.value(),
        ParameterUtils.streamParametersDeep(corrModule.parameters())
            .map(p -> p.getName() + ": " + p.getValue()).collect(Collectors.joining(", "))));

    final TaskSubProcessor current = corrModule.value()
        .createLogicTask(flist, appliedParameters, corrModule.parameters(), this);
    logic = current;
    current.process();

    if (isCanceled()) {
      return;
    }

    flist.getAppliedMethods().add(
        new SimpleFeatureListAppliedMethod(DiaMs2CorrModule.class, appliedParameters,
            getModuleCallDate()));
    setStatus(TaskStatus.FINISHED);

  }
}
