package io.github.mzmine.modules.dataprocessing.filter_diams2.sliding_mz;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class DiaSlidingMzParametersTest {

  @Test
  void parameterCheckRequiresRegisteredLogic() {
    DiaSlidingMzModule.registerLogic(null);
    final List<String> errors = new ArrayList<>();
    final boolean ok = new DiaSlidingMzParameters().cloneParameterSet()
        .checkParameterValues(errors, true);
    Assertions.assertFalse(ok);
    Assertions.assertTrue(errors.contains(DiaSlidingMzModule.PRO_REQUIRED), errors.toString());
  }
}
