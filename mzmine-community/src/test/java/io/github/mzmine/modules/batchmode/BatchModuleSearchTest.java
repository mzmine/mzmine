package io.github.mzmine.modules.batchmode;

import io.github.mzmine.gui.framework.fx.FilterableTreeItem;
import io.github.mzmine.modules.MZmineModuleCategory;
import io.github.mzmine.modules.dataprocessing.align_join.JoinAlignerModule;
import io.github.mzmine.modules.dataprocessing.featdet_chromatogramdeconvolution.minimumsearch.MinimumSearchFeatureResolverModule;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class BatchModuleSearchTest {

  @Test
  void findsModuleByAliasAndMatchesTermsAcrossNameAndTags() {
    final var module = new MinimumSearchFeatureResolverModule();
    final var wrapper = new BatchModuleWrapper(module);
    final var root = new FilterableTreeItem<Object>(MZmineModuleCategory.FEATURE_RESOLVING);
    final var item = new FilterableTreeItem<Object>(wrapper);
    root.getSourceChildren().add(item);

    Assertions.assertSame(item, root.expandAllMatches(
        BatchModuleWrapper.createSearchPredicate("CHROMATOGRAM deconvolution")));
    Assertions.assertSame(item, root.expandAllMatches(
        BatchModuleWrapper.createSearchPredicate("resolver  deconv search")));
    Assertions.assertNull(root.expandAllMatches(
        BatchModuleWrapper.createSearchPredicate("deconvolution unmatched")));
    Assertions.assertEquals(module.getName(), wrapper.toString());
  }

  @Test
  void findsUntaggedModulesAndRestoresThemWhenSearchIsCleared() {
    final var wrapper = new BatchModuleWrapper(new JoinAlignerModule());
    final var root = new FilterableTreeItem<Object>(MZmineModuleCategory.ALIGNMENT);
    final var item = new FilterableTreeItem<Object>(wrapper);
    root.getSourceChildren().add(item);

    Assertions.assertSame(item,
        root.expandAllMatches(BatchModuleWrapper.createSearchPredicate("aligner Join")));
    Assertions.assertSame(root,
        root.expandAllMatches(BatchModuleWrapper.createSearchPredicate("alignment")));
    Assertions.assertTrue(root.getChildren().isEmpty());

    root.expandAllMatches(BatchModuleWrapper.createSearchPredicate(""));
    Assertions.assertEquals(List.of(item), root.getChildren());
  }
}
