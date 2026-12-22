package io.github.mzmine.modules.io.projectsave;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.taskcontrol.TaskStatus;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(60)
class ProjectSavingTaskTest {

  private static final String OLD_CONTENT = "previous project";

  @TempDir
  Path tempDir;
  private Path projectFile;

  @BeforeEach
  void setUp() throws Exception {
    projectFile = tempDir.resolve("project.mzmine");
    Files.writeString(projectFile, OLD_CONTENT);
  }

  @Test
  void failedFeatureListKeepsOldProject() throws Exception {
    // missing selected scans make saving of the metadata throw
    final ProjectSavingTask task = saveProjectWithLists(createList("good", true),
        createList("broken", false));

    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertTrue(task.getErrorMessage().contains("broken"), task.getErrorMessage());
    Assertions.assertEquals(OLD_CONTENT, Files.readString(projectFile));
    try (Stream<Path> files = Files.list(tempDir)) {
      Assertions.assertEquals(List.of(projectFile), files.toList());
    }
  }

  @Test
  void savedFeatureListReplacesOldProject() throws Exception {
    final ProjectSavingTask task = saveProjectWithLists(createList("good", true));

    Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
    try (ZipFile zip = new ZipFile(projectFile.toFile())) {
      Assertions.assertNotNull(zip.getEntry(FeatureListSaveTask.getDataFileName("good")));
      Assertions.assertNotNull(zip.getEntry(FeatureListSaveTask.getMetadataFileName("good")));
    }
  }

  private @NotNull ProjectSavingTask saveProjectWithLists(
      final @NotNull ModularFeatureList... featureLists) {
    final MZmineProjectImpl project = new MZmineProjectImpl();
    for (final ModularFeatureList featureList : featureLists) {
      project.addFeatureList(featureList);
    }
    final ParameterSet parameters = new ProjectSaveAsParameters().cloneParameterSet();
    parameters.setParameter(ProjectSaveAsParameters.projectFile, projectFile.toFile());
    parameters.setParameter(ProjectSaveAsParameters.option, ProjectSaveOption.REFERENCING);

    final ProjectSavingTask task = new ProjectSavingTask(project, parameters, Instant.now());
    task.run();
    return task;
  }

  private static @NotNull ModularFeatureList createList(final @NotNull String name,
      final boolean withSelectedScans) {
    final RawDataFileImpl raw = new RawDataFileImpl("sample.mzML", null, null);
    raw.addScan(new SimpleScan(raw, 1, 1, 0f, null, new double[]{100d}, new double[]{10d},
        MassSpectrumType.CENTROIDED, PolarityType.POSITIVE, "", Range.closed(0d, 2000d)));
    final ModularFeatureList featureList = new ModularFeatureList(name, null, raw);
    if (withSelectedScans) {
      featureList.setSelectedScans(raw, raw.getScans());
    }
    return featureList;
  }
}
