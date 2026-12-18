package io.github.mzmine.parameters;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * One changed parameter at the level being compared. Values reference the supplied sets.
 *
 * @param <T> common native value type
 * @param parameter updated parameter, or the original parameter for a removal
 * @param before original native value, or null if absent or unset
 * @param after updated native value, or null if absent or unset
 * @see ParameterUtils#diff(ParameterSet, ParameterSet)
 */
public record ParameterDifference<T>(@NotNull Parameter<? extends T> parameter, @Nullable T before,
                                     @Nullable T after) {
}
