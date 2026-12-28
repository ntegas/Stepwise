package com.stepwise.core.model

/**
 * A user-named grouping of practice that cuts across Life Areas/Goals (concept §51) — e.g.
 * «Software Development» spanning both the «Programming» Activity and a «500 Hours Programming»
 * Goal. **CANONICAL** except [id]/[sync]. [title] is the only stored field besides identity -
 * this entity's "level" is never stored (`ADR-029`): it is always a read-time sum over this
 * Skill's own [SkillSource] rows, the same "source of truth lives at the Session level, never a
 * maintained total" rule (concept §62) every other progress figure in this app already follows.
 */
data class Skill(
    val id: SkillId,
    val userId: UserId,
    val title: String,
    val sync: SyncMetadata,
)

/**
 * One Activity or Goal a [Skill] draws its level from (`ADR-029`). **CANONICAL** except
 * [id]/[sync]. [sourceId] mirrors [GoalActivityLink]'s own existing polymorphic-reference
 * pattern (a plain id string, discriminated by [sourceKind]) rather than inventing a second
 * shape for the same kind of fan-out. A `GOAL`-kind source is resolved at read time to that
 * Goal's own linked Activities (via [GoalActivityLink]) - never stored expanded here, so editing
 * which Activities a Goal links to automatically changes what any Skill sourcing that Goal adds
 * up, with nothing to keep in sync by hand.
 */
data class SkillSource(
    val id: SkillSourceId,
    val skillId: SkillId,
    val sourceKind: SkillSourceKind,
    val sourceId: String,
    val sync: SyncMetadata,
)
