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

package io.github.mzmine.modules.io.projectload.version_3_0;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.modules.io.projectsave.SharedSpectraSaver;
import io.github.mzmine.util.MemoryMapStorage;
import io.github.mzmine.util.spectraldb.entry.LibraryEntryIndex;
import io.github.mzmine.util.spectraldb.entry.SpectralDBEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibrary;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.util.StreamReaderDelegate;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Loads the spectra written by {@link SharedSpectraSaver} before the feature lists and resolves the
 * references in the feature list data to these single instances. A spectrum that fails to load
 * resolves to null, the loaders of the referencing values decide what to do without it.
 * <p>
 * Library entries read during the load are replaced by the identical entry of their library, if
 * the library is loaded. Otherwise their signals move to mapped memory, see
 * {@link #reuseOrMapLibraryEntry(XMLStreamReader, SpectralDBEntry)}.
 */
public final class SharedSpectraLoader {

  private static final Logger logger = Logger.getLogger(SharedSpectraLoader.class.getName());

  private final Int2ObjectMap<Object> spectra = new Int2ObjectOpenHashMap<>();
  private final AtomicInteger unresolvedReferences = new AtomicInteger();
  private final AtomicInteger reusedLibraryEntries = new AtomicInteger();
  private final AtomicInteger copiedLibraryEntries = new AtomicInteger();
  // built on first use, only for libraries that entries of the project point to
  private final Map<SpectralLibrary, LibraryEntryIndex> libraryIndexes = new IdentityHashMap<>();
  // for library entries without a loaded library, created on first use
  private @Nullable MemoryMapStorage storage;
  private boolean storageCreated;

  private SharedSpectraLoader() {
  }

  /**
   * @return a loader without spectra, for projects saved before spectra were shared
   */
  public static @NotNull SharedSpectraLoader empty() {
    return new SharedSpectraLoader();
  }

  /**
   * Loads all shared spectra. The raw data files and spectral libraries of the project need to be
   * loaded already.
   *
   * @param file the extracted {@link SharedSpectraSaver#FILE_NAME}. Missing in older projects.
   */
  public static @NotNull SharedSpectraLoader load(@NotNull File file,
      @NotNull MZmineProject project) {
    if (!file.exists()) {
      return empty();
    }

    final SharedSpectraLoader loader = new SharedSpectraLoader();
    final Int2ObjectMap<Object> spectra = loader.spectra;
    // the same files the data types use to load scans
    final Collection<RawDataFile> files = project.getCurrentRawDataFiles();
    try (InputStream is = new BufferedInputStream(new FileInputStream(file))) {
      // wrapped to reuse or map the library entries of the store as well
      final XMLStreamReader reader = loader.wrap(
          XMLInputFactory.newInstance().createXMLStreamReader(is));
      while (reader.hasNext()) {
        if (!(reader.next() == XMLStreamReader.START_ELEMENT
            && reader.getLocalName().equals(CONST.XML_SHARED_SPECTRUM_ELEMENT))) {
          continue;
        }

        final int id = Integer.parseInt(
            reader.getAttributeValue(null, CONST.XML_SHARED_SPECTRUM_ID_ATTR));
        try {
          final Object spectrum = readSpectrum(reader, project, files);
          if (spectrum != null) {
            spectra.put(id, spectrum);
          }
        } catch (RuntimeException e) {
          logger.log(Level.WARNING, e, () -> "Cannot load shared spectrum " + id);
        }
        skipToEndOfSpectrum(reader);
      }
    } catch (IOException | XMLStreamException e) {
      logger.log(Level.SEVERE, e,
          () -> "Cannot read shared spectra from file %s after %d spectra".formatted(
              file.getAbsolutePath(), spectra.size()));
    }

    logger.info(() -> "Loaded %d shared spectra".formatted(spectra.size()));
    return loader;
  }

  private static @Nullable Object readSpectrum(@NotNull XMLStreamReader reader,
      @NotNull MZmineProject project, @NotNull Collection<RawDataFile> files)
      throws XMLStreamException {
    while (reader.hasNext()) {
      final int event = reader.next();
      if (event == XMLStreamReader.END_ELEMENT && reader.getLocalName()
          .equals(CONST.XML_SHARED_SPECTRUM_ELEMENT)) {
        return null;
      }
      if (event != XMLStreamReader.START_ELEMENT) {
        continue;
      }
      return switch (reader.getLocalName()) {
        case CONST.XML_RAW_FILE_SCAN_ELEMENT -> Scan.loadScanFromXML(reader, files);
        case SpectralLibraryEntry.XML_ELEMENT_ENTRY ->
            SpectralLibraryEntry.loadFromXML(reader, project);
        default -> throw new IllegalStateException(
            "Unknown shared spectrum element " + reader.getLocalName());
      };
    }
    return null;
  }

  /**
   * Moves to the end of the current shared spectrum, also after a spectrum failed half way.
   */
  private static void skipToEndOfSpectrum(@NotNull XMLStreamReader reader)
      throws XMLStreamException {
    while (!(reader.isEndElement() && reader.getLocalName()
        .equals(CONST.XML_SHARED_SPECTRUM_ELEMENT)) && reader.hasNext()) {
      reader.next();
    }
  }

  /**
   * @return true if the current element references a shared spectrum instead of holding the
   * spectrum inline
   */
  public static boolean isReference(@NotNull XMLStreamReader reader) {
    return reader.getAttributeValue(null, CONST.XML_SHARED_SPECTRUM_REF_ATTR) != null;
  }

  /**
   * Resolves the reference of the current element, see {@link #isReference(XMLStreamReader)}.
   *
   * @return the shared instance or null if it failed to load
   */
  public static <T> @Nullable T resolveReference(@NotNull XMLStreamReader reader,
      @NotNull Class<T> type) {
    final String ref = reader.getAttributeValue(null, CONST.XML_SHARED_SPECTRUM_REF_ATTR);
    if (!(reader instanceof SharingXMLStreamReader sharing)) {
      logger.warning("Found a reference to shared spectrum %s outside of a project load".formatted(
          ref));
      return null;
    }
    return sharing.loader.get(Integer.parseInt(ref), type);
  }

  private <T> @Nullable T get(int id, @NotNull Class<T> type) {
    final Object spectrum = spectra.get(id);
    if (type.isInstance(spectrum)) {
      return type.cast(spectrum);
    }
    unresolvedReferences.incrementAndGet();
    if (spectrum != null) {
      logger.warning(() -> "Shared spectrum %d is a %s but a %s was expected".formatted(id,
          spectrum.getClass().getName(), type.getName()));
    }
    return null;
  }

  /**
   * Replaces a library entry read during a project load by the identical entry of its library, if
   * the library is loaded, so matches share the library instance like before saving. Otherwise the
   * signals move to mapped memory: the storage of the library or one storage of this loader. The
   * storage is null if the user keeps these spectra in RAM, then the entry stays on the heap.
   *
   * @param reader the reader that read the entry
   * @param loaded the entry read from the project with its signals on the heap
   * @return the library entry, a copy in mapped memory or loaded itself outside of a project load
   */
  public static @NotNull SpectralLibraryEntry reuseOrMapLibraryEntry(
      @NotNull XMLStreamReader reader, @NotNull SpectralDBEntry loaded) {
    if (!(reader instanceof SharingXMLStreamReader sharing)) {
      return loaded;
    }
    return sharing.loader.reuseOrMap(loaded);
  }

  private @NotNull SpectralLibraryEntry reuseOrMap(@NotNull SpectralDBEntry loaded) {
    final SpectralLibrary library = loaded.getLibrary();
    if (library != null) {
      final SpectralDBEntry same = getIndex(library).findIdentical(loaded);
      if (same != null) {
        reusedLibraryEntries.incrementAndGet();
        return same;
      }
    }

    copiedLibraryEntries.incrementAndGet();
    // decision: follow the library, its storage is null if its entries are kept in RAM
    final MemoryMapStorage target = library != null ? library.getStorage() : getStorage();
    if (target == null) {
      return loaded;
    }
    final int numSignals = loaded.getNumberOfDataPoints();
    return new SpectralDBEntry(target, loaded.getMzValues(new double[numSignals]),
        loaded.getIntensityValues(new double[numSignals]), loaded.getFields(), library);
  }

  private synchronized @NotNull LibraryEntryIndex getIndex(@NotNull SpectralLibrary library) {
    return libraryIndexes.computeIfAbsent(library, LibraryEntryIndex::new);
  }

  private synchronized @Nullable MemoryMapStorage getStorage() {
    if (!storageCreated) {
      storage = MemoryMapStorage.forMassList();
      storageCreated = true;
    }
    return storage;
  }

  /**
   * @return a reader that resolves references to the spectra of this loader
   */
  public @NotNull XMLStreamReader wrap(@NotNull XMLStreamReader reader) {
    return new SharingXMLStreamReader(reader, this);
  }

  public int size() {
    return spectra.size();
  }

  /**
   * @return number of references that pointed to a spectrum that failed to load
   */
  public int getUnresolvedReferences() {
    return unresolvedReferences.get();
  }

  /**
   * @return number of library entries that were replaced by the identical entry of their library
   */
  public int getReusedLibraryEntries() {
    return reusedLibraryEntries.get();
  }

  /**
   * @return number of library entries without an identical entry in a loaded library
   */
  public int getCopiedLibraryEntries() {
    return copiedLibraryEntries.get();
  }

  /**
   * Reader of a project load. Only marks the stream, so the spectrum load methods can resolve
   * references and reuse library entries with {@link #loader}.
   */
  private static final class SharingXMLStreamReader extends StreamReaderDelegate {

    private final SharedSpectraLoader loader;

    private SharingXMLStreamReader(@NotNull XMLStreamReader reader,
        @NotNull SharedSpectraLoader loader) {
      super(reader);
      this.loader = loader;
    }
  }
}
