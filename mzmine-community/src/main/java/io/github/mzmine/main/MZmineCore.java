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

package io.github.mzmine.main;

import static java.util.Objects.requireNonNullElse;

import com.vdurmont.semver4j.Semver;
import io.github.mzmine.datamodel.ImagingRawDataFile;
import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.gui.HeadLessDesktop;
import io.github.mzmine.gui.MZmineDesktop;
import io.github.mzmine.gui.MZmineGUI;
import io.github.mzmine.gui.ShutDownHook;
import io.github.mzmine.gui.mainwindow.UsersTab;
import io.github.mzmine.gui.preferences.MZminePreferences;
import io.github.mzmine.javafx.concurrent.threading.FxThread;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.javafx.dialogs.NotificationService;
import io.github.mzmine.javafx.dialogs.NotificationService.NotificationType;
import io.github.mzmine.localbridge.DeepLinkRouter;
import io.github.mzmine.modules.MZmineModule;
import io.github.mzmine.modules.MZmineRunnableModule;
import io.github.mzmine.modules.batchmode.BatchModeModule;
import io.github.mzmine.modules.visualization.projectmetadata.table.MetadataTable;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.ImagingRawDataFileImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.taskcontrol.AllTasksFinishedListener;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.taskcontrol.TaskController;
import io.github.mzmine.taskcontrol.TaskService;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.taskcontrol.impl.WrappedTask;
import io.github.mzmine.util.ExitCode;
import io.github.mzmine.util.MemoryMapStorage;
import io.github.mzmine.util.io.SemverVersionReader;
import io.github.mzmine.util.web.ProxyChangedEvent;
import io.github.mzmine.util.web.ProxyTestUtils;
import io.github.mzmine.util.web.ProxyUtils;
import io.github.mzmine.util.web.proxy.FullProxyConfig;
import io.github.mzmine.util.web.truststore.NativeTrustStoreManager;
import io.mzio.events.AuthRequiredEvent;
import io.mzio.events.EventService;
import io.mzio.mzmine.startup.MZmineCoreArgumentParser;
import io.mzio.mzmine.startup.MZmineExit;
import io.mzio.mzmine.startup.MaxRuntimeWatchdog;
import io.mzio.users.gui.fx.LoginOptions;
import io.mzio.users.gui.fx.UsersController;
import io.mzio.users.user.CurrentUserService;
import io.mzio.users.user.MZmineUser;
import io.mzio.users.user.UserNotificationUtils;
import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * MZmine main class
 */
public final class MZmineCore {

  private static final Logger logger = Logger.getLogger(MZmineCore.class.getName());

  private static final MZmineCore instance = new MZmineCore();
  // the default headless desktop is returned if no other desktop is set (e.g., during start up)
  // it is also used in headless mode
  private final Map<String, MZmineModule> initializedModules = new HashMap<>();


  private MZmineCore() {
    init();
  }

  /**
   * Main method
   */
  public static void main(final String[] args) {
    try {
      printDebugInfo(args);
      DeepLinkRouter.queueLaunchArguments(args);

      final String[] launchArguments = DeepLinkRouter.withoutDeepLinkArguments(args);
      // the argument parser already logs in users from the command line so init trust store
      NativeTrustStoreManager.initTrustStore();
      final MZmineCoreArgumentParser argsParser = new MZmineCoreArgumentParser(launchArguments);
      getInstance().startUp(argsParser);
      launchBatchOrGui(launchArguments, argsParser);

    } catch (Exception ex) {
      StartupSplash.hide();
      logger.log(Level.SEVERE, "Error during mzmine start up", ex);
      exit(null);
    }
  }


  /**
   * Loads the configuration, parses the arguments and initializes everything, but does not launch
   * the batch or gui. Note: not static so it ensures that the {@link MZmineCore#init()} method is
   * called.
   */
  public void startUp(@NotNull final MZmineCoreArgumentParser argsParser) {
    // register first so that GUI and headless (CLI) runs always clean up on exit
    ShutDownHook.register();

    showStartupSplash(argsParser);

    // no-op if an entry point already initialized it before parsing the arguments
    NativeTrustStoreManager.initTrustStore();

    ProxyTestUtils.logProxyState("Proxy on startup:");
    ProxyUtils.applyConfig(FullProxyConfig.defaultConfig());
    ProxyTestUtils.logProxyState("Proxy after default config:");

    // this also changes proxy settings after load
    ArgsToConfigUtils.applyArgsToConfig(argsParser);

    // so log state after load
    ProxyTestUtils.logProxyState("Auto proxy after config loading:");

    // Sync preferences with CurrentUserService->activeUser + Show warning if the currently active user is about to expire
    CurrentUserService.subscribe(user -> {
      if (user != null) {
        checkUserRemainingDays(user);
        ConfigService.getPreferences().setParameter(MZminePreferences.username, user.getUsername());
      }
    });

    addUserRequiredListener();

    // after loading the config and numCores
    TaskService.init(ConfigService.getConfiguration().getNumOfThreads());
  }

  public static void checkUserRemainingDays(MZmineUser user) {
    if (user != null) {
      final EventHandler<ActionEvent> openUserTabAction = _ -> UsersTab.showTab();

      var notification = UserNotificationUtils.getNotificationMessage(user);
      if (notification != null) {
        NotificationService.show(NotificationType.INFO, notification.title(), notification.text(),
            openUserTabAction);
      }
    }
  }

  /**
   * Adds a listener to prompt the user to login if he/she is not logged in.
   */
  private static void addUserRequiredListener() {
    // add event listener
    EventService.subscribe(mzEvent -> {
      if (mzEvent instanceof AuthRequiredEvent(String title, String message)) {
        DialogLoggerUtil.showMessageDialog(title, requireNonNullElse(message, ""));

        if (DesktopService.isGUI()) {
          getDesktop().addTab(UsersTab.showTab());
        } else {
          try {
            if (DesktopService.hasTerminalInput()) {
              UsersController.getInstance()
                  .loginOrRegisterConsoleBlocking(LoginOptions.CLI_TOKEN);
              if (CurrentUserService.isValid()) {
                // login was successful
                return;
              }
            }
            getDesktop().displayMessage(ArgsToConfigUtils.CLI_LOGIN_REQUIRED_MESSAGE);
            MZmineExit.exit(1);
          } catch (Exception ex) {
            getDesktop().displayMessage(ArgsToConfigUtils.CLI_LOGIN_REQUIRED_MESSAGE);
            MZmineExit.exit(1);
          }
        }
      }
      if (mzEvent instanceof ProxyChangedEvent pevent) {
        ConfigService.getPreferences().setProxy(pevent.config());
      }
    });
  }

  public static void printDebugInfo(String[] args) {
    Semver version = SemverVersionReader.getMZmineVersion();
    logger.info("Starting mzmine %s libraries: %s".formatted(version,
        SemverVersionReader.getMZmineProVersion()));
    /*
     * Dump the MZmine and JVM arguments for debugging purposes.
     * Secrets like the CLI token are masked because this is written to the console and log file.
     */
    final String mzmineArgsString = CommandLineArgumentRedactor.redact(args);
    final List<String> jvmArgs = ManagementFactory.getRuntimeMXBean().getInputArguments();
    final String jvmArgsString = String.join(" ", jvmArgs);
    final String classPathString = System.getProperty("java.class.path");
    logger.finest("mzmine arguments: %s".formatted(mzmineArgsString));
    logger.finest("Java VM arguments: %s".formatted(jvmArgsString));
    logger.finest("Java class path: %s".formatted(classPathString));

    /*
     * Report current working and temporary directory
     */
    final String cwd = Paths.get(".").toAbsolutePath().normalize().toString();
    logger.finest("Working directory is %s".formatted(cwd));
    logger.finest(
        "Default temporary directory is %s".formatted(System.getProperty("java.io.tmpdir")));

    final File logFile = ConfigService.getConfiguration().getLogFile();
    logger.finest("Writing log file to %s".formatted(logFile.getAbsolutePath()));
  }

  /**
   * @param args       the program arguments, required to launch the gui.
   * @param argsParser Args parser for easy access to e.g. the batch file.
   */
  public static void launchBatchOrGui(String[] args, MZmineCoreArgumentParser argsParser) {
    // batch mode defined by command line argument
    final File batchFile = argsParser.getBatchFile();
    final boolean isCliBatchProcessing = batchFile != null;
    final boolean keepRunningInHeadless = argsParser.isKeepRunningAfterBatch();
    final boolean headLessMode = (isCliBatchProcessing || keepRunningInHeadless);

    // If we have no arguments, run in GUI mode, otherwise run in batch mode
    if (!headLessMode) {
      launchGui(args);
      return;
    }

    // set headless desktop globally
    DesktopService.setDesktop(new HeadLessDesktop());

    // decision: start before the console login so that a login waiting for input is also ended
    final Duration maxRuntime = argsParser.getMaxRuntime();
    if (isCliBatchProcessing && maxRuntime != null) {
      MaxRuntimeWatchdog.start(maxRuntime);
    }

    // ask for login if terminal input is available
    if (DesktopService.hasTerminalInput() && CurrentUserService.isInvalid()) {
      // requires user
      try {
        logger.info("User login required.");
        UsersController.getInstance()
            .loginOrRegisterConsoleBlocking(LoginOptions.CLI_TOKEN);
      } catch (Exception ex) {
        logger.warning("Console login failed: " + ex.getMessage());
      }
      if (CurrentUserService.isInvalid()) {
        getDesktop().displayMessage(ArgsToConfigUtils.CLI_LOGIN_REQUIRED_MESSAGE);
        MZmineExit.exit(1);
      }
    }

    Task batchTask = null;
    if (batchFile != null) {
      // decision: every batch requires a valid user with a claimed license. Check before the batch
      // starts, also without terminal input where no console login was attempted above
      if (CurrentUserService.isInvalid()) {
        getDesktop().displayMessage(ArgsToConfigUtils.CLI_LOGIN_REQUIRED_MESSAGE);
        MZmineExit.exit(1);
        return;
      }

      // load batch
      if ((!batchFile.exists()) || (!batchFile.canRead())) {
        logger.severe("Cannot read batch file " + batchFile);
        exit(null);
      }

      // change input in batch?
      final String outBaseFile = argsParser.getOutBaseFile();
      final File[] overrideDataFiles = argsParser.getOverrideDataFiles();
      final File overrideMetadataFile = argsParser.getMetadataFile();
      final File[] overrideSpectralLibraryFiles = argsParser.getOverrideSpectralLibrariesFiles();
      final File overrideProjectImport = argsParser.getProjectImport();
      final File overrideCsvDatabase = argsParser.getCsvDatabase();

      // run batch file
      batchTask = BatchModeModule.runBatchFile(ProjectService.getProject(), batchFile,
          overrideDataFiles, overrideMetadataFile, overrideSpectralLibraryFiles, outBaseFile,
          Instant.now(), overrideProjectImport, overrideCsvDatabase);
    }

    // option to keep MZmine running after the batch is finished
    // currently used to test - maybe useful to provide an API to access more data or to run other modules on demand
    if (!keepRunningInHeadless) {
      exit(batchTask);
    }

  }


  private static void launchGui(final @NotNull String[] args) {
    try {
      logger.info("Starting mzmine GUI");
      MZmineGUI.launch();
    } catch (Throwable e) {
      StartupSplash.hide();
      logger.log(Level.SEVERE, "Could not launch mzmine GUI", e);
      MZmineExit.exit(1);
    }
  }

  public static MZmineCore getInstance() {
    return instance;
  }

  /**
   * Exit MZmine (usually used in headless mode)
   */
  public static void exit(final @Nullable Task batchTask) {
    StartupSplash.hide();
    if (isHeadLessMode() && FxThread.isFxInitialized()) {
      // fx might be initialized for graphics export in headless mode - shut it down
      // in GUI mode it is shut down automatically
      Platform.exit();
    }
    if (batchTask != null && batchTask.isFinished()) {
      MZmineExit.exit(0);
    } else {
      MZmineExit.exit(1);
    }
  }

  @NotNull
  public static TaskController getTaskController() {
    return TaskService.getController();
  }

  /**
   * The current desktop or a default headless desktop (e.g., during app startup).
   *
   * @return the current desktop or the default headless desktop if still during app startup
   */
  @NotNull
  public static MZmineDesktop getDesktop() {
    if (DesktopService.getDesktop() instanceof MZmineDesktop mZmineDesktop) {
      return mZmineDesktop;
    }
    throw new IllegalStateException("Desktop was not initialized. Requires mzmineDesktop");
  }

  /**
   * @deprecated replaced by {@link ConfigService#getConfiguration()}
   */
  @Deprecated
  @NotNull
  public static MZmineConfiguration getConfiguration() {
    return ConfigService.getConfiguration();
  }

  /**
   * Returns the instance of a module of given class
   */
  @SuppressWarnings("unchecked")
  public synchronized static <ModuleType extends MZmineModule> ModuleType getModuleInstance(
      Class<ModuleType> moduleClass) {
    if (moduleClass == null) {
      return null;
    }

    ModuleType module = (ModuleType) getInstance().initializedModules.get(moduleClass.getName());

    if (module == null) {

      try {

        logger.finest("Creating an instance of the module " + moduleClass.getName());

        // Create instance and init module
        module = moduleClass.getDeclaredConstructor().newInstance();

        // Add to the module list
        getInstance().initializedModules.put(moduleClass.getName(), module);

      } catch (Throwable e) {
        logger.log(Level.SEVERE, "Could not start module " + moduleClass, e);
        return null;
      }
    }

    return module;
  }

  /**
   * Returns the instance of a module of given class.getName()
   */
  @SuppressWarnings("unchecked")
  public synchronized static MZmineModule getModuleInstance(
      final @Nullable String moduleClassName) {
    if (moduleClassName == null) {
      return null;
    }
    MZmineModule module = getInstance().initializedModules.get(moduleClassName);

    if (module != null) {
      return module;
    }

    try {
      final Class moduleClass = Class.forName(moduleClassName);
      return getModuleInstance(moduleClass);
    } catch (Exception e) {
      return null;
    }
  }

  /**
   *
   * @return An unmodifiable copy of the currently initialized modules.
   */
  public static Collection<MZmineModule> getAllModules() {
    return List.copyOf(getInstance().initializedModules.values());
  }

  /**
   *
   * @return An unmodifiable copy of the currently initialized modules.
   */
  private static Map<String, MZmineModule> getInitializedModules() {
    return Map.copyOf(getInstance().initializedModules);
  }

  @NotNull
  public static Optional<MZmineModule> getModuleForParameterSetIfUnique(ParameterSet parameterSet) {
    final List<MZmineModule> modules = getModulesForParameterSet(parameterSet);
    if (modules.size() == 1) {
      return Optional.of(modules.getFirst());
    } else {
      return Optional.empty();
    }
  }

  @NotNull
  public static List<MZmineModule> getModulesForParameterSet(ParameterSet parameterSet) {
    final String definedName = parameterSet.getModuleNameAttribute();
    final List<MZmineModule> matches = getInitializedModules().entrySet().stream().filter(entry -> {
      final String className = entry.getKey();
      final MZmineModule module = entry.getValue();
      if (module == null) {
        return false;
      }
      if (definedName != null && (definedName.equals(module.getName()) || definedName.equals(
          className))) {
        return true;
      }
      // check parameterset class
      final ParameterSet moduleParameters = ConfigService.getConfiguration()
          .getModuleParameters(module.getClass());
      return moduleParameters != null && moduleParameters.getClass().getName()
          .equals(parameterSet.getClass().getName());
    }).map(Entry::getValue).toList();
    return matches;
  }

  /**
   * Show setup dialog and run module if okay
   *
   * @param moduleClass the module class
   */
  public static ExitCode setupAndRunModule(
      final Class<? extends MZmineRunnableModule> moduleClass) {
    return setupAndRunModule(moduleClass, null, null);
  }

  /**
   * Show setup dialog and run module if okay
   *
   * @param moduleClass the module class
   * @param onFinish    callback for all tasks finished
   * @param onError     callback for error
   */
  public static ExitCode setupAndRunModule(final Class<? extends MZmineRunnableModule> moduleClass,
      @Nullable Runnable onFinish, @Nullable Runnable onError) {
    return setupAndRunModule(moduleClass, onFinish, onError, null);
  }

  /**
   * Show setup dialog and run module if okay
   *
   * @param moduleClass the module class
   * @param onFinish    callback for all tasks finished
   * @param onError     callback for error
   * @param onCancel    callback for cancelled tasks
   */
  public static ExitCode setupAndRunModule(final Class<? extends MZmineRunnableModule> moduleClass,
      @Nullable Runnable onFinish, @Nullable Runnable onError, @Nullable Runnable onCancel) {
    // throw exception on headless mode
    if (isHeadLessMode()) {
      throw new IllegalStateException(
          "Cannot setup parameters in headless mode. This needs the parameter setup dialog");
    }

    MZmineModule module = MZmineCore.getModuleInstance(moduleClass);

    if (module == null) {
      MZmineCore.getDesktop().displayMessage("Cannot find module of class " + moduleClass);
      return ExitCode.ERROR;
    }

    ParameterSet moduleParameters = ConfigService.getConfiguration()
        .getModuleParameters(moduleClass);

    logger.info("Setting parameters for module " + module.getName());
    moduleParameters.setModuleNameAttribute(module.getName());

    try {
      ExitCode exitCode = moduleParameters.showSetupDialog(true);
      if (exitCode != ExitCode.OK) {
        return exitCode;
      }
    } catch (Exception e) {
      logger.log(Level.WARNING, e.getMessage(), e);
    }

    ParameterSet parametersCopy = moduleParameters.cloneParameterSet();
    logger.finest("Starting module " + module.getName() + " with parameters " + parametersCopy);
    List<Task> tasks = MZmineCore.runMZmineModule(moduleClass, parametersCopy);

    if (onError != null || onFinish != null || onCancel != null) {
      AllTasksFinishedListener.registerCallbacks(tasks, true, onFinish, onError, onCancel);
    }
    return ExitCode.OK;
  }

  public static RawDataFile createNewFile(@NotNull final String name,
      @Nullable final String absPath, @Nullable final MemoryMapStorage storage) throws IOException {
    return new RawDataFileImpl(name, absPath, storage);
  }

  public static ImagingRawDataFile createNewImagingFile(@NotNull final String name,
      @Nullable final String absPath, @Nullable final MemoryMapStorage storage) throws IOException {
    return new ImagingRawDataFileImpl(name, absPath, storage);
  }

  /**
   * Standard method to run modules in MZmine
   *
   * @param moduleClass the module class to run
   * @param parameters  the parameter set
   * @return a list of created tasks that were added to the controller
   */
  public static @NotNull List<Task> runMZmineModule(
      final @NotNull Class<? extends MZmineRunnableModule> moduleClass,
      final @NotNull ParameterSet parameters) {
    return new ArrayList<>(runMZmineModule(moduleClass, parameters, null).tasks());
  }

  /**
   * Invokes a module on the calling thread and schedules its tasks with their native priorities.
   *
   * @param moduleClass registered module to invoke
   * @param parameters validated parameters owned by this invocation
   * @param onComplete optional callback for a successfully scheduled, nonempty task group. It
   *                   receives the worst terminal status once all tasks are terminal and may run
   *                   on a worker thread or before this method returns.
   * @return launch result and scheduling handles, without waiting for processing to finish
   */
  public static @NotNull ModuleSubmission runMZmineModule(
      final @NotNull Class<? extends MZmineRunnableModule> moduleClass,
      final @NotNull ParameterSet parameters, final @Nullable Consumer<TaskStatus> onComplete) {
    final MZmineRunnableModule module = getModuleInstance(moduleClass);
    final List<Task> tasks = new ArrayList<>();
    final ExitCode launch = module.runModule(ProjectService.getProject(), parameters, tasks,
        Instant.now());
    if (tasks.isEmpty() || (onComplete != null && launch != ExitCode.OK)) {
      return new ModuleSubmission(launch, tasks, List.of());
    }

    // decision: observe before scheduling so an immediately finished task cannot be missed.
    final var completion = onComplete == null ? null : CompletableFuture.allOf(tasks.stream()
        .map(MZmineCore::terminalStatus).toArray(CompletableFuture<?>[]::new));
    final WrappedTask[] handles = TaskService.getController().addTasks(tasks.toArray(Task[]::new));
    final var submission = new ModuleSubmission(launch, tasks,
        handles == null ? List.of() : List.of(handles));
    if (completion != null) {
      if (submission.scheduled()) {
        completion.thenRun(() -> onComplete.accept(TaskStatus.findWorstStatus(submission.tasks())));
      } else {
        submission.handles().forEach(WrappedTask::cancel);
      }
    }
    return submission;
  }

  /**
   * @param task a created task that has not been submitted to the controller yet
   * @return a signal completed on the first terminal status
   */
  private static @NotNull CompletableFuture<TaskStatus> terminalStatus(final @NotNull Task task) {
    final var done = new CompletableFuture<TaskStatus>();
    task.addTaskStatusListener((_, status, _) -> {
      if (status.isUnmodifiable()) {
        done.complete(status);
      }
    });
    final TaskStatus current = task.getStatus();
    if (current.isUnmodifiable()) {
      done.complete(current);
    }
    return done;
  }

  /**
   * @return headless mode or JavaFX GUI
   */
  public static boolean isHeadLessMode() {
    return DesktopService.isHeadLess();
  }

  /**
   * @return currently just negates {@link #isHeadLessMode()}
   */
  public static boolean isGUI() {
    return !isHeadLessMode();
  }

  private static void showStartupSplash(@NotNull final MZmineCoreArgumentParser argsParser) {
    if (argsParser.getBatchFile() != null) {
      // basically a headless check when DesktopService is not initialized (always headless at this point)
      return;
    }
    if (argsParser.isCliLogin() || argsParser.isCliLoginToken()) {
      return;
    }
    if (argsParser.isKeepRunningAfterBatch()) {
      return;
    }
    StartupSplash.show();
  }

  /**
   * Use {@link ProjectService#getMetadata()} instead.
   */
  @Deprecated
  public static @NotNull MetadataTable getProjectMetadata() {
    return ProjectService.getMetadata();
  }

  private void init() {
    // In the beginning, set the default locale to English, to avoid
    // problems with conversion of numbers etc. (e.g. decimal separator may
    // be . or , depending on the locale)
    Locale.setDefault(new Locale("en", "US"));
    // initialize by default with all in memory
    MemoryMapStorage.setStoreAllInRam(true);
    relaxXmlEntityLimits();

    logger.fine("Initializing core classes..");
  }

  /**
   * JDK 24+ ships strict XML limits (100,000 in conf/jaxp.properties). The parser counts every
   * escaped character, e.g. &quot; in the title of every spectrum, towards them, so large mzML and
   * imzML files fail to import. System properties override the configuration file; they are read
   * whenever a parser is created, also by libraries like jimzmlparser. The limit on expansions of
   * declared entities (jdk.xml.entityExpansionLimit) keeps protecting against entity bombs.
   */
  private static void relaxXmlEntityLimits() {
    // 0 means no limit
    for (final String limit : new String[]{"jdk.xml.maxGeneralEntitySizeLimit",
        "jdk.xml.totalEntitySizeLimit", "jdk.xml.entityReplacementLimit"}) {
      // decision: a limit set explicitly, e.g. by a -D JVM option, is kept
      if (System.getProperty(limit) == null) {
        System.setProperty(limit, "0");
      }
    }
  }
}
