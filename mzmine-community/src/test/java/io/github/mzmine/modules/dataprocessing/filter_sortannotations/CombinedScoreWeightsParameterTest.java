package io.github.mzmine.modules.dataprocessing.filter_sortannotations;

import io.github.mzmine.project.ProjectService;
import io.github.mzmine.util.XMLUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class CombinedScoreWeightsParameterTest {

  @Test
  void constructorCloneAndNativeReadbackKeepNonDefaultWeights() throws Exception {
    final var weights = new CombinedScoreWeights(12, 3, 5, 2, 8, 7);
    final var configured = new CombinedScoreWeightsParameter("Weights", "Test weights", weights);
    Assertions.assertEquals(weights, configured.getValue());

    final var element = XMLUtils.newDocument().createElement("parameter");
    configured.saveValueToXML(ProjectService.getProject(), element);
    final var loaded = new CombinedScoreWeightsParameter();
    loaded.loadValueFromXML(ProjectService.getProject(), element);
    Assertions.assertEquals(weights, loaded.getValue());
    Assertions.assertEquals(weights, loaded.cloneParameter().getValue());

    loaded.setValue(null);
    Assertions.assertNull(loaded.cloneParameter().getValue());
    Assertions.assertEquals(CombinedScoreWeights.DEFAULT_WEIGHTS,
        new CombinedScoreWeightsParameter().getValue());
  }
}
