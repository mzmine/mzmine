# mzmine knowledge base

- Before reviewing or changing processing history, selections, parameter cloning, batch execution
  or project I/O, read the relevant sections of `../mzio_mzmine/docs/mzmine-knowledge-base.md`
  if that sibling checkout is available. The path is relative to this repository root.
- A public checkout is sufficient. Verify the intended behaviour against the checked-out source,
  Javadoc, tests and production callers. Trace how inputs are recorded and replayed before treating
  a surprising result as a bug. If the evidence conflicts, ask before changing behaviour.

# Factories

- When creating graphical user interfaces, try using existing factory classes in
  io.github.mzmine.javafx.components.util or io.github.mzmine.javafx.components.factories
- When creating new charts, check if we have an appropriate chart, dataset and/or renderer in
  io.github.mzmine.gui.chartbasics.simplechart

# Code style

- When creating new methods or updating methods, add @Nullable and @NotNull annotations to method
  parameters and return values. Use the JetBrains annotations.
  - Don't add these annotations to existing methods unless you explicitly checked that they are
    correct
- Don't apply Objects.requireNonNull checks or similar to annotated variables.
- If variables do not change, make them final.
- use exhaustive switches when pattern matching sealed interfaces or enums.
- Use java.util.Logger for logging
- Prefer separate files over nested classes
- Never add the license yourself, the IDE will do that automatically on commit.
- Add javadoc, use @param and @return
- Never use static imports for static method accesses. Only import the class and qualify the call
  with the class name.

# Inline Comments

- Use short comments to clarify non-obvious logic or business rules.
- Prefer comments above the line they explain.
- Mark decision points with `// decision:` and assumptions with `// assumption:`
- Do not over-comment, use explanatory naming for classes, methods, and variables

# Java FX

- Set a single observable list/collection to JavaFX UI components and update it via setAll instead
  of setting new lists so we can bind and add listeners and they don't get discarded.

# Scope of changes

Keep branches and PRs focused so they are easy to review and changes to mzmine internals stay
maintainable.

- A feature branch adds a single feature. Do not bundle related or unrelated changes, refactorings
  or fixes into it. Suggest them as separate branches instead.
- Branches that change mzmine internals contain only those changes and nothing else. Internals
  include:
  - batch processing and data import, e.g., `BatchTask`, `AllSpectralDataImportModule`,
    `BatchWizardTab`, WizardBatchBuilder classes
  - core data models, e.g., `ModularDataModel`, `MetadataTable`, `MZmineProject`
  - any new way of saving data other than adding a new `DataType`, e.g., new fields in project
    save/load, new files in the project archive
- If a change grows beyond its original scope, or a feature branch starts to change internals, stop
  and tell the user. Suggest moving the extra changes to a new branch.
- Prefer the smallest change that satisfies the established requirement.

# Verification

- Always ask the user for input from the user if uncertainties arise during implementation

# Design philosophy

- There is no "undo" in mzmine, processing module creates a new output instead via the
  `OriginalFeatureListOption`. If a step can produce an undesired result, the user can simply
  reapply the step.
  - This also applies to task canceling. If the cancel comes in too late, it's ok to
    add the result to the project, as it can simply be removed.
- A module should rather perform a single task than multiple ones. Potentially split large steps
  into multiple modules. Ask for verification in that case.
- If multiple algorithms can be used to perform a task, use a `ModuleOptionsEnumComboParameter` to
  create a single entry point in a larger module (see `IntensityNormalizerParameters`)  

# Parameters

- Never create a ParameterSet with just `new XParameters()`; use
  `new XParameters().cloneParameterSet()`. Exception: `WizardStepParameters` (cloning causes a
  ClassCastException).
- When adding a `Parameter` to an existing `ParameterSet`, override `handleLoadedParameters` so
  batches saved before the change keep the old default behaviour.
  - If the module's behaviour changes anyway, increment the ParameterSet version and add a short
    user-facing message in `getVersionMessage`.