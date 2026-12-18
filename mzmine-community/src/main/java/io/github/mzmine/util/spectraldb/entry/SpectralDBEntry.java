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

import io.github.mzmine.datamodel.IsotopePattern;
import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.features.compoundannotations.DatabaseReference;
import io.github.mzmine.datamodel.features.types.DataTypes;
import io.github.mzmine.datamodel.features.types.annotations.DatabaseReferenceType;
import io.github.mzmine.datamodel.features.types.annotations.iin.IonTypeType;
import io.github.mzmine.datamodel.identities.iontype.IonType;
import io.github.mzmine.datamodel.impl.masslist.SimpleMassList;
import io.github.mzmine.datamodel.structures.MolecularStructure;
import io.github.mzmine.datamodel.structures.StructureParser;
import io.github.mzmine.modules.io.projectload.version_3_0.CONST;
import io.github.mzmine.modules.tools.isotopeprediction.IsotopePatternCalculator;
import io.github.mzmine.util.FormulaUtils;
import io.github.mzmine.util.MemoryMapStorage;
import io.github.mzmine.util.ParsingUtils;
import io.github.mzmine.util.StringUtils;
import io.github.mzmine.util.io.JsonUtils;
import java.lang.ref.WeakReference;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.logging.Level;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLStreamWriter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class SpectralDBEntry extends SimpleMassList implements SpectralLibraryEntry {

  public static final String XML_DB_FIELD_LIST_ELEMENT = "databasefieldslist";
  public static final String XML_LIBRARY_FILE_NAME_ATTR = "library_file";
  private static final String XML_LIBRARY_REFERENCE_ELEMENT = "spectral_library_reference";
  private static final String XML_DB_FIELD_ELEMENT = "entry";
  private static final String XML_FIELD_NAME_ATTR = "name";
  private final Map<DBEntryField, Object> fields;

  @Nullable
  private final WeakReference<SpectralLibrary> library;
  @Nullable
  private final DatabaseReference libraryReference;
  private boolean isHarmonizedStructure = false;

  /**
   * Pattern is calculated for ion
   */
  private final Supplier<Optional<IsotopePattern>> pattern = LazyConstant.of(() -> {
    // catch exceptions otherwise the LazyConstant may retry on next call
    try {
      return Optional.ofNullable(IsotopePatternCalculator.calculateFeatureAnnotationIsotopePattern(
          FormulaUtils.createMajorIsotopeMolFormulaWithCharge(getFormula()), getAdductType()));
    } catch (Throwable e) {
      return Optional.empty();
    }
  });

  /**
   * Copy constructor
   *
   * @param entry the entry to copy
   */
  public SpectralDBEntry(@NotNull final SpectralDBEntry entry) {
    this(entry, null);
  }

  /**
   * @param entry   the entry whose spectrum buffers and metadata to reuse
   * @param library the destination library, if the copy belongs to one
   */
  private SpectralDBEntry(@NotNull final SpectralDBEntry entry,
      @Nullable final SpectralLibrary library) {
    super(entry.mzValues, entry.intensityValues);
    fields = new HashMap<>(entry.fields);
    this.library = library == null ? null : library.getWeakReference();
    libraryReference = library == null ? entry.libraryReference : library.getReference();
    isHarmonizedStructure = entry.isHarmonizedStructure;
  }

  /**
   * @param storage         storage for memory-mapped data points, if used
   * @param mzValues        spectrum m/z values
   * @param intensityValues spectrum intensities
   * @param fields          spectrum metadata, if provided
   * @param library         source library, if loaded
   */
  public SpectralDBEntry(@Nullable final MemoryMapStorage storage, @NotNull final double[] mzValues,
      @NotNull final double[] intensityValues, @Nullable final Map<DBEntryField, Object> fields,
      @Nullable final SpectralLibrary library) {
    this(storage, mzValues, intensityValues, fields, library, null);
  }

  /**
   * @param storage          storage for memory-mapped data points, if used
   * @param mzValues         spectrum m/z values
   * @param intensityValues  spectrum intensities
   * @param fields           spectrum metadata, if provided
   * @param library          source library, if loaded
   * @param libraryReference source metadata used without a library, e.g., from a saved project or
   *                         a database that is not loaded as a library
   */
  SpectralDBEntry(@Nullable final MemoryMapStorage storage, @NotNull final double[] mzValues,
      @NotNull final double[] intensityValues, @Nullable final Map<DBEntryField, Object> fields,
      @Nullable final SpectralLibrary library,
      @Nullable final DatabaseReference libraryReference) {
    super(storage, mzValues, intensityValues);
    this.fields = new HashMap<>();
    if (fields != null) {
      this.fields.putAll(fields);
    }
    this.library = library == null ? null : library.getWeakReference();
    this.libraryReference = library == null ? libraryReference : library.getReference();
  }

  public SpectralDBEntry(@Nullable MemoryMapStorage storage, @NotNull double[] mzValues,
      @NotNull double[] intensityValues, @Nullable Map<DBEntryField, Object> fields) {
    this(storage, mzValues, intensityValues, fields, null);
  }

  public SpectralDBEntry(@Nullable MemoryMapStorage storage, @NotNull double[] mzValues,
      @NotNull double[] intensityValues, SpectralLibrary library) {
    this(storage, mzValues, intensityValues, null, library);
  }

  public SpectralDBEntry(@Nullable MemoryMapStorage storage, @NotNull double[] mzValues,
      @NotNull double[] intensityValues) {
    this(storage, mzValues, intensityValues, null, null);
  }

  /**
   * @param reader  the reader positioned at the entry
   * @param project the project that may contain the source library
   * @return the entry with its saved source metadata
   */
  public static @NotNull SpectralLibraryEntry loadFromXML(@NotNull final XMLStreamReader reader,
      @NotNull final MZmineProject project)
      throws XMLStreamException {
    if (!(reader.isStartElement() && reader.getLocalName().equals(XML_ELEMENT_ENTRY))) {
      throw new IllegalStateException(
          "Cannot load spectral db entry from the current element. Wrong name.");
    }

    double[] mzs = null;
    double[] intensities = null;
    Map<DBEntryField, Object> fields = null;
    DatabaseReference libraryReference = null;

    final String libraryFileName = reader.getAttributeValue(null, XML_LIBRARY_FILE_NAME_ATTR);

    while (reader.hasNext() && !(reader.isEndElement() && reader.getLocalName()
        .equals(XML_ELEMENT_ENTRY))) {
      reader.next();
      if (!reader.isStartElement()) {
        continue;
      }
      switch (reader.getLocalName()) {
        case CONST.XML_MZ_VALUES_ELEMENT ->
            mzs = ParsingUtils.stringToDoubleArray(reader.getElementText());
        case CONST.XML_INTENSITY_VALUES_ELEMENT ->
            intensities = ParsingUtils.stringToDoubleArray(reader.getElementText());
        case XML_DB_FIELD_LIST_ELEMENT -> fields = loadDBEntriesFromXML(reader);
        case XML_LIBRARY_REFERENCE_ELEMENT ->
            libraryReference = DataTypes.get(DatabaseReferenceType.class).loadFromXML(reader);
        default -> {
        }
      }
    }

    assert mzs != null && intensities != null;
    assert mzs.length == intensities.length;

    final DatabaseReference reference = libraryReference;
    final SpectralLibrary library;
    if (reference != null) {
      library = project.getCurrentSpectralLibraries().stream()
          .filter(l -> reference.equals(l.getReference())).findFirst().orElse(null);
    } else if (libraryFileName != null) {
      // Older project files stored the library name, sometimes including its size.
      library = project.getCurrentSpectralLibraries().stream()
          .filter(l -> l.getName().equals(libraryFileName)
                       || l.getNameWithSize().equals(libraryFileName))
          .findFirst().orElse(null);
    } else {
      library = null;
    }
    return new SpectralDBEntry(null, mzs, intensities, fields, library, reference);
  }

  private static Map<DBEntryField, Object> loadDBEntriesFromXML(XMLStreamReader reader)
      throws XMLStreamException {
    if (!(reader.isStartElement() && reader.getLocalName().equals(XML_DB_FIELD_LIST_ELEMENT))) {
      throw new IllegalStateException(
          "Cannot load spectral db entry fields from the current element. Wrong name.");
    }

    Map<DBEntryField, Object> fields = new EnumMap<>(DBEntryField.class);
    while (reader.hasNext() && !(reader.isEndElement() && reader.getLocalName()
        .equals(XML_DB_FIELD_LIST_ELEMENT))) {
      reader.next();
      if (!reader.isStartElement()) {
        continue;
      }

      final String keyName = reader.getAttributeValue(null, XML_FIELD_NAME_ATTR);
      final String value = reader.getElementText();

      DBEntryField field = DBEntryField.valueOf(keyName);
      // saveToXML never writes runtime-only fields; defensively skip them on read too
      if (field.isRuntimeOnly()) {
        continue;
      }
      try {
        Object convertValue = field.convertValue(value);
        fields.put(field, convertValue);
      } catch (Exception e) {
        logger.log(Level.WARNING, """
            Cannot convert value '%s' to type %s
            Parsing will skip this value for field %s""".formatted(value, field.getObjectClass(),
            field.toString()));
      }
    }

    return fields;
  }

  @Override
  public void putAll(Map<DBEntryField, Object> fields) {
    if (fields.containsKey(DBEntryField.SMILES) || fields.containsKey(DBEntryField.INCHI)
        || fields.containsKey(DBEntryField.ISOMERIC_SMILES) || fields.containsKey(
        DBEntryField.INCHIKEY)) {
      isHarmonizedStructure = false;
    }
    this.fields.putAll(fields);
  }

  @Override
  public boolean putIfNotNull(DBEntryField field, Object value) {
    if (field == DBEntryField.SMILES || field == DBEntryField.INCHI
        || field == DBEntryField.ISOMERIC_SMILES) {
      isHarmonizedStructure = false;
    }

    if (field != null && value != null) {
      fields.put(field, value);
      return true;
    }
    return false;
  }

  public boolean put(DBEntryField field, Object value) {
    if (field == null) {
      return false;
    }

    if (field == DBEntryField.SMILES || field == DBEntryField.INCHI
        || field == DBEntryField.ISOMERIC_SMILES) {
      isHarmonizedStructure = false;
    }

    if (value == null) {
      fields.remove(field);
      return true;
    }
    fields.put(field, value);
    return true;
  }

  @Override
  public Double getPrecursorMZ() {
    return (Double) fields.get(DBEntryField.PRECURSOR_MZ);
  }

  @Override
  public Optional<Object> getField(DBEntryField f) {
    return Optional.ofNullable(fields.get(f));
  }

  @Override
  public <T> T getOrElse(DBEntryField f, T defaultValue) {
    final Object value = fields.get(f);
    return value == null ? defaultValue : (T) value;
  }

  @Override
  public void saveToXML(@NotNull final XMLStreamWriter writer) throws XMLStreamException {
    writer.writeStartElement(XML_ELEMENT_ENTRY);
    final DatabaseReference reference = libraryReference;
    if (reference != null) {
      writer.writeAttribute(XML_LIBRARY_FILE_NAME_ATTR, reference.name());
      writer.writeStartElement(XML_LIBRARY_REFERENCE_ELEMENT);
      DataTypes.get(DatabaseReferenceType.class).saveToXML(writer, reference);
      writer.writeEndElement();
    }

    double[] mzs = getMzValues(new double[getNumberOfDataPoints()]);
    double[] intensities = getIntensityValues(new double[getNumberOfDataPoints()]);

    writer.writeStartElement(CONST.XML_MZ_VALUES_ELEMENT);
    writer.writeCharacters(ParsingUtils.doubleArrayToString(mzs, mzs.length));
    writer.writeEndElement(); // mzs
    writer.writeStartElement(CONST.XML_INTENSITY_VALUES_ELEMENT);
    writer.writeCharacters(ParsingUtils.doubleArrayToString(intensities, intensities.length));
    writer.writeEndElement(); // intensities

    writer.writeStartElement(XML_DB_FIELD_LIST_ELEMENT);
    for (Entry<DBEntryField, Object> entry : fields.entrySet()) {
      var key = entry.getKey();
      // runtime-only fields (e.g. ML embedding caches) live in the same map but must not persist
      if (key.isRuntimeOnly()) {
        continue;
      }
      var value = entry.getValue();
      writer.writeStartElement(XML_DB_FIELD_ELEMENT);
      writer.writeAttribute(XML_FIELD_NAME_ATTR, key.name());
      // List fields (e.g. synonyms) are loaded as JSON in DBEntryField#convertValue.
      // List#toString cannot be parsed back because names may contain commas.
      final String text = key.getObjectClass().equals(List.class) && value instanceof Collection<?>
          ? JsonUtils.writeStringOrElse(value, String.valueOf(value)) : String.valueOf(value);
      writer.writeCharacters(text);
      writer.writeEndElement(); // field
    }
    writer.writeEndElement(); // list

    writer.writeEndElement(); // this entry
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    SpectralDBEntry that = (SpectralDBEntry) o;
    return persistedFields().equals(that.persistedFields())
        && getNumberOfDataPoints() == that.getNumberOfDataPoints();
  }

  @Override
  public String toString() {
    return String.format("Entry: %s (dp: %d)", getOrElse(DBEntryField.NAME, ""),
        getNumberOfDataPoints());
  }

  @Override
  public int hashCode() {
    return Objects.hash(persistedFields(), getNumberOfDataPoints());
  }

  // exclude runtime-only fields (e.g. ML embedding caches) — they would break equals/hashCode by
  // mixing reference-equal array values into the map identity
  private Map<DBEntryField, Object> persistedFields() {
    if (fields.keySet().stream().noneMatch(DBEntryField::isRuntimeOnly)) {
      return fields;
    }
    final Map<DBEntryField, Object> filtered = new HashMap<>(fields);
    filtered.keySet().removeIf(DBEntryField::isRuntimeOnly);
    return filtered;
  }

  @Override
  public Map<DBEntryField, Object> getFields() {
    return fields;
  }

  @Override
  public @Nullable SpectralLibrary getLibrary() {
    final WeakReference<SpectralLibrary> reference = library;
    return reference == null ? null : reference.get();
  }

  @Override
  public @NotNull SpectralDBEntry withLibrary(@NotNull final SpectralLibrary library) {
    return getLibrary() == library ? this : new SpectralDBEntry(this, library);
  }

  @Override
  public @Nullable DatabaseReference getLibraryReference() {
    return libraryReference;
  }

  /**
   * Formula may be set independently in the entry (e.g. when the library file supplies it but no
   * SMILES/InChI is present). Try harmonization first — if it succeeds, the FORMULA field has been
   * replaced with the canonical formula; if it fails, the originally mapped value is returned.
   */
  @Override
  @Nullable
  public String getFormula() {
    if (!isHarmonizedStructure) {
      // best-effort harmonization populates FORMULA via setStructure on success
      enrichMetadata();
    }
    final String formula = getOrElse(DBEntryField.FORMULA, null);
    return StringUtils.hasValue(formula) ? formula : null;
  }

  @Override
  public boolean isStructureHarmonized() {
    return isHarmonizedStructure;
  }

  @Override
  @Nullable
  public IonType getAdductType() {
    return get(IonTypeType.class);
  }

  @Override
  @Nullable
  public MolecularStructure getStructure() {
    if (!isHarmonizedStructure) {
      return enrichMetadata(); // creates new structure if inchi or smiles present
    }
    final String inchi = getOrElse(DBEntryField.INCHI, null);
    final String smiles = getAsString(DBEntryField.ISOMERIC_SMILES).orElseGet(
        () -> getAsString(DBEntryField.SMILES).orElse(null));
    return StructureParser.silent().parseStructure(smiles, inchi);
  }

  @Override
  public void setStructure(final MolecularStructure structure) {
    if (structure == null) {
      return;
    }
    putIfNotNull(DBEntryField.SMILES, structure.canonicalSmiles());
    putIfNotNull(DBEntryField.ISOMERIC_SMILES, structure.isomericSmiles());
    putIfNotNull(DBEntryField.INCHIKEY, structure.inchiKey());
    putIfNotNull(DBEntryField.INCHI, structure.inchi());
    putIfNotNull(DBEntryField.FORMULA, structure.formulaString());
    putIfNotNull(DBEntryField.EXACT_MASS, structure.monoIsotopicMass());
    isHarmonizedStructure = true;
    // DO NOT KEEP structure as it is too memory heavy
  }

  /**
   * Clears the structure and all internal representations like smiles, inchi, inchikey. Formula is
   * kept.
   */
  @Override
  public void clearStructure() {
    isHarmonizedStructure = false;
    put(DBEntryField.SMILES, null);
    put(DBEntryField.ISOMERIC_SMILES, null);
    put(DBEntryField.INCHI, null);
    put(DBEntryField.INCHIKEY, null);
  }

  @Override
  public @Nullable IsotopePattern getIsotopePattern() {
    return pattern.get().orElse(null);
  }

}
