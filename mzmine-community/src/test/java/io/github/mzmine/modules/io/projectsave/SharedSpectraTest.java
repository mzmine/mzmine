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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.PseudoSpectrumType;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.datamodel.features.types.DataTypes;
import io.github.mzmine.datamodel.features.types.annotations.SpectralLibraryMatchesType;
import io.github.mzmine.datamodel.impl.SimplePseudoSpectrum;
import io.github.mzmine.modules.io.projectload.version_3_0.CONST;
import io.github.mzmine.modules.io.projectload.version_3_0.FeatureListLoadTask;
import io.github.mzmine.modules.io.projectload.version_3_0.SharedSpectraLoader;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.util.scans.similarity.SpectralSimilarity;
import io.github.mzmine.util.spectraldb.entry.DBEntryField;
import io.github.mzmine.util.spectraldb.entry.SpectralDBAnnotation;
import io.github.mzmine.util.spectraldb.entry.SpectralDBEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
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
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Round trip of spectral library matches through {@link SharedSpectraSaver} and
 * {@link SharedSpectraLoader}, the same way the project save and load use them.
 */
class SharedSpectraTest {

  @TempDir
  Path tempDir;

  private RawDataFileImpl file;
  private MZmineProject project;
  private ModularFeatureList flist;
  private ModularFeatureListRow row;
  private SpectralLibraryMatchesType type;
  private List<SpectralDBAnnotation> matches;

  @BeforeEach
  void setUp() {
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
    final SimplePseudoSpectrum query = new SimplePseudoSpectrum(file, 2, 5.5f, null,
        new double[]{100.1, 150.5, 200.2}, new double[]{5, 7, 9}, PolarityType.POSITIVE, "query",
        PseudoSpectrumType.LC_DIA);
    matches = List.of(
        new SpectralDBAnnotation(entry, new SpectralSimilarity("cosine", 0.9, 2, 0.8), query, null,
            null, null, null),
        new SpectralDBAnnotation(entry, new SpectralSimilarity("cosine", 0.7, 2, 0.6), query, null,
            null, null, null));
  }

  @Test
  void spectraAreWrittenOnceAndSharedAgainAfterLoad() throws Exception {
    final SharedSpectraSaver saver = new SharedSpectraSaver();
    // two feature lists with copied rows share the same annotation values
    final byte[] flist1 = writeMatches(saver);
    final byte[] flist2 = writeMatches(saver);

    assertEquals(2, saver.size(), "one library entry and one query spectrum");
    assertFalse(new String(flist1, StandardCharsets.UTF_8).contains(
        "<" + CONST.XML_MZ_VALUES_ELEMENT), "no spectrum data inline in the feature list data");

    final SharedSpectraLoader loader = writeAndLoad(saver, project);
    assertEquals(2, loader.size());

    final List<SpectralDBAnnotation> loaded1 = readMatches(flist1, loader);
    final List<SpectralDBAnnotation> loaded2 = readMatches(flist2, loader);
    assertEquals(2, loaded1.size());
    assertEquals(2, loaded2.size());
    assertEquals(0, loader.getUnresolvedReferences());

    final SpectralLibraryEntry entry = loaded1.getFirst().getEntry();
    final Scan query = loaded1.getFirst().getQueryScan();
    for (SpectralDBAnnotation match : List.of(loaded1.get(1), loaded2.get(0), loaded2.get(1))) {
      assertSame(entry, match.getEntry(), "library entry is a single instance again");
      assertSame(query, match.getQueryScan(), "query spectrum is a single instance again");
    }

    assertEquals("caffeine", entry.getOrElse(DBEntryField.NAME, null));
    assertArrayEquals(new double[]{100.1, 200.2}, entry.getMzValues(new double[2]));
    assertArrayEquals(new double[]{10, 20}, entry.getIntensityValues(new double[2]));
    assertNotNull(query);
    assertSame(file, query.getDataFile());
    assertEquals(5.5f, query.getRetentionTime());
    assertArrayEquals(new double[]{5, 7, 9}, query.getIntensityValues(new double[3]));
    assertEquals(0.9, loaded1.get(0).getSimilarity().getScore(), 1e-9);
    assertEquals(0.7, loaded1.get(1).getSimilarity().getScore(), 1e-9);
  }

  @Test
  void matchIsSkippedWhenItsLibraryEntryFailsToLoad() throws Exception {
    final SharedSpectraSaver saver = new SharedSpectraSaver();
    final byte[] data = writeMatches(saver);

    // nothing loaded: every reference fails
    final SharedSpectraLoader loader = SharedSpectraLoader.empty();
    final List<SpectralDBAnnotation> loaded = readMatches(data, loader);

    assertTrue(loaded.isEmpty(), "matches without library entry are skipped");
    assertTrue(loader.getUnresolvedReferences() > 0);
  }

  @Test
  void matchIsKeptWhenOnlyItsQuerySpectrumFailsToLoad() throws Exception {
    final SharedSpectraSaver saver = new SharedSpectraSaver();
    final byte[] data = writeMatches(saver);

    // the raw file of the query spectrum is missing, so only the library entry loads
    final MZmineProject projectWithoutFile = new MZmineProjectImpl();
    final SharedSpectraLoader loader = writeAndLoad(saver, projectWithoutFile);
    assertEquals(1, loader.size());

    final List<SpectralDBAnnotation> loaded = readMatches(data, loader);
    assertEquals(2, loaded.size());
    for (SpectralDBAnnotation match : loaded) {
      assertNotNull(match.getEntry());
      assertNull(match.getQueryScan());
    }
  }

  @Test
  void writerWithoutSaverKeepsSpectraInline() throws Exception {
    // e.g., the xml feature export or annotations stored in parameters
    final byte[] data = writeMatches(null);
    assertTrue(
        new String(data, StandardCharsets.UTF_8).contains("<" + CONST.XML_MZ_VALUES_ELEMENT));

    final List<SpectralDBAnnotation> loaded = readMatches(data, null);
    assertEquals(2, loaded.size());
    assertEquals("caffeine", loaded.getFirst().getEntry().getOrElse(DBEntryField.NAME, null));
    assertNotNull(loaded.getFirst().getQueryScan());
    // without the store every value gets its own copy, as before
    assertNotSame(loaded.get(0).getEntry(), loaded.get(1).getEntry());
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

  @SuppressWarnings("unchecked")
  private List<SpectralDBAnnotation> readMatches(byte[] data, @Nullable SharedSpectraLoader loader)
      throws XMLStreamException {
    XMLStreamReader reader = XMLInputFactory.newInstance()
        .createXMLStreamReader(new ByteArrayInputStream(data));
    if (loader != null) {
      reader = loader.wrap(reader);
    }
    while (reader.hasNext()) {
      if (reader.next() == XMLEvent.START_ELEMENT && reader.getLocalName()
          .equals(CONST.XML_DATA_TYPE_ELEMENT)) {
        final Object value = FeatureListLoadTask.parseDataType(reader, type, project, flist, row,
            null, null);
        assertNotNull(value, "the data type failed to load");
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
