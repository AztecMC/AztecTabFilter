# Maintenance Changelog

## 2026-08-20

- Updated the Spigot API dependency to `26.2-R0.1-SNAPSHOT` and the plugin declaration to `api-version: '26.2'`.
- Added `block-argument-completion-commands`, enforced at `HIGHEST` priority after command completers run, with case-insensitive alias/canonical-name matching and `aztectabfilter.bypass` support.
- Added default protection for the disclosure-prone EssentialsX `/help`, `/powertool`, and `/essentials` command families, including every declared alias and `essentials:` namespaced variant. The defaults also apply to existing configs that do not yet contain the new key.
- Bumped the plugin version to `0.20.6-SNAPSHOT`.

## 2026-07-07

- Pinned the Spigot API dependency to `26.1.1-R0.1-SNAPSHOT`, the newest Spigot API snapshot outside the 45-day window for this run.
- Updated Maven compiler configuration to build with Java release `25`, matching the selected Minecraft API runtime.
- Removed unused stale/HTTP Maven repositories so dependency resolution uses the Spigot repositories and Maven Central.
- Fixed group blacklist filtering so `group-blacklists` checks each group's invisible-command list instead of its visible-command list.
