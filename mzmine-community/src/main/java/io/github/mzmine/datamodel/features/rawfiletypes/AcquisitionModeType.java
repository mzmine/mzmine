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

package io.github.mzmine.datamodel.features.rawfiletypes;

import io.github.mzmine.datamodel.AcquisitionMode;
import io.github.mzmine.datamodel.features.types.abstr.EnumDataType;
import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import java.util.Arrays;
import java.util.function.Function;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * MS2 acquisition mode of a raw data file, classified on import from all MS2 scans.
 */
public class AcquisitionModeType extends EnumDataType<AcquisitionMode> {

  @Override
  public @NotNull String getUniqueID() {
    return "rawfile_acquisition_mode";
  }

  @Override
  public @NotNull String getHeaderString() {
    return "Acquisition mode";
  }

  @Override
  public Class<AcquisitionMode> getValueClass() {
    return AcquisitionMode.class;
  }

  /**
   * @return parses the formatted display text, the enum name or the unique ID
   */
  @Override
  public @NotNull Function<@Nullable String, @Nullable AcquisitionMode> getMapper() {
    // display text differs from name and unique ID, formatted strings must map back
    return s -> Arrays.stream(enumValues()).filter(mode -> mode.toString().equalsIgnoreCase(s))
        .findFirst().orElseGet(() -> UniqueIdSupplier.parseOrElse(s, enumValues(), null));
  }
}
