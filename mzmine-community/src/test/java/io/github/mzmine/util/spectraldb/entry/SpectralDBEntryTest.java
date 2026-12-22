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

package io.github.mzmine.util.spectraldb.entry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.features.compoundannotations.DatabaseReference;
import io.github.mzmine.datamodel.features.types.annotations.DatabaseReferenceType;
import io.github.mzmine.datamodel.features.types.annotations.SpectralLibraryMatchesType;
import io.github.mzmine.datamodel.identities.iontype.IonPartParsingException;
import io.github.mzmine.datamodel.identities.iontype.IonType;
import io.github.mzmine.datamodel.identities.iontype.IonTypeParser;
import io.github.mzmine.datamodel.impl.AbstractStorableSpectrum;
import io.github.mzmine.datamodel.impl.SimpleDataPoint;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.util.scans.ScanUtils;
import java.io.File;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class SpectralDBEntryTest {

  @Test
  void keepsSharedLibraryMetadataAfterWeakReferenceClears() {
    final File path = new File("libraries/example.msp");
    final SpectralLibrary library = new SpectralLibrary(null, "Example library", path, "v2");
    final SpectralDBEntry first = new SpectralDBEntry(null, new double[0], new double[0], library);
    final SpectralDBEntry second = new SpectralDBEntry(null, new double[0], new double[0], library);
    final int hashBeforeAdding = first.hashCode();
    library.addEntry(first);
    library.addEntry(second);

    Assertions.assertSame(first, library.getEntries().getFirst());
    Assertions.assertSame(library, first.getLibrary());
    Assertions.assertSame(first.getLibraryReference(), second.getLibraryReference());
    Assertions.assertSame(first.getLibraryReference(),
        DatabaseReference.of("Example library", new File(path.getPath()), "v2"));
    Assertions.assertNotSame(first.getLibraryReference(),
        DatabaseReference.of("Example library", path, "v3"));
    Assertions.assertEquals(hashBeforeAdding, first.hashCode());
    Assertions.assertEquals(new SpectralDBEntry(null, new double[0], new double[0]), first);

    library.getWeakReference().clear();

    Assertions.assertNull(first.getLibrary());
    Assertions.assertEquals("Example library", first.getLibraryName());
    Assertions.assertEquals(path, first.getLibraryPath());
    Assertions.assertEquals("v2", first.getLibraryVersion());
    Assertions.assertEquals("example.msp", ScanUtils.getSourceFile(first));
  }

  @Test
  void subsetEntrySharesSpectrumAndLeavesOriginalProvenanceIntact() throws ReflectiveOperationException {
    final SpectralLibrary source = new SpectralLibrary(null, new File("source.msp"));
    final SpectralLibrary subset = new SpectralLibrary(null, new File("subset.msp"));
    final SpectralDBEntry original = new SpectralDBEntry(null, new double[]{100, 110},
        new double[]{50, 20}, Map.of(DBEntryField.NAME, "Original"), source);
    source.addEntry(original);
    subset.addEntries(source.getEntries());
    final SpectralLibraryEntry copy = subset.getEntries().getFirst();

    Assertions.assertNotSame(original, copy);
    for (final String fieldName : List.of("mzValues", "intensityValues")) {
      final var field = AbstractStorableSpectrum.class.getDeclaredField(fieldName);
      field.setAccessible(true);
      Assertions.assertSame(field.get(original), field.get(copy));
    }
    Assertions.assertSame(source, original.getLibrary());
    Assertions.assertSame(source.getReference(), original.getLibraryReference());
    Assertions.assertSame(subset, copy.getLibrary());
    Assertions.assertSame(subset.getReference(), copy.getLibraryReference());
    copy.putIfNotNull(DBEntryField.NAME, "Edited");
    Assertions.assertEquals("Original", original.getOrElse(DBEntryField.NAME, ""));
  }

  @Test
  void spectralMatchColumnExposesTheDatabaseReference() {
    final SpectralLibrary library = new SpectralLibrary(null, "Example library",
        new File("example.msp"), "v2");
    final SpectralDBEntry entry = new SpectralDBEntry(null, new double[0], new double[0], library);
    final SpectralDBAnnotation match = new SpectralDBAnnotation(entry, null, null, null, null, null,
        null);
    final var matchesType = new SpectralLibraryMatchesType();
    final var sourceType = new DatabaseReferenceType();
    final int column = matchesType.getSubDataTypes().indexOf(sourceType);

    Assertions.assertTrue(column >= 0);
    Assertions.assertSame(library.getReference(), matchesType.getSubColValue(column, List.of(match)));
    Assertions.assertEquals("Example library", sourceType.getFormattedString(library.getReference()));
    Assertions.assertEquals("Example library (v2)",
        matchesType.getFormattedSubColExportValue(column, List.of(match)));
  }

  @Test
  void loadsLibraryMetadataFromProjectWithoutTheLibrary() throws XMLStreamException {
    final SpectralLibrary library = new SpectralLibrary(null, "Example & spectra",
        new File("libraries/example.msp"), "v2");
    final SpectralDBEntry entry = new SpectralDBEntry(null, new double[]{100, 110},
        new double[]{50, 20}, Map.of(DBEntryField.NAME, "Example compound"), library);
    final StringWriter buffer = new StringWriter();
    final var writer = XMLOutputFactory.newFactory().createXMLStreamWriter(buffer);
    entry.saveToXML(writer);
    writer.close();

    final var reader = XMLInputFactory.newFactory()
        .createXMLStreamReader(new StringReader(buffer.toString()));
    reader.nextTag();
    final SpectralLibraryEntry restored = SpectralDBEntry.loadFromXML(reader,
        new MZmineProjectImpl());
    reader.close();

    Assertions.assertNull(restored.getLibrary());
    Assertions.assertSame(library.getReference(), restored.getLibraryReference());
    Assertions.assertEquals(Map.of(DBEntryField.NAME, "Example compound"), restored.getFields());
    Assertions.assertEquals(entry, restored);
  }

  @Test
  void databaseEntryKeepsItsReferenceWithoutALibrary() throws XMLStreamException {
    final DatabaseReference database = DatabaseReference.of("external-db", null, "2026.1");
    final SpectralLibraryEntry entry = SpectralLibraryEntryFactory.createForDatabase(null,
        Map.of(DBEntryField.NAME, "Example compound"),
        new DataPoint[]{new SimpleDataPoint(100, 50)}, database);

    Assertions.assertNull(entry.getLibrary());
    Assertions.assertSame(database, entry.getLibraryReference());
    Assertions.assertEquals("external-db", entry.getLibraryName());
    Assertions.assertEquals("2026.1", entry.getLibraryVersion());

    final StringWriter buffer = new StringWriter();
    final var writer = XMLOutputFactory.newFactory().createXMLStreamWriter(buffer);
    entry.saveToXML(writer);
    writer.close();
    final var reader = XMLInputFactory.newFactory()
        .createXMLStreamReader(new StringReader(buffer.toString()));
    reader.nextTag();
    final SpectralLibraryEntry restored = SpectralDBEntry.loadFromXML(reader,
        new MZmineProjectImpl());
    reader.close();

    Assertions.assertNull(restored.getLibrary());
    Assertions.assertSame(database, restored.getLibraryReference());
  }

  @Test
  void resolvesLegacyProjectLibraryNameWithSize() throws XMLStreamException {
    final String xml = """
        <spectraldatabaseentry library_file="Legacy library (0 spectra)">
          <mzs>100.0</mzs><intensities>50.0</intensities>
          <databasefieldslist/>
        </spectraldatabaseentry>
        """;
    final File path = new File("legacy.msp");
    final SpectralLibrary library = new SpectralLibrary(null, "Legacy library", path);
    final MZmineProjectImpl project = new MZmineProjectImpl();
    project.addSpectralLibrary(library);

    final var reader = XMLInputFactory.newFactory().createXMLStreamReader(new StringReader(xml));
    reader.nextTag();
    final SpectralLibraryEntry restored = SpectralDBEntry.loadFromXML(reader, project);
    reader.close();

    Assertions.assertSame(library, restored.getLibrary());
    Assertions.assertEquals("Legacy library", restored.getLibraryName());
    Assertions.assertEquals(path, restored.getLibraryPath());
    Assertions.assertNull(restored.getLibraryVersion());
  }

  @Test
  void getAdductTypeParsesLegacyStringValue() throws IonPartParsingException {
    final String adductString = "[M+H]+";
    final SpectralDBEntry entry = new SpectralDBEntry(null, new double[0], new double[0],
        Map.of(DBEntryField.ION_TYPE, adductString));

    final IonType expected = IonTypeParser.parseOrThrow(adductString);
    assertEquals(expected, entry.getAdductType());
  }

  @Test
  void getAdductTypeReturnsTypedIonTypeValue() throws IonPartParsingException {
    final IonType adduct = IonTypeParser.parseOrThrow("[M+Na]+");
    final SpectralDBEntry entry = new SpectralDBEntry(null, new double[0], new double[0],
        Map.of(DBEntryField.ION_TYPE, adduct));

    assertSame(adduct, entry.getAdductType());
  }

  @Test
  void getAdductTypeReturnsNullForBlankAdductString() {
    final SpectralDBEntry entry = new SpectralDBEntry(null, new double[0], new double[0],
        Map.of(DBEntryField.ION_TYPE, ""));

    assertNull(entry.getAdductType());
  }
}
