# DESIGN_SYSTEM.md — Design Tokens & Reusable Components

Implemented in `:core:designsystem` (ARCHITECTURE.md §5: depends on nothing but Compose — no `:core:model`, no domain types, no Room/network). Real values below are DEV-003's deliverable. **VERIFIED** — compiles, and passes ktlint + detekt — via a real GitHub Actions CI run (see `PROJECT_STATE.md`'s DEV-003 findings for the full account of what that took). This sandbox itself can no longer build any part of this repository locally at all (not just this module) — see `PROJECT_STATE.md`'s VERIFICATION DEBT for why; CI is the sole source of truth for this build going forward.

## Provisional visual identity — not a locked brand decision

No brand identity exists yet in `PRODUCT_CANON.md`. The color palette below is a placeholder chosen to read as "focus and forward progress" (a calm indigo/teal pairing) so the theme is usable today — changing it later means editing `theme/Color.kt`, not any screen. Treat every hex value here as provisional; a real design pass can replace them without touching component code, which is the entire point of centralizing them.

## Tokens (`core/designsystem/.../theme/`)

- **Colors** (`Color.kt`, `Theme.kt`) — full Material3 light/dark `ColorScheme` (primary/secondary/tertiary/error, each with its `on*`/`*Container` pair, plus background/surface/surfaceVariant). `StepwiseTheme(darkTheme, content)` is the one entry point every screen wraps in.
- **Typography** (`Type.kt`) — a Material3 `Typography` covering display/headline/title/body/label at large+medium, using the system font (`FontFamily.Default`) — no custom typeface has been chosen.
- **Spacing** (`Spacing.kt`) — `StepwiseSpacing`: none(0)/extraSmall(4)/small(8)/medium(16)/large(24)/extraLarge(32)/extraExtraLarge(48), all `Dp`. Material3 has no built-in spacing scale, so this is the one every screen uses instead of a raw `.dp` literal.
- **Shapes** (`Shape.kt`) — `StepwiseShapes`: a Material3 5-tier `Shapes` (extraSmall 4dp → extraLarge 28dp corner radius).
- **Elevation** (`Elevation.kt`) — `StepwiseElevation`: level0(0dp)/level1(1dp)/level2(3dp)/level3(6dp)/level4(8dp)/level5(12dp), matching Material3's tonal elevation scale.
- **Icon sizing** (`Elevation.kt`) — `StepwiseIconSize`: small(16dp)/medium(24dp)/large(32dp)/extraLarge(48dp).
- **Animation** (`Motion.kt`) — `StepwiseMotion`: short/medium/long duration constants (100/300/500ms) and a standard/emphasized easing curve. No animated component exists yet to consume these — they exist so the first one that does reads a shared value instead of inventing its own.
- **Component states**: covered per-component (enabled/disabled, selected, loading) rather than as a separate token category — Material3's own state layer mechanics are used as-is rather than reimplemented.

## Reusable components (`core/designsystem/.../component/`)

Built now — domain-agnostic, no dependency on a Goal/Task/Activity type:

`StepwiseButton` / `StepwiseOutlinedButton` / `StepwiseTextButton`, `StepwiseCard`, `StepwiseAssistChip` / `StepwiseFilterChip` / `StepwiseSingleSelectChipRow<T>` (DEV-021 — a generic single-select chip row with an optional leading "none" chip, extracted once a third feature-module picker would otherwise have duplicated the same `LazyRow` + `StepwiseFilterChip` shape; generic over `T` via `itemId`/`itemLabel` lambdas rather than taking a domain type, since this module still depends on nothing but Compose), `StepwiseDialog`, `StepwiseTopBar`, `StepwiseBottomNavigation` (+ `StepwiseNavigationItem`), `StepwiseEmptyState`, `StepwiseLoadingState`, `StepwiseErrorState`, `StepwiseLinearProgressIndicator` / `StepwiseCircularProgressIndicator`.

**Deliberately deferred**: `StepwiseGoalCard`, `StepwiseTaskRow`, `StepwiseActivityRow` — each is shaped around a domain model (`Goal`, `Task`, `Activity`) that doesn't exist as a Kotlin type yet (`:core:model` is DEV-004's Canonical Data Model). Building them now would mean guessing at fields DEV-004 might define differently. They're built on top of `StepwiseCard` once that model exists — not reinvented as their own card chrome. Also still missing: a dedicated **Switch/Checkbox** component for a plain boolean on/off control. Until one exists, `StepwiseFilterChip` is the stand-in (DEV-021's Life Area "Archived" toggle in `feature/vision/.../LifeAreaFormScreen.kt` — a single chip whose `selected` state *is* the boolean, not a choice among siblings). This is a disclosed reuse-of-convenience, not "the" pattern for a boolean field — the next screen needing one should build a real Switch component rather than assume this is settled, per the DEV-021 design review that flagged it as silent otherwise.

No component contains a string literal: every user-facing string is a caller-supplied parameter (`DEVELOPMENT_PROTOCOL.md` rule 25 — i18n from day one; this module has no string-resource/localization layer of its own, the feature module calling it does).

## Accessibility (`DEVELOPMENT_PROTOCOL.md` rules 23–24)

- **Touch targets**: `StepwiseButton`/`StepwiseOutlinedButton`/`StepwiseTextButton` enforce a 48dp minimum height.
- **Content descriptions**: every icon-only affordance (`StepwiseTopBar`'s navigation/action icon, `StepwiseBottomNavigation`'s items) takes a required content-description — never defaulted to null when the icon is the only affordance for the action. For `StepwiseTopBar` this is a **compile-time** guarantee, not just a convention: `navigationAction`/`action` take a `StepwiseTopBarAction(icon, contentDescription, onClick)` value, not three independently-nullable parameters that could in principle disagree — fixed at DEV-033's accessibility audit, which found this section's own claim had drifted from the actual (then-nullable) signature. Purely decorative icons (`StepwiseEmptyState`/`StepwiseErrorState`'s illustrative icon) pass `contentDescription = null` deliberately, per Compose's own accessibility guidance for non-interactive decoration.
- **Scalable text / contrast**: inherited from Material3's own `Typography`/`ColorScheme` mechanics (`.sp` units scale with system font size — DEV-033's audit confirmed every `Type.kt` style uses `.sp`, never `.dp`, for `fontSize`/`lineHeight`/`letterSpacing`; the color schemes above meet Material3's built-in contrast pairing between `on*` roles and their surface).
- **Screen reader support / reduced motion**: not yet exercised by a real interactive flow. Mechanically verifiable properties (every `Icon()` call has a real content description or an explicit decorative `null`, no hardcoded strings, no sub-48dp touch targets, `values-ru/` parity with `values/`) were swept clean at DEV-033 — real TalkBack traversal order/announcement correctness and reduced-motion behavior still need a physical device/TalkBack session this sandbox cannot run, tracked as `VERIFICATION DEBT` rather than asserted here without one.
- **Adaptive UI** (phones/large phones/tablets/orientation, window size classes): still not addressed — DEV-033's audit confirmed zero `WindowSizeClass`/`BoxWithConstraints`/`LocalConfiguration`-orientation usage and no `material3-adaptive`/`material3-window-size-class` dependency anywhere in the repo, i.e. this is a from-scratch build, not a touch-up. Deliberately not added speculatively in this pass: the library's current API (`currentWindowAdaptiveInfo`) has an in-flight V1→V2 migration as of late 2025/2026, and this sandbox cannot compile-verify a new dependency + API surface before it reaches CI. Tracked as `VERIFICATION DEBT` with a concrete next step (add `androidx.compose.material3:material3-adaptive`, call `currentWindowAdaptiveInfo()` at the `:app` composition root, apply one real breakpoint to a list screen such as Plan/Progress) rather than guessed at here.

## Until further phases

Feature screens read tokens/components from this module; they never invent their own color/spacing/shape/elevation constant, per `DEVELOPMENT_PROTOCOL.md` rule 20.
