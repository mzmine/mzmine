package io.github.mzmine.datamodel.features.types.annotations;

import io.github.mzmine.datamodel.features.compoundannotations.DatabaseReference;
import io.github.mzmine.datamodel.features.types.DataType;
import io.github.mzmine.modules.io.projectload.version_3_0.CONST;
import java.io.File;
import java.util.function.Function;
import javafx.beans.property.Property;
import javafx.beans.property.SimpleObjectProperty;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLStreamWriter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The name, path and version of the source of an annotation.
 */
public class DatabaseReferenceType extends DataType<DatabaseReference> {

  private static final String XML_LEGACY_LIBRARY_NAME_ATTR = "library_name";
  private static final String XML_PATH_ATTR = "path";
  private static final String XML_VERSION_ATTR = "version";

  @Override
  public @NotNull String getUniqueID() {
    // Keep the ID of DatabaseNameType for saved projects and column settings.
    return "database_name";
  }

  @Override
  public @NotNull String getHeaderString() {
    return "Database";
  }

  @Override
  public @NotNull Class<DatabaseReference> getValueClass() {
    return DatabaseReference.class;
  }

  @Override
  public @NotNull Property<DatabaseReference> createProperty() {
    return new SimpleObjectProperty<>();
  }

  @Override
  public @NotNull Function<@Nullable String, @Nullable DatabaseReference> getMapper() {
    return name -> name == null ? null : DatabaseReference.of(name, null, null);
  }

  @Override
  public @NotNull String getFormattedString(@Nullable final DatabaseReference value,
      final boolean export) {
    if (value == null) {
      return "";
    }
    return export && value.version() != null && !value.version().isBlank()
        ? value.name() + " (" + value.version() + ")" : value.name();
  }

  @Override
  public void saveToXML(@NotNull final XMLStreamWriter writer, @Nullable final Object value)
      throws XMLStreamException {
    if (value == null) {
      writer.writeCharacters(CONST.XML_NULL_VALUE);
    } else if (value instanceof DatabaseReference reference) {
      if (reference.path() != null) {
        writer.writeAttribute(XML_PATH_ATTR, reference.path().getPath());
      }
      if (reference.version() != null) {
        writer.writeAttribute(XML_VERSION_ATTR, reference.version());
      }
      writer.writeCharacters(reference.name());
    }
  }

  @Override
  public @Nullable DatabaseReference loadFromXML(@NotNull final XMLStreamReader reader)
      throws XMLStreamException {
    final String legacyLibraryName = reader.getAttributeValue(null, XML_LEGACY_LIBRARY_NAME_ATTR);
    final String path = reader.getAttributeValue(null, XML_PATH_ATTR);
    final String version = reader.getAttributeValue(null, XML_VERSION_ATTR);
    final String text = reader.getElementText();
    final String name = legacyLibraryName == null ? text : legacyLibraryName;
    return legacyLibraryName == null && CONST.XML_NULL_VALUE.equals(text) ? null
        : DatabaseReference.of(name, path == null ? null : new File(path), version);
  }
}
