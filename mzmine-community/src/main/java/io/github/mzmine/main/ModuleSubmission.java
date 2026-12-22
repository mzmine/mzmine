package io.github.mzmine.main;

import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.taskcontrol.impl.WrappedTask;
import io.github.mzmine.util.ExitCode;
import java.util.List;
import org.jetbrains.annotations.NotNull;

/**
 * @param exitCode immediate result of the module invocation
 * @param tasks tasks created by this invocation
 * @param handles task controller handles, possibly empty after a rejected submission
 */
public record ModuleSubmission(@NotNull ExitCode exitCode, @NotNull List<Task> tasks,
                               @NotNull List<WrappedTask> handles) {

  /** Freeze the group before a caller can inspect it or the completion callback can use it. */
  public ModuleSubmission {
    tasks = List.copyOf(tasks);
    handles = List.copyOf(handles);
  }

  /**
   * @return true when the module launched and the controller accepted every created task
   */
  public boolean scheduled() {
    return exitCode == ExitCode.OK && handles.size() == tasks.size()
        && handles.stream().allMatch(handle -> handle.getFuture() != null);
  }
}
