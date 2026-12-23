package io.github.mzmine.modules.visualization.pfas;

import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.compoundannotations.pfas.PfasAnnotation;
import io.github.mzmine.datamodel.features.compoundannotations.pfas.PfasAnnotationMethod;
import io.github.mzmine.datamodel.features.compoundannotations.pfas.PfasExplainedSignals;
import io.github.mzmine.datamodel.features.compoundannotations.pfas.PfasExplainedSignals.SubFormulaPeak;
import io.github.mzmine.datamodel.features.compoundannotations.pfas.PfasMatchedPeak;
import io.github.mzmine.datamodel.features.types.annotations.pfas.PfasMatchListType;
import io.github.mzmine.javafx.mvci.FxInteractor;
import io.github.mzmine.javafx.util.FxColorUtil;
import io.github.mzmine.modules.visualization.molstructure.StructureHighlights;
import io.github.mzmine.util.FormulaUtils;
import io.mzio.fragmenter.NeutralElimination;
import io.mzio.fragmenter.StructureFragments;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.openscience.cdk.interfaces.IAtomContainer;

/**
 * Loads the PFAS annotations of the selected row and finds the substructure of the selected
 * spectrum peak.
 */
final class PfasAnnotationMatchInteractor extends FxInteractor<PfasAnnotationMatchModel> {

  // m/z values of one mass list peak in different datasets are identical
  private static final double SAME_PEAK_MZ = 1e-6;

  private final @NotNull PfasMatchColors colors;
  // rule peak substructures are searched on first selection, per shown signals
  private final Map<PfasMatchedPeak, Optional<StructureFragments.Match>> ruleMatches = new HashMap<>();
  private @Nullable PfasMatchSignals ruleMatchesOf;

  /**
   * @param model  viewer model
   * @param colors dataset colors, the highlight takes the color of the selected peak
   */
  PfasAnnotationMatchInteractor(final @NotNull PfasAnnotationMatchModel model,
      final @NotNull PfasMatchColors colors) {
    super(model);
    this.colors = colors;
  }

  /**
   * Loads the annotations and matching settings of the selected row and selects the best
   * annotation.
   */
  @Override
  public void updateModel() {
    final FeatureListRow row = model.selectedRowProperty().get();
    final List<PfasAnnotation> annotations =
        row == null ? List.of() : Objects.requireNonNullElse(row.get(PfasMatchListType.class),
            List.of());
    model.settingsProperty().set(row == null || row.getFeatureList() == null ? null
        : PfasAnnotationMethod.latestSettings(row.getFeatureList().getAppliedMethods()));
    model.getAnnotations().setAll(annotations);
    model.selectedAnnotationProperty().set(annotations.isEmpty() ? null : annotations.getFirst());
  }

  /**
   * Highlights the substructure of the selected peak: a substructure signal or a rule-based signal
   * whose fragment formula is a substructure.
   */
  void updateHighlight() {
    final PfasMatchSignals signals = model.signalsProperty().get();
    final Double mz = model.selectedMzProperty().get();
    final IAtomContainer molecule = signals == null ? null : signals.molecule();
    if (mz == null || molecule == null) {
      setHighlight(null, null, null);
      return;
    }
    // the cursor snaps to the closest item of any dataset, mostly the MS/MS spectrum, so peaks
    // are found by m/z, all datasets take their values from the same mass list
    final PfasExplainedSignals subFormulas = signals.subFormulas();
    final SubFormulaPeak substructure = subFormulas == null ? null
        : subFormulas.subFormulaPeaks().stream().filter(SubFormulaPeak::isSubstructure)
            .filter(p -> Math.abs(p.mz() - mz) < SAME_PEAK_MZ).findFirst().orElse(null);
    if (substructure != null && substructure.substructure() != null) {
      setHighlight(StructureHighlights.highlight(molecule, substructure.substructure(), colors.substructure()),
          note(substructure.substructure(), substructure.charge()), colors.substructure());
      return;
    }
    if (ruleMatchesOf != signals) {
      ruleMatches.clear();
      ruleMatchesOf = signals;
    }
    final PfasMatchedPeak rulePeak = signals.annotation().getMatchedPeaks().stream()
        .filter(p -> Math.abs(p.observedMz() - mz) < SAME_PEAK_MZ).findFirst().orElse(null);
    final StructureFragments.Match rule = rulePeak == null ? null
        : ruleMatches.computeIfAbsent(rulePeak,
            p -> Optional.ofNullable(FormulaUtils.parse(p.formula())).map(StructureFragments::elementCounts)
                .map(counts -> signals.fragments().find(counts, p.charge()))).orElse(null);
    if (rule == null) {
      setHighlight(null, null, null);
    } else {
      setHighlight(StructureHighlights.highlight(molecule, rule, colors.rule()), note(rule, rulePeak.charge()),
          colors.rule());
    }
  }

  /**
   * @param structure highlighted structure, or null
   * @param note      how the fragment differs from the substructure, or null
   * @param color     dataset color of the selected peak, or null without highlight
   */
  private void setHighlight(final @Nullable IAtomContainer structure,
      final @Nullable String note, final @Nullable Color color) {
    model.highlightedStructureProperty().set(structure);
    model.highlightNoteProperty().set(note);
    // the note gets the glow color of the structure
    model.highlightColorProperty()
        .set(color == null ? null : FxColorUtil.awtColorToFX(StructureHighlights.glowColor(color)));
  }

  /**
   * @param match  substructure of the selected peak
   * @param charge charge of the fragment ion
   * @return "HF loss", "3 HF loss", "H rearrangement" or both, null for the plain substructure
   */
  static @Nullable String note(final @NotNull StructureFragments.Match match,
      final int charge) {
    final List<String> notes = new ArrayList<>();
    final int hf = match.eliminated().getOrDefault(NeutralElimination.HF, 0);
    if (hf > 0) {
      notes.add(hf == 1 ? "HF loss" : "%d HF loss".formatted(hf));
    }
    if (match.isHydrogenRearrangement(charge)) {
      notes.add("H rearrangement");
    }
    return notes.isEmpty() ? null : String.join(", ", notes);
  }

}
