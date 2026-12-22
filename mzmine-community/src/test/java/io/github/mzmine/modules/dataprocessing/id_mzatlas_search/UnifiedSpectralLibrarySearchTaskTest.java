package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.modules.tools.mzatlas_databases.MzatlasDatabasesHooks;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.MemoryMapStorage;
import java.time.Instant;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The mzatlas part of the spectral library search runs only through the registered
 * {@link MzatlasDatabasesHooks}, and only with the databases turned on. The project has no imported
 * libraries, so the hooks decide whether anything is searched.
 */
class UnifiedSpectralLibrarySearchTaskTest {

  /** The hooks registered before each test, restored after it. */
  private MzatlasDatabasesHooks registeredHooks;

  @BeforeEach
  void emptyProject() {
    registeredHooks = MzatlasDatabasesHooks.HOOKS.get();
    ProjectService.getProjectManager().setCurrentProject(new MZmineProjectImpl());
  }

  @AfterEach
  void restoreHooks() {
    MzatlasDatabasesHooks.HOOKS.set(registeredHooks);
    ProjectService.getProjectManager().setCurrentProject(new MZmineProjectImpl());
  }

  @Test
  void registeredMzatlasSearchRuns() {
    final RecordingHooks hooks = new RecordingHooks();
    MzatlasDatabasesHooks.HOOKS.set(hooks);

    final Task task = searchTask(true);
    task.run();

    Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
    Assertions.assertEquals(1, hooks.calls);
    Assertions.assertFalse(hooks.librariesSearched);
    Assertions.assertNotNull(hooks.search);
    Assertions.assertEquals(TaskStatus.FINISHED, hooks.search.getStatus());
  }

  @Test
  void turnedOffDatabasesAreNotSearched() {
    final RecordingHooks hooks = new RecordingHooks();
    MzatlasDatabasesHooks.HOOKS.set(hooks);

    final Task task = searchTask(false);
    task.run();

    Assertions.assertEquals(0, hooks.calls);
    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
  }

  @Test
  void withoutRegistrationOnlyImportedLibrariesAreSearched() {
    // the hooks of mzmine community without registration
    MzatlasDatabasesHooks.HOOKS.set(new MzatlasDatabasesHooks() {
    });
    final Task task = searchTask(true);
    task.run();

    // mzmine community: nothing to search without imported libraries
    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertTrue(task.getErrorMessage().startsWith("No spectral library to search"),
        task.getErrorMessage());
  }

  /**
   * @param databases whether the mzatlas databases are selected
   * @return a search of no feature lists
   */
  private static @NotNull Task searchTask(final boolean databases) {
    final ParameterSet parameters =
        new UnifiedSpectralLibrarySearchParameters().cloneParameterSet();
    parameters.setParameter(UnifiedSpectralLibrarySearchParameters.databases, databases);
    return new UnifiedSpectralLibrarySearchTask(new MZmineProjectImpl(), parameters,
        new ModularFeatureList[0],
        Instant.now());
  }

  /**
   * Records the calls and returns a search that finishes at once.
   */
  private static final class RecordingHooks implements MzatlasDatabasesHooks {

    private int calls;
    private boolean librariesSearched;
    private @Nullable Task search;

    @Override
    public @Nullable Task createSearchTask(@NotNull final ParameterSet parameters,
        @NotNull final ModularFeatureList[] featureLists, final boolean librariesSearched,
        @Nullable final MemoryMapStorage storage, @NotNull final Instant moduleCallDate) {
      calls++;
      this.librariesSearched = librariesSearched;
      search = new FinishingTask();
      return search;
    }
  }

  /**
   * A search that finds nothing.
   */
  private static final class FinishingTask extends AbstractTask {

    private FinishingTask() {
      super(null, Instant.now());
    }

    @Override
    public void run() {
      setStatus(TaskStatus.FINISHED);
    }

    @Override
    public String getTaskDescription() {
      return "mzatlas search stub";
    }

    @Override
    public double getFinishedPercentage() {
      return 1;
    }
  }
}
