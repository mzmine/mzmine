package io.github.mzmine.modules.tools.tools_autoparam.optimizer.gui;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class OptimizationResultsDisplaySortTest {

  @Test
  void displayValuesSortByTheirNumber() {
    final List<String> values = new ArrayList<>(
        List.of("1.2E4", "Wavelet", "9500.0", "0.025 minutes", "0.1 minutes", "-1"));
    values.sort(OptimizationResultsViewBuilder::compareDisplayValues);
    Assertions.assertEquals(
        List.of("-1", "0.025 minutes", "0.1 minutes", "9500.0", "1.2E4", "Wavelet"), values);
  }
}
