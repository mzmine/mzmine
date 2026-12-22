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

    parameter.loadValueFromXML(ProjectService.getProject(), saved);
    final var copy = parameter.cloneParameter();
    Assertions.assertFalse(copy.checkValue(ProjectService.getProject(), new ArrayList<>()));
    final var preserved = XMLUtils.newDocument().createElement("parameter");
    copy.saveValueToXML(ProjectService.getProject(), preserved);
    Assertions.assertEquals("3", ((Element) preserved.getFirstChild())
        .getAttribute("peaklist_row_id"));

    project.addFeatureList(table);
    Assertions.assertTrue(copy.checkValue(ProjectService.getProject(), new ArrayList<>()));
    Assertions.assertEquals(List.of(chosen), copy.getValue());
    Assertions.assertEquals(List.of(chosen), parameter.getValue());
  }

  @Test
  void removingATableInvalidatesAnAlreadyResolvedArchiveSelection() throws Exception {
    final var parameter = new FeaturesParameter();
    parameter.loadValueFromXML(ProjectService.getProject(), reference(3));
    Assertions.assertEquals(List.of(chosen), parameter.getValue());

    project.removeFeatureList(table);
    Assertions.assertTrue(parameter.getValue().isEmpty());
    Assertions.assertFalse(parameter.checkValue(ProjectService.getProject(), new ArrayList<>()));
  }

  @Test
  void renamingTheSelectedTableKeepsTheManualPickAndSavesItsCurrentName() throws Exception {
    final var parameter = new FeaturesParameter();
    parameter.setValue(List.of(chosen));
    table.setName("renamed");

    Assertions.assertEquals(List.of(chosen), parameter.getValue());
    final var xml = XMLUtils.newDocument().createElement("parameter");
    parameter.saveValueToXML(ProjectService.getProject(), xml);
    Assertions.assertEquals(table.getName(), ((Element) xml.getFirstChild())
        .getAttribute("peaklist_name"));
    final var copy = new FeaturesParameter();
    copy.loadValueFromXML(ProjectService.getProject(), xml);
    Assertions.assertEquals(List.of(chosen), copy.getValue());
  }

  @Test
  void resolvedReferencesCannotBeSavedIntoAnotherProject() throws Exception {
    final var parameter = new FeaturesParameter();
    parameter.loadValueFromXML(ProjectService.getProject(), reference(3));
    Assertions.assertEquals(List.of(chosen), parameter.getValue());
    final var copy = parameter.cloneParameter();

    final var otherProject = new MZmineProjectImpl();
    ProjectService.getProjectManager().setCurrentProject(otherProject);
    otherProject.addFeatureList(table);
    assertUnavailable(copy);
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
    parameter.saveValueToXML(ProjectService.getProject(), xml);
    Assertions.assertFalse(xml.hasChildNodes());
    Assertions.assertTrue(parameter.getValue().isEmpty());
    Assertions.assertFalse(parameter.checkValue(ProjectService.getProject(), new ArrayList<>()));
  }

  @Test
  void roundTripsSelectionByProjectTableRowIdAndRawFile() throws Exception {
    final var configured = new FeaturesParameter();
    configured.setValue(List.of(alternate, chosen));
    final var xml = XMLUtils.newDocument().createElement("parameter");
    configured.saveValueToXML(ProjectService.getProject(), xml);

    final var loaded = new FeaturesParameter();
    loaded.loadValueFromXML(ProjectService.getProject(), XMLUtils.load(XMLUtils.saveToString(xml)).getDocumentElement());

    Assertions.assertEquals(List.of(alternate, chosen), loaded.getValue());
    Assertions.assertEquals("3", ((Element) xml.getFirstChild())
        .getAttribute("peaklist_row_id"));
  }

  @Test
  void legacyEmptyNodesRemainAnEmptySelection() throws Exception {
    final var parameter = new FeaturesParameter();
    parameter.setValue(List.of(chosen));
    final var root = XMLUtils.load(
        "<parameter><feature><peaklist_name/><peaklist_row_id/><rawdatafile_name/></feature></parameter>")
        .getDocumentElement();
    parameter.loadValueFromXML(ProjectService.getProject(), root);

    Assertions.assertTrue(parameter.getValue().isEmpty());
    Assertions.assertTrue(parameter.checkValue(ProjectService.getProject(), new ArrayList<>()));
  }

  @Test
  void missingOrAmbiguousReferencesPreventUsingTheResolvedSubset() throws Exception {
    final var parameter = new FeaturesParameter();
    parameter.setValue(List.of(alternate));
    final var saved = reference(999);
    saved.appendChild(saved.getOwnerDocument().importNode(reference(3).getFirstChild(), true));
    parameter.loadValueFromXML(ProjectService.getProject(), saved);
    Assertions.assertEquals(List.of(chosen), parameter.getValue());
    Assertions.assertFalse(parameter.checkValue(ProjectService.getProject(), new ArrayList<>()));
    Assertions.assertFalse(parameter.cloneParameter().checkValue(ProjectService.getProject(), new ArrayList<>()));

    table.addRow(new ModularFeatureListRow(table, 3));
    parameter.loadValueFromXML(ProjectService.getProject(), reference(3));
    Assertions.assertTrue(parameter.getValue().isEmpty());
    Assertions.assertFalse(parameter.checkValue(ProjectService.getProject(), new ArrayList<>()));
  }

  @Test
  void malformedEntryRejectsTheSelectionAsAWhole() throws Exception {
    final var parameter = new FeaturesParameter();
    final var saved = reference(3);
    XMLUtils.appendElement(saved, "feature").setAttribute("peaklist_name", table.getName());

    Assertions.assertThrows(IllegalArgumentException.class, () -> parameter.loadValueFromXML(ProjectService.getProject(), saved));
    Assertions.assertTrue(parameter.getValue().isEmpty());
    Assertions.assertFalse(parameter.checkValue(ProjectService.getProject(), new ArrayList<>()));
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
