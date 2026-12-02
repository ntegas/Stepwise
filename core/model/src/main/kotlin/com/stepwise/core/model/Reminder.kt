package com.stepwise.core.model

/**
 * A reminder attached to a one-off [Task] or a [Habit] (`/DATA_MODEL.md`'s `reminders` sketch,
 * `ADR-019`, DEV-027) — at most one per owner, referenced by that owner's own `reminderId`
 * field. **CANONICAL** except [id]/[sync].
 *
 * **Relative-only, never a stored absolute fire instant** (`ADR-019`): [minutesBefore] is how
 * long before the owner's own anchor time this reminder fires. The anchor itself - `Task.time`
 * for a one-off Task, or `RecurrenceRule.time` plus that rule's own next occurrence date for a
 * recurring owner (any Task with a live `RecurrenceRule`, or a [Habit], whose own schedule *is*
 * a `RecurrenceRule`) - is resolved fresh every time this reminder is (re)scheduled, never
 * cached here, for the same "derived, not an independently-mutable value" reason `ADR-018`
 * already applies to Timer elapsed time. [ownerType] is deliberately [ReminderOwnerKind], not
 * [ExecutableKind]: Activity has no date/time field to anchor a reminder to.
 */
data class Reminder(
    val id: ReminderId,
    val userId: UserId,
    val ownerType: ReminderOwnerKind,
    val ownerId: String,
    val minutesBefore: Int,
    val sync: SyncMetadata,
)
