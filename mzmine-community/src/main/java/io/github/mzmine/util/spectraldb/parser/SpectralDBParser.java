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

package io.github.mzmine.util.spectraldb.parser;

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.util.scans.ScanUtils;
import io.github.mzmine.util.spectraldb.entry.SpectralLibrary;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntryFactory;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public abstract class SpectralDBParser {

  private static final Logger logger = Logger.getLogger(SpectralDBParser.class.getName());

  protected final int bufferEntries;
  // process entries
  protected final LibraryEntryProcessor processor;
  protected final Object LOCK = new Object();
  private List<SpectralLibraryEntry> list;
  private int processedEntries = 0;

  /**
   * Size of the parsed file, set by {@link #initByteProgress(File)}. Reporting progress in bytes
   * needs nothing but the file size, unlike a line count which costs a full extra pass over the
   * file.
   */
  private long totalBytes = 0L;
  /**
   * Bytes consumed so far, kept up to date by the parser while it reads.
   */
  protected final AtomicLong processedBytes = new AtomicLong(0L);

  public SpectralDBParser(int bufferEntries, LibraryEntryProcessor processor) {
    list = new ArrayList<>();
    this.bufferEntries = bufferEntries;
    this.processor = processor;
  }

  /**
   * Parses the file and creates spectral db entries
   *
   * @param dataBaseFile file to parse
   * @return the list or an empty list if something went wrong (e.g., wrong format)
   * @throws IOException exception while reading file
   */
  public abstract boolean parse(@Nullable AbstractTask mainTask, @NotNull File dataBaseFile,
      @NotNull SpectralLibrary library) throws UnsupportedFormatException, IOException;

  /**
   * Add DB entry and push every 1000 entries. Does not allow 0 intensity values.
   * <p>
   * Caller should check for profile mode spectra with zero intensity signals
   *
   * @param library the source library, if known
   * @param errors  collects parsing errors
   * @param entry   parsed library entry
   * @return whether the entry was imported
   */
  protected boolean addLibraryEntry(@Nullable final SpectralLibrary library,
      @NotNull final LibraryParsingErrors errors, @NotNull final SpectralLibraryEntry entry) {
    // zero intensity may be due to normalization and then number formatting
    // or too many (50%) zero values may be profile spectrum
    final DataPoint[] zeroFiltered = ScanUtils.getFiltered(entry.getDataPoints(), 0);

    if (zeroFiltered.length == 0) {
      errors.addUnknownException("Skipped entry with empty spectrum");
      return false;
    } else if (zeroFiltered.length * 4 < entry.getNumberOfDataPoints()) {
      // detected as profile due to many 0 values = skip entry
      // msconvert used to add zero datapoints left and right of a centroid when using local max algorithm
      // therefore use a higher factor of zero values
      errors.addUnknownException(
          "Skipped entry with >50% zero-intensity values (maybe profile spectrum).");
      return false;
    }

    // decision: Create the published entry with its source library after filtering.
    final SpectralLibraryEntry filtered = SpectralLibraryEntryFactory.create(
        library == null ? null : library.getStorage(), entry.getFields(), zeroFiltered, library);
    synchronized (LOCK) {
      // need double lock as list changes inside
      synchronized (list) {
        list.add(filtered);
        if (bufferEntries > 0) {
          if (list.size() % bufferEntries == 0) {
            // start new task for every 1000 entries
            // push entries
            processor.processNextEntries(list, processedEntries);
            processedEntries += list.size();
            // new list
            list = new ArrayList<>();
          }
        }
      }
    }
    return true;
  }

  /**
   * Finish and push last entries
   */
  protected void finish() {
    // push entries
    synchronized (LOCK) {
      synchronized (list) {
        if (!list.isEmpty()) {
          logger.info("Imported last " + list.size() + " library entries");
          processor.processNextEntries(list, processedEntries);
          processedEntries += list.size();
          list = new ArrayList<>();
        }
      }
    }
    logger.info(processedEntries + "  library entries imported");
  }

  public int getProcessedEntries() {
    return processedEntries + list.size();
  }

  /**
   * Report progress from the bytes consumed instead of counting entries or lines up front.
   */
  protected void initByteProgress(@NotNull final File dataBaseFile) {
    totalBytes = dataBaseFile.length();
    processedBytes.set(0L);
  }

  /**
   * Marks the file as read to the end. The last entry usually stops a few bytes short of the file
   * size, for example before a trailing newline, and progress should still end at 1.
   */
  protected void finishByteProgress() {
    processedBytes.set(totalBytes);
  }

  /**
   * @return progress in [0, 1] or -1 if {@link #initByteProgress(File)} was not used
   */
  protected double getByteProgress() {
    final long total = totalBytes;
    return total > 0L ? Math.min(1d, processedBytes.get() / (double) total) : -1d;
  }

  public abstract double getProgress();

  public String getDescription() {
    return "Importing library. Loaded entries:" + getProcessedEntries();
  }

}
