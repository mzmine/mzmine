package io.github.mzmine.datamodel.features.types.annotations;

import io.github.mzmine.datamodel.features.types.DataType;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryReference;
import java.io.File;
import javafx.beans.property.Property;
import javafx.beans.property.SimpleObjectProperty;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLStreamWriter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The name, path and version of the library that supplied a spectrum.
 */
public class SpectralLibraryReferenceType extends DataType<SpectralLibraryReference> {

  public static final String UNIQUE_ID = "spectral_library_reference";
  private static final String XML_NAME_ATTR = "library_name";
  private static final String XML_PATH_ATTR = "path";
  private static final String XML_VERSION_ATTR = "version";

  @Override
  public @NotNull String getUniqueID() {
    return UNIQUE_ID;
  }

  @Override
  public @NotNull String getHeaderString() {
    return "Spectral library";
  }

  @Override
  public @NotNull Class<SpectralLibraryReference> getValueClass() {
    return SpectralLibraryReference.class;
  }

  @Override
  public @NotNull Property<SpectralLibraryReference> createProperty() {
    return new SimpleObjectProperty<>();
  }

  @Override
  public @NotNull String getFormattedString(@Nullable final SpectralLibraryReference value,
      final boolean export) {
    return value == null ? "" : value.name();
  }

  @Override
  public void saveToXML(@NotNull final XMLStreamWriter writer, @Nullable final Object value)
      throws XMLStreamException {
    if (value instanceof SpectralLibraryReference reference) {
      writer.writeAttribute(XML_NAME_ATTR, reference.name());
      if (reference.path() != null) {
        writer.writeAttribute(XML_PATH_ATTR, reference.path().getPath());
      }
      if (reference.version() != null) {
        writer.writeAttribute(XML_VERSION_ATTR, reference.version());
      }
    }
  }

  @Override
  public @Nullable SpectralLibraryReference loadFromXML(@NotNull final XMLStreamReader reader)
      throws XMLStreamException {
    final String name = reader.getAttributeValue(null, XML_NAME_ATTR);
    final String path = reader.getAttributeValue(null, XML_PATH_ATTR);
    final String version = reader.getAttributeValue(null, XML_VERSION_ATTR);
    reader.getElementText();
    return name == null ? null
        : SpectralLibraryReference.of(name, path == null ? null : new File(path), version);
  }
}
