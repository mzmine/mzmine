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

package io.github.mzmine.modules.io.projectsave;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.PseudoSpectrumType;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.datamodel.features.types.DataTypes;
import io.github.mzmine.datamodel.features.types.annotations.SpectralLibraryMatchesType;
import io.github.mzmine.datamodel.impl.AbstractStorableSpectrum;
import io.github.mzmine.datamodel.impl.SimplePseudoSpectrum;
import io.github.mzmine.modules.io.projectload.version_3_0.CONST;
import io.github.mzmine.modules.io.projectload.version_3_0.FeatureListLoadTask;
import io.github.mzmine.modules.io.projectload.version_3_0.SharedSpectraLoader;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.util.MemoryMapStorage;
import io.github.mzmine.util.scans.similarity.SpectralSimilarity;
import io.github.mzmine.util.spectraldb.entry.DBEntryField;
import io.github.mzmine.util.spectraldb.entry.SpectralDBAnnotation;
import io.github.mzmine.util.spectraldb.entry.SpectralDBEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibrary;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.foreign.MemorySegment;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javafx.scene.paint.Color;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLStreamWriter;
import javax.xml.stream.events.XMLEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Round trip of spectral library matches through {@link SharedSpectraSaver} and
 * {@link SharedSpectraLoader}, the same way the project save and load use them.
 */
class SharedSpectraTest {

  private static final String CAFFEINE_SMILES = "CN1C=NC2=C1C(=O)N(C(=O)N2C)C";

  @TempDir
  Path tempDir;

  private boolean massListsInRam;
  private RawDataFileImpl file;
  private MZmineProject project;
  private ModularFeatureList flist;
  private ModularFeatureListRow row;
  private SpectralLibraryMatchesType type;
  private List<SpectralDBAnnotation> matches;

  @BeforeEach
  void setUp() {
    // the loader maps library entries only if mass lists are not kept in RAM
    massListsInRam = MemoryMapStorage.isStoreMassListsInRam();
    MemoryMapStorage.setStoreMassListsInRam(false);

    file = new RawDataFileImpl("file_a", null, null, Color.BLACK);
    project = new MZmineProjectImpl();
    project.addFile(file);
    flist = new ModularFeatureList("flist", null, file);
    project.addFeatureList(flist);
    row = new ModularFeatureListRow(flist, 1);
    flist.addRow(row);
    type = DataTypes.get(SpectralLibraryMatchesType.class);

    // all matches of a row share the query spectrum, and here also the library entry
    final SpectralDBEntry entry = new SpectralDBEntry(null, new double[]{100.1, 200.2},
        new double[]{10, 20}, Map.of(DBEntryField.NAME, "caffeine", DBEntryField.PRECURSOR_MZ,
        195.087));
    matches = createMatches(entry);
  }

  @AfterEach
  void tearDown() {
    MemoryMapStorage.setStoreMassListsInRam(massListsInRam);
  }

  /**
   * @param entry the library entry of both matches
   * @return two matches that share the library entry and the query spectrum
   */
  private @NotNull List<SpectralDBAnnotation> createMatches(@NotNull SpectralDBEntry entry) {
    final SimplePseudoSpectrum query = new SimplePseudoSpectrum(file, 2, 5.5f, null,
        new double[]{100.1, 150.5, 200.2}, new double[]{5, 7, 9}, PolarityType.POSITIVE, "query",
        PseudoSpectrumType.LC_DIA);
    return List.of(
        new SpectralDBAnnotation(entry, new SpectralSimilarity("cosine", 0.9, 2, 0.8), query, null,
            null, null, null),
        new SpectralDBAnnotation(entry, new SpectralSimilarity("cosine", 0.7, 2, 0.6), query, null,
            null, null, null));
  }

  /**
   * @param storage     of the library, null to keep the signals on the heap
   * @param intensities of the two signals
   * @return a caffeine entry as a library import creates it, the structure is not harmonized
   */
  private static @NotNull SpectralDBEntry caffeine(@Nullable MemoryMapStorage storage,
      final double @NotNull [] intensities) {
    return new SpectralDBEntry(storage, new double[]{100.1, 200.2}, intensities,
        Map.of(DBEntryField.NAME, "caffeine", DBEntryField.PRECURSOR_MZ, 195.087,
            DBEntryField.SMILES, CAFFEINE_SMILES));
  }

  /**
   * @param storage of the library entries
   * @param entries of the library
   * @return a library with the same name for every call, like the same file imported again
   */
  private static @NotNull SpectralLibrary library(@Nullable MemoryMapStorage storage,
      @NotNull SpectralDBEntry... entries) {
    final SpectralLibrary library = new SpectralLibrary(storage, "library.msp",
        new File("library.msp"));
    library.addEntries(List.of(entries));
    return library;
  }

  /**
   * @param library loaded in the project, like the library import during a project load
   * @return a project with the raw data file of the query spectra and the library
   */
  private @NotNull MZmineProject projectWith(@NotNull SpectralLibrary library) {
    final MZmineProject loadProject = new MZmineProjectImpl();
    loadProject.addFile(file);
    loadProject.addSpectralLibrary(library);
    return loadProject;
  }

  @Test
  void spectraAreWrittenOnceAndSharedAgainAfterLoad() throws Exception {
    final SharedSpectraSaver saver = new SharedSpectraSaver();
    // two feature lists with copied rows share the same annotation values
    final byte[] flist1 = writeMatches(saver);
    final byte[] flist2 = writeMatches(saver);

    Assertions.assertEquals(2, saver.size(), "one library entry and one query spectrum");
    Assertions.assertFalse(new String(flist1, StandardCharsets.UTF_8).contains(
        "<" + CONST.XML_MZ_VALUES_ELEMENT), "no spectrum data inline in the feature list data");

    final SharedSpectraLoader loader = writeAndLoad(saver, project);
    Assertions.assertEquals(2, loader.size());

    final List<SpectralDBAnnotation> loaded1 = readMatches(flist1, loader);
    final List<SpectralDBAnnotation> loaded2 = readMatches(flist2, loader);
    Assertions.assertEquals(2, loaded1.size());
    Assertions.assertEquals(2, loaded2.size());
    Assertions.assertEquals(0, loader.getUnresolvedReferences());

    final SpectralLibraryEntry entry = loaded1.getFirst().getEntry();
    final Scan query = loaded1.getFirst().getQueryScan();
    for (SpectralDBAnnotation match : List.of(loaded1.get(1), loaded2.get(0), loaded2.get(1))) {
      Assertions.assertSame(entry, match.getEntry(), "library entry is a single instance again");
      Assertions.assertSame(query, match.getQueryScan(),
          "query spectrum is a single instance again");
    }

    Assertions.assertEquals("caffeine", entry.getOrElse(DBEntryField.NAME, null));
    Assertions.assertArrayEquals(new double[]{100.1, 200.2}, entry.getMzValues(new double[2]));
    Assertions.assertArrayEquals(new double[]{10, 20}, entry.getIntensityValues(new double[2]));
    Assertions.assertNotNull(query);
    Assertions.assertSame(file, query.getDataFile());
    Assertions.assertEquals(5.5f, query.getRetentionTime());
    Assertions.assertArrayEquals(new double[]{5, 7, 9}, query.getIntensityValues(new double[3]));
    Assertions.assertEquals(0.9, loaded1.get(0).getSimilarity().getScore(), 1e-9);
    Assertions.assertEquals(0.7, loaded1.get(1).getSimilarity().getScore(), 1e-9);

    // without a loaded library, the entry moves to the mapped storage of the loader
    Assertions.assertTrue(isMapped(entry));
    Assertions.assertEquals(1, loader.getCopiedLibraryEntries());
    Assertions.assertEquals(0, loader.getReusedLibraryEntries());
  }

  @Test
  void libraryEntryIsReplacedByTheIdenticalEntryOfTheLoadedLibrary() throws Exception {
    final SpectralDBEntry savedEntry = caffeine(null, new double[]{10, 20});
    library(null, savedEntry);
    // the structure was harmonized during processing, the freshly imported entry is not yet
    Assertions.assertNotNull(savedEntry.getStructure());
    Assertions.assertTrue(savedEntry.isStructureHarmonized());
    matches = createMatches(savedEntry);
    final SharedSpectraSaver saver = new SharedSpectraSaver();
    final byte[] data = writeMatches(saver);

    // the project load imports the library again
    final SpectralDBEntry other = new SpectralDBEntry(null, new double[]{50}, new double[]{1},
        Map.of(DBEntryField.NAME, "other"));
    final SpectralDBEntry importedEntry = caffeine(null, new double[]{10, 20});
    final SpectralLibrary imported = library(null, other, importedEntry);
    final MZmineProject loadProject = projectWith(imported);
    Assertions.assertNotEquals(savedEntry, importedEntry, "differ in the structure fields");

    final SharedSpectraLoader loader = writeAndLoad(saver, loadProject);
    final List<SpectralDBAnnotation> loaded = readMatches(data, loader, loadProject);

    Assertions.assertEquals(2, loaded.size());
    for (SpectralDBAnnotation match : loaded) {
      Assertions.assertSame(importedEntry, match.getEntry(), "the instance of the library");
    }
    Assertions.assertEquals(1, loader.getReusedLibraryEntries());
    Assertions.assertEquals(0, loader.getCopiedLibraryEntries());
  }

  @Test
  void changedLibraryEntryIsCopiedToTheStorageOfTheLibrary() throws Exception {
    final SpectralDBEntry savedEntry = caffeine(null, new double[]{10, 20});
    library(null, savedEntry);
    matches = createMatches(savedEntry);
    final SharedSpectraSaver saver = new SharedSpectraSaver();
    final byte[] data = writeMatches(saver);

    // the library file changed since the project was saved
    final MemoryMapStorage libraryStorage = MemoryMapStorage.forMassList();
    Assertions.assertNotNull(libraryStorage);
    final SpectralDBEntry changedEntry = caffeine(libraryStorage, new double[]{10, 25});
    final SpectralLibrary imported = library(libraryStorage, changedEntry);
    final MZmineProject loadProject = projectWith(imported);

    final SharedSpectraLoader loader = writeAndLoad(saver, loadProject);
    final List<SpectralDBAnnotation> loaded = readMatches(data, loader, loadProject);

    Assertions.assertEquals(2, loaded.size());
    final SpectralLibraryEntry entry = loaded.getFirst().getEntry();
    Assertions.assertSame(entry, loaded.get(1).getEntry());
    Assertions.assertNotSame(changedEntry, entry);
    Assertions.assertEquals(savedEntry, entry);
    Assertions.assertArrayEquals(new double[]{10, 20}, entry.getIntensityValues(new double[2]));
    Assertions.assertSame(imported, ((SpectralDBEntry) entry).getLibrary());
    Assertions.assertTrue(isMapped(entry));
    Assertions.assertEquals(0, loader.getReusedLibraryEntries());
    Assertions.assertEquals(1, loader.getCopiedLibraryEntries());
  }

  @Test
  void matchIsSkippedWhenItsLibraryEntryFailsToLoad() throws Exception {
    final SharedSpectraSaver saver = new SharedSpectraSaver();
    final byte[] data = writeMatches(saver);

    // nothing loaded: every reference fails
    final SharedSpectraLoader loader = SharedSpectraLoader.empty();
    final List<SpectralDBAnnotation> loaded = readMatches(data, loader);

    Assertions.assertTrue(loaded.isEmpty(), "matches without library entry are skipped");
    Assertions.assertTrue(loader.getUnresolvedReferences() > 0);
  }

  @Test
  void matchIsKeptWhenOnlyItsQuerySpectrumFailsToLoad() throws Exception {
    final SharedSpectraSaver saver = new SharedSpectraSaver();
    final byte[] data = writeMatches(saver);

    // the raw file of the query spectrum is missing, so only the library entry loads
    final MZmineProject projectWithoutFile = new MZmineProjectImpl();
    final SharedSpectraLoader loader = writeAndLoad(saver, projectWithoutFile);
    Assertions.assertEquals(1, loader.size());

    final List<SpectralDBAnnotation> loaded = readMatches(data, loader);
    Assertions.assertEquals(2, loaded.size());
    for (SpectralDBAnnotation match : loaded) {
      Assertions.assertNotNull(match.getEntry());
      Assertions.assertNull(match.getQueryScan());
    }
  }

  @Test
  void writerWithoutSaverKeepsSpectraInline() throws Exception {
    // e.g., the xml feature export or annotations stored in parameters
    final byte[] data = writeMatches(null);
    Assertions.assertTrue(
        new String(data, StandardCharsets.UTF_8).contains("<" + CONST.XML_MZ_VALUES_ELEMENT));

    final List<SpectralDBAnnotation> loaded = readMatches(data, null);
    Assertions.assertEquals(2, loaded.size());
    Assertions.assertEquals("caffeine",
        loaded.getFirst().getEntry().getOrElse(DBEntryField.NAME, null));
    Assertions.assertNotNull(loaded.getFirst().getQueryScan());
    // without the store every value gets its own copy on the heap, as before
    Assertions.assertNotSame(loaded.get(0).getEntry(), loaded.get(1).getEntry());
    Assertions.assertFalse(isMapped(loaded.getFirst().getEntry()));
  }

  /**
   * @return true if the signals of the entry are in mapped memory, false if on the heap
   */
  private static boolean isMapped(@NotNull SpectralLibraryEntry entry)
      throws ReflectiveOperationException {
    final Field mzValues = AbstractStorableSpectrum.class.getDeclaredField("mzValues");
    mzValues.setAccessible(true);
    return ((MemorySegment) mzValues.get(entry)).isNative();
  }

  private byte[] writeMatches(@Nullable SharedSpectraSaver saver) throws XMLStreamException {
    final ByteArrayOutputStream baos = new ByteArrayOutputStream();
    final XMLStreamWriter raw = XMLOutputFactory.newInstance()
        .createXMLStreamWriter(baos, StandardCharsets.UTF_8.name());
    final XMLStreamWriter writer = saver == null ? raw : saver.createWriter(raw);
    writer.writeStartDocument(StandardCharsets.UTF_8.name(), "1.0");
    FeatureListSaveTask.writeDataType(writer, type, matches, flist, row, null, null);
    writer.writeEndDocument();
    writer.close();
    return baos.toByteArray();
  }

  private List<SpectralDBAnnotation> readMatches(byte[] data, @Nullable SharedSpectraLoader loader)
      throws XMLStreamException {
    return readMatches(data, loader, project);
  }

  @SuppressWarnings("unchecked")
  private List<SpectralDBAnnotation> readMatches(byte[] data, @Nullable SharedSpectraLoader loader,
      @NotNull MZmineProject loadProject) throws XMLStreamException {
    XMLStreamReader reader = XMLInputFactory.newInstance()
        .createXMLStreamReader(new ByteArrayInputStream(data));
    if (loader != null) {
      reader = loader.wrap(reader);
    }
    while (reader.hasNext()) {
      if (reader.next() == XMLEvent.START_ELEMENT && reader.getLocalName()
          .equals(CONST.XML_DATA_TYPE_ELEMENT)) {
        final Object value = FeatureListLoadTask.parseDataType(reader, type, loadProject, flist,
            row, null, null);
        Assertions.assertNotNull(value, "the data type failed to load");
        return (List<SpectralDBAnnotation>) value;
      }
    }
    throw new AssertionError("No data type element");
  }

  private SharedSpectraLoader writeAndLoad(SharedSpectraSaver saver, MZmineProject loadProject)
      throws IOException {
    final File storeFile = tempDir.resolve("shared_spectra.xml").toFile();
    try (OutputStream os = new FileOutputStream(storeFile)) {
      saver.write(os);
    }
    return SharedSpectraLoader.load(storeFile, loadProject);
  }
}
