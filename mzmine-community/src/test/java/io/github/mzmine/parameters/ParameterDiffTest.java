package io.github.mzmine.parameters;

import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.IntegerParameter;
import io.github.mzmine.parameters.parametertypes.StringParameter;
import io.github.mzmine.parameters.parametertypes.submodules.OptionalModuleParameter;
import io.github.mzmine.parameters.parametertypes.submodules.ParameterSetParameter;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ParameterDiffTest {

  @Test
  void matchesByNameAndReturnsNativeValuesInParameterOrder() {
    final var threshold = new IntegerParameter("Threshold", "", 4);
    final var unchanged = new IntegerParameter("Unchanged", "", 8);
    final var added = new IntegerParameter("Added", "", 9);
    final var removed = new IntegerParameter("Removed", "", 10);
    final var before = new SimpleParameterSet(unchanged, threshold, removed).cloneParameterSet();
    final var after = new SimpleParameterSet(added, threshold, unchanged).cloneParameterSet();
    after.setParameter(threshold, 7);

    Assertions.assertEquals(List.of(
        new ParameterDifference<>(after.getParameter(added), null, 9),
        new ParameterDifference<>(after.getParameter(threshold), 4, 7),
        new ParameterDifference<>(before.getParameter(removed), 10, null)),
        ParameterUtils.diff(before, after));
    Assertions.assertTrue(ParameterUtils.diff(after, after.cloneParameterSet()).isEmpty());
  }

  @Test
  void typedParameterDiffReturnsItsDeclaredValueType() {
    final var before = new IntegerParameter("Threshold", "", 4);
    final var after = new IntegerParameter("Threshold", "", 7);
    final var change = ParameterUtils.diff(before, after);
    Assertions.assertNotNull(change);
    final Integer original = change.before();
    final Integer updated = change.after();
    Assertions.assertEquals(4, original);
    Assertions.assertEquals(7, updated);
  }

  @Test
  void sameNameWithDifferentValueTypesRetainsBothValues() {
    final var before = new SimpleParameterSet(new IntegerParameter("Threshold", "", 4)).cloneParameterSet();
    final var after = new SimpleParameterSet(new StringParameter("Threshold", "", "auto")).cloneParameterSet();
    final var changes = ParameterUtils.diff(before, after);
    Assertions.assertEquals(1, changes.size());
    Assertions.assertEquals(4, changes.getFirst().before());
    Assertions.assertEquals("auto", changes.getFirst().after());
  }

  @Test
  void callerCanCompareAParameterSetValue() {
    final var threshold = new IntegerParameter("Threshold", "", 4);
    final var inner = new SimpleParameterSet(threshold).cloneParameterSet();
    final var group = new ParameterSetParameter<>("Settings", "", inner);
    final var before = new SimpleParameterSet(group).cloneParameterSet();
    final var after = before.cloneParameterSet();
    after.getValue(group).setParameter(threshold, 7);

    final var changes = ParameterUtils.diff(before, after);
    Assertions.assertEquals(1, changes.size());
    final var change = changes.getFirst();
    Assertions.assertSame(after.getParameter(group), change.parameter());
    final var previous = Assertions.assertInstanceOf(ParameterSet.class, change.before());
    final var updated = Assertions.assertInstanceOf(ParameterSet.class, change.after());
    Assertions.assertEquals(List.of(new ParameterDifference<>(updated.getParameter(threshold), 4, 7)),
        ParameterUtils.diff(previous, updated));
  }

  @Test
  void embeddedGroupReportsItsTypedSelectionAndAllowsNestedComparison() {
    final var threshold = new IntegerParameter("Threshold", "", 4);
    final var inner = new SimpleParameterSet(threshold).cloneParameterSet();
    final var group = new OptionalModuleParameter<>("Settings", "", inner, true);
    final var before = new SimpleParameterSet(group).cloneParameterSet();
    final var after = before.cloneParameterSet();
    after.getParameter(group).getEmbeddedParameters().setParameter(threshold, 7);

    final var changes = ParameterUtils.diff(before, after);
    Assertions.assertEquals(1, changes.size());
    final var previous = before.getParameter(group);
    final var updated = after.getParameter(group);
    final ParameterDifference<Boolean> change = ParameterUtils.diff(previous, updated);
    Assertions.assertEquals(change, changes.getFirst());
    Assertions.assertNotNull(change);
    Assertions.assertEquals(Boolean.TRUE, change.before());
    Assertions.assertEquals(Boolean.TRUE, change.after());
    Assertions.assertEquals(List.of(new ParameterDifference<>(
            updated.getEmbeddedParameters().getParameter(threshold), 4, 7)),
        ParameterUtils.diff(previous.getEmbeddedParameters(), updated.getEmbeddedParameters()));
  }
}
