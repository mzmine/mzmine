package io.github.mzmine.parameters;

import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * @param path qualified parameter names, active options and batch steps
 * @param before previous value, or null for an addition
 * @param after updated value, or null for a removal
 */
public record ParameterChange(@NotNull List<String> path, @Nullable ParameterValue before,
                              @Nullable ParameterValue after) {
}
