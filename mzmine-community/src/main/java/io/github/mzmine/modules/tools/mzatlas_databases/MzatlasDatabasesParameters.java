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

package io.github.mzmine.modules.tools.mzatlas_databases;

import io.github.mzmine.main.ConfigService;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.impl.CurrentProjectNoDialogParameterSet;
import io.github.mzmine.parameters.parametertypes.ComboParameter;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;

/**
 * Settings of the mzatlas engine, saved in the mzmine configuration: additional database folders,
 * search memory and how long the engine stays loaded. The engine reads them on start. The database
 * manager edits and saves them ({@link #saveEngineSettings}), the install dialog adds new folders
 * ({@link #addDirectory(File)}).
 */
public class MzatlasDatabasesParameters extends CurrentProjectNoDialogParameterSet {

  private static final Logger logger = Logger.getLogger(MzatlasDatabasesParameters.class.getName());

  public static final MzatlasDatabaseDirectoriesParameter additionalDirectories = new MzatlasDatabaseDirectoriesParameter(
      "Additional database folders", """
      Folders that hold mzatlas databases, for example a shared network folder. The engine \
      scans them before the databases installed by you.""", new File[0]);

  public static final MzatlasSearchMemoryParameter searchMemory = new MzatlasSearchMemoryParameter(
      "Search memory", """
      How much of the searched databases the mzatlas engine keeps in memory, so searches do not \
      read spectra from disk. Each database is loaded on its first search. Auto: up to 1/8 of \
      the computer's RAM (8 GiB of 64 GB). All in memory: no limit, every database and spectrum \
      type that is searched stays in memory. Off: read from disk for every search, least \
      memory. Custom: up to the given GiB. Search indexes are always read through the operating \
      system's file cache.""");

  public static final ComboParameter<MzatlasEngineKeepLoaded> keepLoaded = new ComboParameter<>(
      "Keep engine loaded", """
      How long the mzatlas engine keeps the databases in memory after the last search or \
      lookup. A loaded engine holds about 2 to 5 GB. Once it closed, the next search starts it \
      again, and its first GC-EI or MS/MS search takes a few seconds longer. While mzmine is \
      open: the engine stays until mzmine closes, and 10 min after that.""",
      MzatlasEngineKeepLoaded.values(), MzatlasEngineKeepLoaded.DEFAULT);

  public MzatlasDatabasesParameters() {
    super(additionalDirectories, searchMemory, keepLoaded);
  }

  /**
   * Reads the folders from the configuration, which the database manager and the install dialog
   * save on every change.
   *
   * @return the additional database folders, empty if no configuration is loaded (tests)
   */
  public static @NotNull List<File> configuredDirectories() {
    try {
      final ParameterSet parameters = ConfigService.getConfiguration()
          .getModuleParameters(MzatlasDatabasesModule.class);
      return parameters == null ? List.of() : List.of(parameters.getValue(additionalDirectories));
    } catch (RuntimeException e) {
      logger.log(Level.FINE, "no mzatlas database folders configured", e);
      return List.of();
    }
  }

  /**
   * @return the search memory of the configuration, or {@link MzatlasSearchMemory#AUTO} if there is
   * none or it is invalid
   */
  public static @NotNull MzatlasSearchMemory configuredSearchMemory() {
    try {
      final ParameterSet parameters = ConfigService.getConfiguration()
          .getModuleParameters(MzatlasDatabasesModule.class);
      final MzatlasSearchMemory memory =
          parameters == null ? null : parameters.getValue(searchMemory);
      return memory != null && memory.isValid() ? memory : MzatlasSearchMemory.AUTO;
    } catch (RuntimeException e) {
      logger.log(Level.FINE, "no mzatlas search memory configured", e);
      return MzatlasSearchMemory.AUTO;
    }
  }

  /**
   * @return how long the engine stays loaded, or {@link MzatlasEngineKeepLoaded#DEFAULT} if there
   * is no configuration
   */
  public static @NotNull MzatlasEngineKeepLoaded configuredKeepLoaded() {
    try {
      final ParameterSet parameters = ConfigService.getConfiguration()
          .getModuleParameters(MzatlasDatabasesModule.class);
      final MzatlasEngineKeepLoaded value =
          parameters == null ? null : parameters.getValue(keepLoaded);
      return value != null ? value : MzatlasEngineKeepLoaded.DEFAULT;
    } catch (RuntimeException e) {
      logger.log(Level.FINE, "no mzatlas engine keep-loaded setting configured", e);
      return MzatlasEngineKeepLoaded.DEFAULT;
    }
  }

  /**
   * Saves the engine settings in the configuration. The next engine start uses them.
   *
   * @param directories     the additional database folders
   * @param memory          the search memory
   * @param keepLoadedValue how long the engine stays loaded
   * @return true if the configuration was saved
   */
  public static boolean saveEngineSettings(@NotNull List<File> directories,
      @NotNull MzatlasSearchMemory memory, @NotNull MzatlasEngineKeepLoaded keepLoadedValue) {
    final ParameterSet parameters = ConfigService.getConfiguration()
        .getModuleParameters(MzatlasDatabasesModule.class);
    if (parameters == null) {
      return false;
    }
    parameters.setParameter(additionalDirectories, directories.toArray(File[]::new));
    parameters.setParameter(searchMemory, memory);
    parameters.setParameter(keepLoaded, keepLoadedValue);
    return ConfigService.saveUserConfig();
  }

  /**
   * Adds a folder to the end of the additional folders and saves the configuration. Databases in
   * earlier folders hide databases with the same id in later folders.
   *
   * @param directory the folder to add
   * @return true if the folder is in the saved configuration
   */
  public static boolean addDirectory(@NotNull File directory) {
    final ParameterSet parameters = ConfigService.getConfiguration()
        .getModuleParameters(MzatlasDatabasesModule.class);
    if (parameters == null) {
      return false;
    }
    final File added = directory.getAbsoluteFile();
    final List<File> directories = new ArrayList<>(
        List.of(parameters.getValue(additionalDirectories)));
    if (directories.stream().anyMatch(listed -> listed.getAbsoluteFile().equals(added))) {
      return true;
    }
    directories.add(added);
    parameters.setParameter(additionalDirectories, directories.toArray(File[]::new));
    return ConfigService.saveUserConfig();
  }
}
