package io.github.mzmine.parameters.parametertypes.selectors;

import io.github.mzmine.datamodel.FeatureStatus;
import io.github.mzmine.datamodel.features.ModularFeature;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.util.XMLUtils;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

class FeaturesParameterTest {

  private final MZmineProjectImpl project = new MZmineProjectImpl();
  private final RawDataFileImpl target = new RawDataFileImpl("sample & reference", null, null);
  private final RawDataFileImpl other = new RawDataFileImpl("control", null, null);
  private final ModularFeatureList table =
      new ModularFeatureList("features & matches", null, List.of(target, other));
  private final ModularFeature chosen = new ModularFeature(table, target, FeatureStatus.DETECTED);
  private final ModularFeature alternate = new ModularFeature(table, other, FeatureStatus.DETECTED);
  private io.github.mzmine.datamodel.MZmineProject previous;

  @BeforeEach
  void prepareProject() {
    previous = ProjectService.getProject();
    ProjectService.getProjectManager().setCurrentProject(project);
    project.addFile(target);
    project.addFile(other);
    table.addRow(new ModularFeatureListRow(table, 41));
    final var row = new ModularFeatureListRow(table, 3);
    row.addFeature(target, chosen);
    row.addFeature(other, alternate);
    chosen.setMZ(100d);
    chosen.setRT(1f);
    alternate.setMZ(101d);
    alternate.setRT(1f);
    table.addRow(row);
    project.addFeatureList(table);
  }

  @AfterEach
  void restoreProject() {
    ProjectService.getProjectManager().setCurrentProject(previous);
  }

  @Test
  void projectConfigurationCanRestoreSelectionAfterTheFeatureTableArrives() throws Exception {
    final var parameter = new FeaturesParameter();
    final var saved = reference(3);
    project.removeFeatureList(table);

    FeaturesParameter.loadProjectReferencesLater(project, () -> parameter.loadValueFromXML(saved));
    final var copy = parameter.cloneParameter();
    Assertions.assertFalse(copy.checkValue(new ArrayList<>()));
    final var preserved = XMLUtils.newDocument().createElement("parameter");
    copy.saveValueToXML(preserved);
    Assertions.assertEquals("3", ((Element) preserved.getFirstChild())
        .getElementsByTagName("peaklist_row_id").item(0).getTextContent());

    project.addFeatureList(table);
    Assertions.assertTrue(copy.checkValue(new ArrayList<>()));
    Assertions.assertEquals(List.of(chosen), copy.getValue());
    Assertions.assertEquals(List.of(chosen), parameter.getValue());
  }

  @Test
  void deferredSelectionBelongsToTheProjectItWasLoadedFrom() throws Exception {
    final var parameter = new FeaturesParameter();
    final var saved = reference(3);
    FeaturesParameter.loadProjectReferencesLater(project, () -> parameter.loadValueFromXML(saved));

    ProjectService.getProjectManager().setCurrentProject(new MZmineProjectImpl());
    Assertions.assertFalse(parameter.checkValue(new ArrayList<>()));
    Assertions.assertTrue(parameter.getValue().isEmpty());
  }

  @Test
  void resolvedReferencesCannotBeSavedIntoAnotherProject() throws Exception {
    final var parameter = new FeaturesParameter();
    parameter.loadValueFromXML(reference(3));
    Assertions.assertEquals(List.of(chosen), parameter.getValue());
    final var copy = parameter.cloneParameter();

    final var otherProject = new MZmineProjectImpl();
    ProjectService.getProjectManager().setCurrentProject(otherProject);
    // Sharing a table does not transfer a saved selection to the other project.
    otherProject.addFeatureList(table);
    assertUnavailable(copy);
  }

  @Test
  void removingATableInvalidatesAnAlreadyResolvedArchiveSelection() throws Exception {
    final var parameter = new FeaturesParameter();
    final var saved = reference(3);
    FeaturesParameter.loadProjectReferencesLater(project, () -> parameter.loadValueFromXML(saved));
    Assertions.assertEquals(List.of(chosen), parameter.getValue());

    project.removeFeatureList(table);
    assertUnavailable(parameter);
  }

  @Test
  void aManualSelectionCannotBeSavedAfterSwitchingProjects() throws Exception {
    final var parameter = new FeaturesParameter();
    parameter.setValue(List.of(chosen));
    ProjectService.getProjectManager().setCurrentProject(new MZmineProjectImpl());
    assertUnavailable(parameter);
  }

  /**
   * @param parameter selection whose original feature table is no longer available
   */
  private void assertUnavailable(final @NotNull FeaturesParameter parameter) throws Exception {
    final var xml = XMLUtils.newDocument().createElement("parameter");
    parameter.saveValueToXML(xml);
    Assertions.assertFalse(xml.hasChildNodes());
    Assertions.assertTrue(parameter.getValue().isEmpty());
    Assertions.assertFalse(parameter.checkValue(new ArrayList<>()));
  }

  @Test
  void roundTripsSelectionByProjectTableRowIdAndRawFile() throws Exception {
    final var configured = new FeaturesParameter();
    configured.setValue(List.of(alternate, chosen));
    final var xml = XMLUtils.newDocument().createElement("parameter");
    configured.saveValueToXML(xml);

    final var loaded = new FeaturesParameter();
    loaded.loadValueFromXML(XMLUtils.load(XMLUtils.saveToString(xml)).getDocumentElement());

    Assertions.assertEquals(List.of(alternate, chosen), loaded.getValue());
    Assertions.assertEquals("3", ((Element) xml.getFirstChild())
        .getElementsByTagName("peaklist_row_id").item(0).getTextContent());
  }

  @Test
  void legacyEmptyNodesRemainAnEmptySelection() throws Exception {
    final var parameter = new FeaturesParameter();
    parameter.setValue(List.of(chosen));
    final var root = XMLUtils.load(
        "<parameter><feature><peaklist_name/><peaklist_row_id/><rawdatafile_name/></feature></parameter>")
        .getDocumentElement();
    parameter.loadValueFromXML(root);

    Assertions.assertTrue(parameter.getValue().isEmpty());
    Assertions.assertTrue(parameter.checkValue(new ArrayList<>()));
  }

  @Test
  void missingOrAmbiguousReferencesCannotLeaveAnOldSelectionActive() throws Exception {
    final var parameter = new FeaturesParameter();
    parameter.setValue(List.of(chosen));
    final var missing = reference(999);
    Assertions.assertThrows(IllegalArgumentException.class,
        () -> parameter.loadValueFromXML(missing));
    Assertions.assertTrue(parameter.getValue().isEmpty());
    Assertions.assertFalse(parameter.checkValue(new ArrayList<>()));
    Assertions.assertFalse(parameter.cloneParameter().checkValue(new ArrayList<>()));

    table.addRow(new ModularFeatureListRow(table, 3));
    final var ambiguous = reference(3);
    Assertions.assertThrows(IllegalArgumentException.class,
        () -> parameter.loadValueFromXML(ambiguous));
    Assertions.assertTrue(parameter.getValue().isEmpty());

    parameter.setValue(List.of(alternate));
    Assertions.assertTrue(parameter.checkValue(new ArrayList<>()));
  }

  /**
   * @param rowId persisted row ID
   * @return feature selection XML targeting the fixture table and raw file
   */
  private @NotNull Element reference(final int rowId) throws Exception {
    final var root = XMLUtils.newDocument().createElement("parameter");
    final var feature = XMLUtils.appendElement(root, "feature");
    XMLUtils.appendElement(feature, "peaklist_name").setTextContent(table.getName());
    XMLUtils.appendElement(feature, "peaklist_row_id").setTextContent(Integer.toString(rowId));
    XMLUtils.appendElement(feature, "rawdatafile_name").setTextContent(target.getName());
    return root;
  }
}
