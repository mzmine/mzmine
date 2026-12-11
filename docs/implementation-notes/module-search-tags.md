# Module search tags

## Intention

Help users find modules in quick access and batch mode using alternative names and keywords.

## Decisions

- Modules opt in by overriding `MZmineModule#getSearchTags()` and returning their keywords and phrases as a list. The default list is empty.
- The shared module tree matches every query term as a case-insensitive substring. Terms can match across the module name and multiple tags.
- Tags are used only by the search filter. Results display the module name.
