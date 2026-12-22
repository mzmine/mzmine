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

package io.github.mzmine.modules.dataprocessing.id_lipidid.common.identification.matched_levels;

import static java.util.Objects.requireNonNullElse;

import io.github.mzmine.datamodel.IonizationType;
import io.github.mzmine.datamodel.IsotopePattern;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.datamodel.features.compoundannotations.DatabaseReference;
import io.github.mzmine.datamodel.features.compoundannotations.FeatureAnnotation;
import io.github.mzmine.datamodel.features.types.DataType;
import io.github.mzmine.datamodel.features.types.DataTypes;
import io.github.mzmine.datamodel.features.types.annotations.DatabaseReferenceType;
import io.github.mzmine.datamodel.features.types.annotations.LipidMatchListType;
import io.github.mzmine.datamodel.identities.iontype.IonType;
import io.github.mzmine.datamodel.structures.MolecularStructure;
import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import io.github.mzmine.modules.dataprocessing.id_lipidid.annotation_modules.LipidAnnotationUtils;
import io.github.mzmine.modules.dataprocessing.id_lipidid.common.identification.ILipidAnnotation;
import io.github.mzmine.modules.dataprocessing.id_lipidid.common.identification.MolecularSpeciesLevelAnnotation;
import io.github.mzmine.modules.dataprocessing.id_lipidid.common.identification.SpeciesLevelAnnotation;
import io.github.mzmine.modules.dataprocessing.id_lipidid.common.lipids.LipidAnnotationLevel;
import io.github.mzmine.modules.dataprocessing.id_lipidid.common.lipids.LipidFragment;
import io.github.mzmine.modules.io.projectload.version_3_0.CONST;
import io.github.mzmine.modules.tools.isotopeprediction.IsotopePatternCalculator;
import io.github.mzmine.modules.visualization.spectra.matchedlipid.MatchedLipidPane;
import io.github.mzmine.util.FormulaUtils;
import io.github.mzmine.util.ParsingUtils;
import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Logger;
import javafx.scene.Node;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLStreamWriter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.openscience.cdk.interfaces.IMolecularFormula;

public class MatchedLipid implements FeatureAnnotation {

  public static final String XML_ELEMENT = "matchedlipid";
  private static final Logger logger = Logger.getLogger(MatchedLipid.class.getName());
  private static final String XML_LIPID_ANNOTATION_ELEMENT = "lipidannotation";
  private static final String XML_ACCURATE_MZ = "accuratemz";
  private static final String XML_IONIZATION_TYPE = "ionizationtype";
  private static final String XML_MATCHED_FRAGMENTS = "matchedfragments";
  private static final String XML_MSMS_SCORE = "msmsscore";
  private static final String XML_COMMENT = "comment";
  private static final String XML_STATUS = "status";
  private static final String XML_OVERALL_QUALITY_SCORE = "overallqualityscore";
  private static final String XML_PREFERRED_ANNOTATION_LEVEL = "preferredannotationlevel";
  private static final String XML_DATABASE_REFERENCE = "database_reference";

  private static final DatabaseReference LEGACY_DATABASE = DatabaseReference.of(
      "Rule-based lipid fragmentation", null, "mzmine <4.12");

  private final ILipidAnnotation lipidAnnotation;
  private final @Nullable Double accurateMz;
  private final IonizationType ionizationType;
  private final Set<LipidFragment> matchedFragments;
  private final @Nullable Double msMsScore;
  private final MatchedLipidStatus status;
  private final DatabaseReference databaseReference;
  private String comment;
  private @NotNull LipidAnnotationLevel preferredAnnotationLevel;
  private @Nullable Float overallQualityScore;

  /**
   * Pattern is calculated for ion so cannot be saved in {@link ILipidAnnotation}
   */
  private final Supplier<Optional<IsotopePattern>> pattern = LazyConstant.of(() -> {
    // catch exceptions otherwise the LazyConstant may retry on next call
    try {
      return Optional.ofNullable(IsotopePatternCalculator.calculateFeatureAnnotationIsotopePattern(
          getLipidAnnotation().getMolecularFormula(), getAdductType()));
    } catch (Throwable e) {
      return Optional.empty();
    }
  });

  public MatchedLipid(@NotNull final ILipidAnnotation lipidAnnotation,
      @Nullable final Double accurateMz, @NotNull final IonizationType ionizationType,
      @Nullable final Set<LipidFragment> matchedFragments, @Nullable final Double msMsScore) {
    this(lipidAnnotation, accurateMz, ionizationType, matchedFragments, msMsScore,
        MatchedLipidStatus.MATCHED);
  }

  /**
   * @param lipidAnnotation  identified lipid
   * @param accurateMz       matched m/z
   * @param ionizationType   ionization of the matched lipid
   * @param matchedFragments fragment matches, when available
   * @param msMsScore        fragment match score
   * @param status           confidence status
   */
  public MatchedLipid(@NotNull final ILipidAnnotation lipidAnnotation,
      @Nullable final Double accurateMz, @NotNull final IonizationType ionizationType,
      @Nullable final Set<LipidFragment> matchedFragments, @Nullable final Double msMsScore,
      @NotNull final MatchedLipidStatus status) {
    this(lipidAnnotation, accurateMz, ionizationType, matchedFragments, msMsScore, status,
        DatabaseReference.CURRENT_MZMINE_DATABASE);
  }

  /**
   * @param lipidAnnotation   identified lipid
   * @param accurateMz        matched m/z
   * @param ionizationType    ionization of the matched lipid
   * @param matchedFragments  fragment matches, when available
   * @param msMsScore         fragment match score
   * @param status            confidence status
   * @param databaseReference version of the lipid fragmentation rules, if known
   */
  private MatchedLipid(@NotNull final ILipidAnnotation lipidAnnotation,
      @Nullable final Double accurateMz, @NotNull final IonizationType ionizationType,
      @Nullable final Set<LipidFragment> matchedFragments, @Nullable final Double msMsScore,
      @NotNull final MatchedLipidStatus status,
      @NotNull final DatabaseReference databaseReference) {
    this.lipidAnnotation = lipidAnnotation;
    this.accurateMz = accurateMz;
    this.ionizationType = ionizationType;
    this.matchedFragments = matchedFragments;
    this.msMsScore = msMsScore;
    this.status = status;
    this.databaseReference = databaseReference;
    this.comment = status.getComment();
    this.preferredAnnotationLevel = lipidAnnotation.getLipidAnnotationLevel();
  }

  public static MatchedLipid loadFromXML(XMLStreamReader reader,
      Collection<RawDataFile> possibleFiles) throws XMLStreamException {
    // differentiate between old and new versions
    if ((reader.isStartElement() && reader.getLocalName().equals(XML_ELEMENT))) {
      // is old style start element
      logger.finest("Found old style lipid annotation entry, will convert to new one on save.");
    } else if (reader.isStartElement() && reader.getLocalName()
        .equals(FeatureAnnotation.XML_ELEMENT) && reader.getAttributeValue(null,
        FeatureAnnotation.XML_TYPE_ATTR).equals(XML_ELEMENT)) {
      // is new style start element
      logger.finest("Found new style lipid annotation entry.");
    } else {
      throw new IllegalStateException(
          "Cannot load matched lipid from the current element. Wrong name.");
    }

    ILipidAnnotation lipidAnnotation = null;
    Double accurateMz = null;
    IonizationType ionizationType = null;
    Set<LipidFragment> lipidFragments = null;
    Double msMsScore = null;
    String comment = "";
    MatchedLipidStatus status = null;
    Float overallQualityScore = null;
    LipidAnnotationLevel preferredAnnotationLevel = null;
    DatabaseReference databaseReference = null;
    while (reader.hasNext() && !(reader.isEndElement() && (reader.getLocalName().equals(XML_ELEMENT)
        || reader.getLocalName().equals(FeatureAnnotation.XML_ELEMENT)))) {
      reader.next();
      if (!reader.isStartElement()) {
        continue;
      }

      switch (reader.getLocalName()) {
        case XML_LIPID_ANNOTATION_ELEMENT -> {
          if (reader.getAttributeValue(null, XML_LIPID_ANNOTATION_ELEMENT)
              .equals(LipidAnnotationLevel.SPECIES_LEVEL.name())) {
            lipidAnnotation = SpeciesLevelAnnotation.loadFromXML(reader);
          } else if (reader.getAttributeValue(null, XML_LIPID_ANNOTATION_ELEMENT)
              .equals(LipidAnnotationLevel.MOLECULAR_SPECIES_LEVEL.name())) {
            lipidAnnotation = MolecularSpeciesLevelAnnotation.loadFromXML(reader);
          }
        }
        case XML_ACCURATE_MZ -> accurateMz = Double.parseDouble(reader.getElementText());
        case XML_IONIZATION_TYPE ->
            ionizationType = ParsingUtils.ionizationNameToIonizationType(reader.getElementText());
        case XML_MATCHED_FRAGMENTS ->
            lipidFragments = loadLipidFragmentsFromXML(reader, possibleFiles);
        case XML_MSMS_SCORE -> msMsScore = Double.parseDouble(reader.getElementText());
        case XML_COMMENT -> {
          if (reader.hasNext() && reader.next() == XMLStreamConstants.CHARACTERS) {
            String text = reader.getText();
            if (!Objects.equals(text, CONST.XML_NULL_VALUE)) {
              comment = text;
            }
          }
        }
        case XML_STATUS -> status = MatchedLipidStatus.parseOrElse(reader.getElementText(),
            MatchedLipidStatus.UNCONFIRMED);
        case XML_OVERALL_QUALITY_SCORE -> {
          final String text = reader.getElementText();
          if (!Objects.equals(text, CONST.XML_NULL_VALUE)) {
            overallQualityScore = Float.parseFloat(text);
          }
        }
        case XML_PREFERRED_ANNOTATION_LEVEL ->
            preferredAnnotationLevel = UniqueIdSupplier.parseOrElse(reader.getElementText(),
                LipidAnnotationLevel.values(), null);
        case XML_DATABASE_REFERENCE ->
            databaseReference = DataTypes.get(DatabaseReferenceType.class).loadFromXML(reader);
        default -> {
        }
      }
    }
    if (status == null) {
      status = MatchedLipidStatus.UNCONFIRMED; // should always load
    }

    final ILipidAnnotation resolvedLipidAnnotation = Objects.requireNonNull(lipidAnnotation,
        "Cannot load matched lipid without lipid annotation.");
    MatchedLipid matchedLipid = new MatchedLipid(resolvedLipidAnnotation, accurateMz,
        ionizationType, lipidFragments, msMsScore, status,
        databaseReference == null ? LEGACY_DATABASE : databaseReference);

    if (preferredAnnotationLevel != null) {
      matchedLipid.setPreferredAnnotationLevel(preferredAnnotationLevel);
    }
    if (comment != null) {
      matchedLipid.setComment(comment);
    }
    if (overallQualityScore != null) {
      matchedLipid.setOverallQualityScore(overallQualityScore);
    }
    return matchedLipid;
  }

  private static Set<LipidFragment> loadLipidFragmentsFromXML(XMLStreamReader reader,
      Collection<RawDataFile> possibleFiles) throws XMLStreamException {
    if (!(reader.isStartElement() && reader.getLocalName().equals(XML_MATCHED_FRAGMENTS))) {
      throw new IllegalStateException(
          "Cannot load matched lipid fragments from the current element. Wrong name.");
    }

    Set<LipidFragment> lipidFragments = new HashSet<>();
    while (reader.hasNext() && !(reader.isEndElement() && reader.getLocalName()
        .equals(XML_MATCHED_FRAGMENTS))) {
      reader.next();
      if (!reader.isStartElement()) {
        continue;
      }
      lipidFragments.add(LipidFragment.loadFromXML(reader, possibleFiles));
    }
    return lipidFragments;
  }

  /**
   * @param match the matched lipid
   * @return the exact ion m/z of the matched lipid and adduct, divided by the charge of the adduct
   */
  public static double getExactMass(@NotNull MatchedLipid match) {
    return LipidAnnotationUtils.calculateLipidIonMass(match.getLipidAnnotation(),
        match.getIonizationType());
  }

  public ILipidAnnotation getLipidAnnotation() {
    return lipidAnnotation;
  }

  @Nullable
  public Double getAccurateMz() {
    return accurateMz;
  }

  public IonizationType getIonizationType() {
    return ionizationType;
  }

  @NotNull
  public Set<LipidFragment> getMatchedFragments() {
    return requireNonNullElse(matchedFragments, Set.of());
  }

  @Nullable
  public Double getMsMsScore() {
    return msMsScore;
  }

  public @NotNull LipidAnnotationLevel getPreferredAnnotationLevel() {
    return preferredAnnotationLevel;
  }

  public void setPreferredAnnotationLevel(
      final @NotNull LipidAnnotationLevel preferredAnnotationLevel) {
    switch (lipidAnnotation) {
      case SpeciesLevelAnnotation _ ->
        // cannot set preferred level to molecular species for species level annotation
          this.preferredAnnotationLevel = LipidAnnotationLevel.SPECIES_LEVEL;
      case MolecularSpeciesLevelAnnotation _ ->
          this.preferredAnnotationLevel = preferredAnnotationLevel;
    }
  }

  @Override
  public String getComment() {
    return comment;
  }

  @Override
  public @Nullable IMolecularFormula getCdkFormula() {
    return lipidAnnotation.getMolecularFormula();
  }

  public void setComment(String comment) {
    this.comment = comment;
  }

  public MatchedLipidStatus getStatus() {
    return status;
  }

  public @Nullable Float getOverallQualityScore() {
    return overallQualityScore;
  }

  public void setOverallQualityScore(@Nullable Float overallQualityScore) {
    this.overallQualityScore = overallQualityScore;
  }

  @Override
  public String toString() {
    return lipidAnnotation.getAnnotation(preferredAnnotationLevel);
  }


  @Override
  public void saveToXML(@NotNull XMLStreamWriter writer, ModularFeatureList flist,
      ModularFeatureListRow row) throws XMLStreamException {
    writeOpeningTag(writer);

    lipidAnnotation.saveToXML(writer);
    writer.writeStartElement(XML_ACCURATE_MZ);
    writer.writeCharacters(accurateMz.toString());
    writer.writeEndElement();
    writer.writeStartElement(XML_IONIZATION_TYPE);
    writer.writeCharacters(ionizationType.name());
    writer.writeEndElement();
    writer.writeStartElement(XML_MATCHED_FRAGMENTS);
    if (matchedFragments != null) {
      for (LipidFragment lipidFragment : matchedFragments) {
        lipidFragment.saveToXML(writer);
      }
    } else {
      writer.writeCharacters(CONST.XML_NULL_VALUE);
    }
    writer.writeEndElement();
    writer.writeStartElement(XML_MSMS_SCORE);
    writer.writeCharacters(msMsScore.toString());
    writer.writeEndElement();
    writer.writeStartElement(XML_COMMENT);
    writer.writeCharacters(requireNonNullElse(comment, CONST.XML_NULL_VALUE));
    writer.writeEndElement();
    writer.writeStartElement(XML_STATUS);
    writer.writeCharacters(status.name());
    writer.writeEndElement();
    writer.writeStartElement(XML_PREFERRED_ANNOTATION_LEVEL);
    writer.writeCharacters(preferredAnnotationLevel.getUniqueID());
    writer.writeEndElement();
    writer.writeStartElement(XML_OVERALL_QUALITY_SCORE);
    if (overallQualityScore != null) {
      writer.writeCharacters(overallQualityScore.toString());
    } else {
      writer.writeCharacters(CONST.XML_NULL_VALUE);
    }
    writer.writeEndElement();

    writer.writeStartElement(XML_DATABASE_REFERENCE);
    DataTypes.get(DatabaseReferenceType.class).saveToXML(writer, databaseReference);
    writer.writeEndElement();

    writeClosingTag(writer);
  }

  @Override
  public @Nullable Double getPrecursorMZ() {
    return getExactMass(this);
  }

  @Override
  public @Nullable MolecularStructure getStructure() {
    return null;
  }

  @Override
  public @Nullable String getSmiles() {
    return null;
  }

  @Override
  public @Nullable String getIsomericSmiles() {
    return null;
  }

  @Override
  public @Nullable String getInChI() {
    return null;
  }

  @Override
  public @Nullable String getInChIKey() {
    return null;
  }

  @Override
  public @Nullable String getCompoundName() {
    return getLipidAnnotation().getAnnotation();
  }

  @Override
  public @Nullable String getIupacName() {
    return null;
  }

  @Override
  public @Nullable String getCAS() {
    return null;
  }

  @Override
  public @Nullable String getInternalId() {
    return null;
  }

  @Override
  public @Nullable String getFormula() {
    return FormulaUtils.getFormulaString(getLipidAnnotation().getMolecularFormula());
  }

  @Override
  public @Nullable IonType getAdductType() {
    try {
      return getIonizationType().toIonType();
    } catch (Exception e) {
      logger.fine(() -> "Error parsing ion type " + getIonizationType().toString());
      return null;
    }
  }

  @Override
  public @Nullable Float getMobility() {
    return null;
  }

  @Override
  public @Nullable Float getCCS() {
    return null;
  }

  @Override
  public @Nullable Float getRT() {
    return null;
  }

  @Override
  public @Nullable Float getScore() {
    return getOverallQualityScore();
  }

  @Override
  public @Nullable IsotopePattern getIsotopePattern() {
    return pattern.get().orElse(null);
  }

  @Override
  public @NotNull DatabaseReference getDatabaseReference() {
    return databaseReference;
  }

  @Override
  public @NotNull Class<? extends DataType> getDataType() {
    return LipidMatchListType.class;
  }

  @Override
  public @NotNull String getXmlAttributeKey() {
    return XML_ELEMENT;
  }

  @Override
  public @Nullable Node createAnnotationPane(@Nullable FeatureListRow row) {
    final MatchedLipidPane pane = new MatchedLipidPane(this, row);
    // same min height as SpectralMatchPanelFX so cards in one list get similar heights
    pane.setMinHeight(200);
    return pane;
  }
}
