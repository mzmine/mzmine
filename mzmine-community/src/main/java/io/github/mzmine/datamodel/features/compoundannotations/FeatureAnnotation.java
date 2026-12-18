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

package io.github.mzmine.datamodel.features.compoundannotations;

import com.sun.xml.txw2.output.IndentingXMLStreamWriter;
import io.github.mzmine.datamodel.IsotopePattern;
import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularDataModel;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.datamodel.features.compoundannotations.pfas.PfasAnnotation;
import io.github.mzmine.datamodel.features.types.DataType;
import io.github.mzmine.datamodel.features.types.DataTypes;
import io.github.mzmine.datamodel.identities.iontype.IonType;
import io.github.mzmine.datamodel.structures.MolecularStructure;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.dataprocessing.id_lipidid.common.identification.matched_levels.MatchedLipid;
import io.github.mzmine.modules.tools.isotopeprediction.IsotopePatternCalculator;
import io.github.mzmine.util.FormulaUtils;
import io.github.mzmine.util.annotations.CompoundAnnotationUtils;
import io.github.mzmine.util.spectraldb.entry.SpectralDBAnnotation;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.scene.Node;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLStreamWriter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.openscience.cdk.interfaces.IMolecularFormula;

/**
 * Describes a common feature annotation. Future implementations should also extend the
 * {@link io.github.mzmine.util.FeatureUtils#getBestFeatureAnnotation(ModularDataModel)} method.
 */
public interface FeatureAnnotation {

  Logger logger = Logger.getLogger(FeatureAnnotation.class.getName());

  String XML_ELEMENT = "feature_annotation";
  String XML_TYPE_ATTR = "annotation_type";

  static FeatureAnnotation loadFromXML(@NotNull XMLStreamReader reader,
      @NotNull MZmineProject project, @NotNull ModularFeatureList flist,
      @NotNull ModularFeatureListRow row) throws XMLStreamException {
    if (!(reader.isStartElement() && reader.getLocalName().equals(XML_ELEMENT))) {
      throw new IllegalStateException("Current element is not a feature annotation element");
    }

    return switch (reader.getAttributeValue(null, XML_TYPE_ATTR)) {
      case SpectralDBAnnotation.XML_ATTR ->
          SpectralDBAnnotation.loadFromXML(reader, project, flist, row,
              project.getCurrentRawDataFiles());
      case SimpleCompoundDBAnnotation.XML_ATTR ->
          SimpleCompoundDBAnnotation.loadFromXML(reader, project, flist, row);
      case MatchedLipid.XML_ELEMENT ->
          MatchedLipid.loadFromXML(reader, project.getCurrentRawDataFiles());
      case PfasAnnotation.XML_ATTR -> PfasAnnotation.loadFromXML(reader, project, flist, row);
      default -> null;
    };
  }

  /**
   * Translates a list of annotations to an XML so it can be saved outside of the project load/save
   * operations. Useful if a annotation was done/edited manually and it has to be saved in a
   * parameter set.
   * <p></p>
   * Can be used in conjuction with the
   * {@link io.github.mzmine.parameters.parametertypes.EmbeddedXMLParameter} to store annotations in
   * a parameter set.
   */
  static String toXMLString(List<FeatureAnnotation> annotations, ModularFeatureList flist,
      ModularFeatureListRow row) {

    try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
      final XMLOutputFactory xof = XMLOutputFactory.newInstance();
      final XMLStreamWriter writer = new IndentingXMLStreamWriter(
          xof.createXMLStreamWriter(baos, "UTF-8"));
      writer.writeStartDocument();

      for (FeatureAnnotation annotation : annotations) {
        annotation.saveToXML(writer, flist, row);
      }

      writer.writeEndDocument();
      writer.flush();
      writer.close();

      return baos.toString();
    } catch (IOException | XMLStreamException e) {
      logger.log(Level.WARNING, "Error when parsing annotation to xml string.", e);
      return null;
    }
  }

  /**
   * Translates an XML string to a list of feature annotations. Can be used to load an annotation
   * from an applied method, e.g., after storing it in a string parameter. Requires the same
   * parameters as
   * {@link #loadFromXML(XMLStreamReader, MZmineProject, ModularFeatureList,
   * ModularFeatureListRow)}
   */
  static List<FeatureAnnotation> parseFromXMLString(@NotNull String xml, MZmineProject project,
      ModularFeatureList flist, ModularFeatureListRow row) {
    try (ByteArrayInputStream inputStream = new ByteArrayInputStream(
        xml.getBytes(StandardCharsets.UTF_8))) {
      XMLInputFactory xif = XMLInputFactory.newInstance();
      XMLStreamReader reader = xif.createXMLStreamReader(inputStream);
      List<FeatureAnnotation> annotations = new ArrayList<>();
      while (reader.hasNext()) {
        while (reader.hasNext() && !(reader.isStartElement() && reader.getLocalName()
            .equals(FeatureAnnotation.XML_ELEMENT))) {
          reader.next();
        }

        if (reader.isStartElement() && reader.getLocalName()
            .equals(FeatureAnnotation.XML_ELEMENT)) {
          final FeatureAnnotation annotation = loadFromXML(reader, project, flist, row);
          annotations.add(annotation);
        }
      }
      return annotations;
    } catch (IOException | XMLStreamException e) {
      logger.log(Level.WARNING, "Error when parsing annotation from xml string.", e);
      return List.of();
    }
  }

  void saveToXML(@NotNull XMLStreamWriter writer, ModularFeatureList flist,
      ModularFeatureListRow row) throws XMLStreamException;

  @Nullable Double getPrecursorMZ();

  /**
   * This should be usually recalculated on demand from smiles or inchi. Also if smiles or inchi
   * changes the getStructure structure should be recalculated or just set to null
   *
   * @return the structure parsed from smiles or inchi
   */
  @Nullable MolecularStructure getStructure();

  /**
   * This structure should have been harmonized and canonicalized. Isotopic information is retained
   * for correct masses.
   *
   * @return the canonical flat smiles (isomeric information stripped) or null if not preset
   */
  @Nullable String getSmiles();

  /**
   * This structure should have been harmonized and canonicalized. Isotopic information is retained
   * for correct masses.
   *
   * @return isomeric smiles or the canonical smiles if there is no isomeric smiles, or null if no
   * smiles available
   */
  @Nullable String getIsomericSmiles();

  /**
   * This structure should have been harmonized and canonicalized. Isotopic information is retained
   * for correct masses.
   *
   * @return the inchi or null if no inchi available.
   */
  @Nullable String getInChI();

  /**
   * This structure should have been harmonized and canonicalized. Isotopic information is retained
   * for correct masses.
   *
   * @return the inchi key or null if no value available.
   */
  @Nullable String getInChIKey();

  @Nullable String getCompoundName();

  @Nullable String getIupacName();

  /**
   * @see {@link io.github.mzmine.datamodel.features.types.identifiers.CASType}
   */
  @Nullable String getCAS();

  /**
   * @see {@link io.github.mzmine.datamodel.features.types.identifiers.InternalIdType}
   */
  @Nullable String getInternalId();

  @Nullable String getFormula();

  @Nullable IonType getAdductType();

  @Nullable Float getMobility();

  @Nullable Float getCCS();

  @Nullable Float getRT();

  @Nullable Float getScore();

  @Nullable
  default IsotopePattern calculateIsotopePattern() {
    String formulaStr = getFormula();
    final IonType ionType = getAdductType();

    if (ionType == null) {
      return null;
    }
    IMolecularFormula formula = null;
    if (formulaStr == null) {
      final MolecularStructure structure = getStructure();
      if (structure != null) {
        formula = structure.formula();
      }
    } else {
      formula = FormulaUtils.createMajorIsotopeMolFormulaWithCharge(formulaStr);
    }
    return IsotopePatternCalculator.calculateFeatureAnnotationIsotopePattern(formula, ionType);
  }

  @Nullable IsotopePattern getIsotopePattern();

  @Nullable
  default String getScoreString() {
    var score = getScore();
    if (score == null) {
      return null;
    }
    return MZmineCore.getConfiguration().getScoreFormat().format(score);
  }

  /**
   * @return provenance of the annotation, if known
   */
  @Nullable DatabaseReference getDatabaseReference();

  /**
   * @return the name of the annotation source, if known
   */
  default @Nullable String getDatabase() {
    final DatabaseReference reference = getDatabaseReference();
    return reference == null ? null : reference.name();
  }

  /**
   * @return the best name identifier in order of {@link CompoundNameIdentifier}
   */
  @Nullable
  default String getBestNameIdentifier() {
    for (CompoundNameIdentifier id : CompoundNameIdentifier.values()) {
      final String name = getNameIdentifier(id);

      if (name != null) {
        return name;
      }
    }
    return null;
  }

  /**
   * @param id identifier for name
   * @return the mapped identifier or null
   */
  default @Nullable String getNameIdentifier(@Nullable CompoundNameIdentifier id) {
    return switch (id) {
      case null -> null;
      case COMPOUND_NAME -> getCompoundName();
      case IUPAC_NAME -> getIupacName();
      case INTERNAL_ID -> getInternalId();
      case SMILES -> getSmiles();
      case INCHI_KEY -> getInChIKey();
      case INCHI -> getInChI();
      case CAS -> getCAS();
    };
  }


  /**
   * Keep stable as its exported to tools. often the xml key but not always
   *
   * @return defining the annotation method
   */
  default @NotNull String getAnnotationMethodUniqueId() {
    return getXmlAttributeKey();
  }

  default @NotNull String getAnnotationMethodName() {
    return DataTypes.get(getDataType()).getHeaderString();
  }

  /**
   *
   * @return The data type that represents this annotation in the feature table
   * ({@link CompoundAnnotationUtils#annotationTypePriority}
   */
  @NotNull Class<? extends DataType> getDataType();

  /**
   * @return true if this annotation came from an analog (modification-aware) spectral library
   * search. Defaults to false. Used by row-level annotation accessors to optionally exclude analog
   * matches from the standard annotation list.
   */
  default boolean isAnalogMatch() {
    return false;
  }

  /**
   * @return A unique identifier for saving any sub-class of this interface to XML.
   */
  @NotNull String getXmlAttributeKey();

  /**
   * Writes an opening tag that conforms with the
   * {@link FeatureAnnotation#loadFromXML(XMLStreamReader, MZmineProject, ModularFeatureList,
   * ModularFeatureListRow)}  method, so the type can be recognised and delegated to the correct
   * subclass. This allows combination of multiple different {@link FeatureAnnotation}
   * implementations in a single list.
   * <p></p>
   * Uses {@link FeatureAnnotation#getXmlAttributeKey()} to write the correct tags.
   *
   * @param writer The writer
   */
  default void writeOpeningTag(XMLStreamWriter writer) throws XMLStreamException {
    writer.writeStartElement(FeatureAnnotation.XML_ELEMENT);
    writer.writeAttribute(FeatureAnnotation.XML_TYPE_ATTR, getXmlAttributeKey());
  }

  /**
   * Convenience method to supply developers with a closing method for
   * {@link FeatureAnnotation#writeOpeningTag(XMLStreamWriter)}.
   */
  default void writeClosingTag(XMLStreamWriter writer) throws XMLStreamException {
    writer.writeEndElement();
  }

  /**
   * A comment
   */
  @Nullable String getComment();

  /**
   * Creates a pane that visualizes this annotation, e.g., as a card in an annotation overview. Must
   * be called on the JavaFX thread.
   *
   * @param row the row this annotation belongs to, used for actions like opening raw data
   * @return the pane or null if this annotation type has no visualization
   */
  default @Nullable Node createAnnotationPane(@Nullable FeatureListRow row) {
    return null;
  }

  @Nullable
  default IMolecularFormula getCdkFormula() {
    final String formula = getFormula();
    if (formula == null) {
      return null;
    }
    return FormulaUtils.parse(formula);
  }
}
