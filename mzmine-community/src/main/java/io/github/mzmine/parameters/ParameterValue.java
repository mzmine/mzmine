package io.github.mzmine.parameters;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * @param parameter native setting owned by the originating set
 * @param choice active option or enabled state for a branch, or null for a leaf
 */
public record ParameterValue(@NotNull Parameter<?> parameter, @Nullable String choice) {
}
