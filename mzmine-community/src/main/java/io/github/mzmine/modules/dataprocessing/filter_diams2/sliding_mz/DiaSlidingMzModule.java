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

package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaCorrelationModule;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrParameters;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrTask;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.taskcontrol.operations.AbstractTaskSubProcessor;
import io.github.mzmine.taskcontrol.operations.TaskSubProcessor;
import java.util.concurrent.atomic.AtomicReference;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Sliding m/z isolation option of the DIA pseudo MS2 builder. The deconvolution is provided by
 * mzmine pro through {@link #registerLogic(SlidingMzLogicFactory)}.
 */
public class DiaSlidingMzModule implements DiaCorrelationModule {

  static final String PRO_REQUIRED = "Sliding m/z window DIA deconvolution requires mzmine pro.";
  private static final AtomicReference<@Nullable SlidingMzLogicFactory> LOGIC = new AtomicReference<>();

  /**
   * Registers the deconvolution, replacing a previous one.
   *
   * @param factory the logic or null to remove it
   */
  public static void registerLogic(final @Nullable SlidingMzLogicFactory factory) {
    LOGIC.set(factory);
  }

  /**
   * @return whether a deconvolution was registered
   */
  public static boolean isLogicAvailable() {
    return LOGIC.get() != null;
  }

  @Override
  public TaskSubProcessor createLogicTask(@NotNull ModularFeatureList flist,
      @NotNull DiaMs2CorrParameters mainParam, @NotNull ParameterSet moduleParam,
      @NotNull DiaMs2CorrTask mainTask) {
    final SlidingMzLogicFactory factory = LOGIC.get();
    if (factory != null) {
      return factory.create(flist, mainParam, moduleParam, mainTask);
    }
    // the parameter check reports this earlier, this covers batches that skip the check
    return new AbstractTaskSubProcessor(mainTask) {
      @Override
      public void process() {
        mainTask.error(PRO_REQUIRED);
      }

      @Override
      public @NotNull String getTaskDescription() {
        return PRO_REQUIRED;
      }

      @Override
      public double getFinishedPercentage() {
        return 0;
      }
    };
  }

  @Override
  public @NotNull String getName() {
    return "Sliding m/z isolation";
  }

  @Override
  public @Nullable Class<? extends ParameterSet> getParameterSetClass() {
    return DiaSlidingMzParameters.class;
  }
}
