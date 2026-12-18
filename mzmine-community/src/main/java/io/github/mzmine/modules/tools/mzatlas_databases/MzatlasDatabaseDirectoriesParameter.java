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

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.parameters.parametertypes.filenames.DirectoryListParameter;
import java.io.File;
import java.util.Collection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Additional folders with mzatlas databases. Unlike {@link DirectoryListParameter}, the list may be
 * empty. Folders that do not exist, e.g., on an unplugged drive, are valid. A file instead of a
 * folder is an error.
 */
public class MzatlasDatabaseDirectoriesParameter extends DirectoryListParameter {

  public MzatlasDatabaseDirectoriesParameter(@NotNull String name, @NotNull String description,
      @Nullable File[] directories) {
    super(name, description, directories);
  }

  @Override
  public boolean checkValue(@NotNull MZmineProject project,
      @NotNull Collection<String> errorMessages) {
    boolean valid = true;
    for (final File directory : getValue()) {
      if (directory == null || (directory.exists() && !directory.isDirectory())) {
        errorMessages.add(getName() + " contains a file, not a folder: " + directory);
        valid = false;
      }
    }
    return valid;
  }

  @Override
  public MzatlasDatabaseDirectoriesParameter cloneParameter() {
    return new MzatlasDatabaseDirectoriesParameter(getName(), getDescription(), getValue());
  }
}
