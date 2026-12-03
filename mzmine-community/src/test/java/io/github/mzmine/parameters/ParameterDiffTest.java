package io.github.mzmine.parameters;

import io.github.mzmine.modules.batchmode.BatchModeParameters;
import io.github.mzmine.modules.batchmode.BatchQueue;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectionModule;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectionParameters;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectors;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.centroid.CentroidMassDetectorParameters;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.factor_of_lowest.FactorOfLowestMassDetectorParameters;
import io.github.mzmine.modules.impl.MZmineProcessingStepImpl;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.IntegerParameter;
import io.github.mzmine.parameters.parametertypes.combonested.NestedCombo;
import io.github.mzmine.parameters.parametertypes.combonested.NestedComboParameter;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ParameterDiffTest {

  @Test
  void qualifiesOnlyActiveChangesInRepeatedBatchSteps() {
    final var method = new MassDetectionParameters().cloneParameterSet();
    final var detector = method.getParameter(MassDetectionParameters.massDetector);
    detector.setValue(MassDetectors.CENTROID);
    detector.getEmbeddedParameters().setParameter(CentroidMassDetectorParameters.noiseLevel, 10d);
    final var batch = new BatchModeParameters().cloneParameterSet();
    final var queue = new BatchQueue();
    final var module = new MassDetectionModule();
    queue.add(new MZmineProcessingStepImpl<>(module, method));
    queue.add(new MZmineProcessingStepImpl<>(module, method.cloneParameterSet()));
    batch.setParameter(BatchModeParameters.batchQueue, queue);
    final var before = batch.cloneParameterSet();
    final var edited = queue.get(1).getParameterSet().getParameter(MassDetectionParameters.massDetector);
    edited.getEmbeddedParameters(MassDetectors.FACTOR_OF_LOWEST)
        .setParameter(FactorOfLowestMassDetectorParameters.noiseFactor, 41d);
    Assertions.assertTrue(ParameterUtils.diff(before, batch, true).isEmpty());
    edited.getEmbeddedParameters().setParameter(CentroidMassDetectorParameters.noiseLevel, 11d);
    final var changes = ParameterUtils.diff(before, batch, true);
    Assertions.assertEquals(1, changes.size());
    final var change = changes.getFirst();
    Assertions.assertEquals(List.of(BatchModeParameters.batchQueue.getName(), "Step 2", module.getName(),
        detector.getName(), MassDetectors.CENTROID.getStableId(), "Noise level"), change.path());
    Assertions.assertEquals(10d, change.before().parameter().getValue());
    Assertions.assertEquals(11d, change.after().parameter().getValue());
  }

  @Test
  void editsToANestedChoiceLeaveItsSnapshotIntact() {
    final var threshold = new IntegerParameter("Threshold", "Minimum value");
    final var choices = new TreeMap<String, ParameterSet>();
    choices.put("Manual", new SimpleParameterSet(threshold).cloneParameterSet());
    final var picker = new NestedComboParameter("Mode", "Choose settings", choices, "Manual");
    picker.setValue(new NestedCombo(choices, "Manual"));
    final var after = new SimpleParameterSet(picker).cloneParameterSet();
    final var before = after.cloneParameterSet();
    after.getParameter(picker).getChoices().get("Manual").setParameter(threshold, 7);
    final var changes = ParameterUtils.diff(before, after, true);
    Assertions.assertEquals(1, changes.size());
    Assertions.assertEquals(List.of("Mode", "Manual", "Threshold"), changes.getFirst().path());
    Assertions.assertEquals(7, changes.getFirst().after().parameter().getValue());
  }
}
