/*
 * Copyright (c) 2004-2026 The mzmine Development Team
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software
 * is furnished to do so, subject to the following conditions:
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

import io.github.mzmine.parameters.parametertypes.DoubleParameter;
import io.github.mzmine.parameters.parametertypes.combowithinput.ComboWithInputParameter;
import io.github.mzmine.modules.tools.mzatlas_databases.MzatlasSearchMemory.Mode;
import java.text.DecimalFormat;
import org.jetbrains.annotations.NotNull;

/**
 * Parameter for the {@link MzatlasSearchMemory}: a mode and a size in GiB for {@link Mode#CUSTOM}.
 */
public class MzatlasSearchMemoryParameter extends
    ComboWithInputParameter<Mode, MzatlasSearchMemory, DoubleParameter> {

  private static final double MIN_GIBIBYTES = 0.5;

  public MzatlasSearchMemoryParameter(@NotNull String name, @NotNull String description) {
    this(new DoubleParameter(name, description, new DecimalFormat("0.#"),
        MzatlasSearchMemory.DEFAULT_CUSTOM_GIBIBYTES, MIN_GIBIBYTES,
        MzatlasSearchMemory.MAX_CUSTOM_GIBIBYTES),
        MzatlasSearchMemory.AUTO);
  }

  private MzatlasSearchMemoryParameter(@NotNull DoubleParameter gibibytes,
      @NotNull MzatlasSearchMemory value) {
    super(gibibytes, Mode.values(), Mode.CUSTOM, value);
  }

  @Override
  public MzatlasSearchMemory createValue(Mode option, DoubleParameter gibibytes) {
    return new MzatlasSearchMemory(option, gibibytes.getValue());
  }

  @Override
  public MzatlasSearchMemoryParameter cloneParameter() {
    return new MzatlasSearchMemoryParameter(embeddedParameter.cloneParameter(), getValue());
  }
}
