package io.github.mzmine.modules.tools.mzatlas_databases;

import java.io.File;
import java.util.List;
import org.jetbrains.annotations.NotNull;

/**
 * Extension points of the database manager: the manager view and the actions around an install of
 * mzatlas database files, registered with
 * {@link MzatlasDatabasesModule#setHooks(MzatlasDatabasesHooks)}. Without a registration every
 * method does nothing, and the files are still installed into the chosen folder.
 */
public interface MzatlasDatabasesHooks {

  /**
   * Show the database manager.
   */
  default void showDatabaseManager() {
  }

  /**
   * The engine's databases, locked ones included, for the database selection of searches and
   * lookups. Called off the JavaFX thread; may start the engine.
   *
   * @return the databases in the engine's order
   * @throws UnsupportedOperationException without a registration, since mzmine community has no
   *                                       engine; registrations throw other runtime exceptions if
   *                                       the engine cannot be started or reached
   */
  default @NotNull List<MzatlasDatabaseInfo> listDatabases() {
    throw new UnsupportedOperationException("mzatlas databases not available in community build.");
  }

  /**
   * Called on the install task's thread before releases are written into {@code folder}: release
   * every file of the databases there, since Windows cannot rename files that are open or mapped.
   *
   * @param folder           the database folder the releases go to
   * @param releasesToInstall the releases that will be installed
   */
  default void beforeInstall(@NotNull File folder,
      @NotNull List<MzatlasArchiveRelease> releasesToInstall) {
  }

  /**
   * Called on the install task's thread after the install ended, also when it failed or was
   * canceled, so views of the installed databases show the new state.
   *
   * @param folder    the database folder the releases went to
   * @param installed the releases that were installed
   */
  default void afterInstall(@NotNull File folder, @NotNull List<MzatlasArchiveRelease> installed) {
  }
}
