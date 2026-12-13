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

package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.modules.MZmineModuleCategory;
import io.github.mzmine.modules.impl.AbstractProcessingModule;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.util.ExitCode;
import java.time.Instant;
import java.util.Collection;
import org.jetbrains.annotations.NotNull;

/**
 * Spectral library search of feature list rows against the spectral libraries imported into mzmine
 * and the mzatlas databases, in one task ({@link UnifiedSpectralLibrarySearchTask}). Matches are
 * stored as spectral library matches.
 */
public class UnifiedSpectralLibrarySearchModule extends AbstractProcessingModule {

  public static final String MODULE_NAME = "Spectral library search (mzatlas)";

  private static volatile @NotNull MzatlasSearchHooks hooks = new MzatlasSearchHooks() {
  };

  /**
   * Register the search of the mzatlas databases; mzmine pro calls this at startup.
   *
   * @param searchHooks the hooks used from now on
   */
  public static void setHooks(final @NotNull MzatlasSearchHooks searchHooks) {
    hooks = searchHooks;
  }

  /**
   * @return the registered hooks; without registration no mzatlas database is searched
   */
  public static @NotNull MzatlasSearchHooks getHooks() {
    return hooks;
  }

  public UnifiedSpectralLibrarySearchModule() {
    super(MODULE_NAME, UnifiedSpectralLibrarySearchParameters.class,
        MZmineModuleCategory.ANNOTATION,
        "Search feature list rows against imported spectral libraries and mzatlas databases "
            + "(GC-EI and MS2 identity).");
  }

  @Override
  public @NotNull ExitCode runModule(@NotNull final MZmineProject project,
      @NotNull final ParameterSet parameters, @NotNull final Collection<Task> tasks,
      @NotNull final Instant moduleCallDate) {
    final ModularFeatureList[] featureLists = parameters.getValue(
        UnifiedSpectralLibrarySearchParameters.featureLists).getMatchingFeatureLists();
    if (featureLists.length == 0) {
      return ExitCode.OK;
    }
    // One task owns all feature lists: library matching and the engine parallelise internally, so
    // per-list tasks would only oversubscribe.
    tasks.add(new UnifiedSpectralLibrarySearchTask(parameters, featureLists, moduleCallDate));
    return ExitCode.OK;
  }
}
