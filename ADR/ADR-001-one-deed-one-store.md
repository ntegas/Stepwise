# ADR-001: one deed, one store

30 December 2026. Accepted. Replaces every earlier decision about tasks, activities, habits, routines, programmes and sync.

**Context.** The owner found that the app did not work the way they wanted and asked to define it again. The new product has
one entity instead of eight. The old code had 21 modules, 40 tables-related files and a sync layer without a live server.

**Decision.**

- One record type `Item` for deeds, steps, lines and lists.
- Three modules. `:domain` is pure Kotlin and holds every rule.
- All data is in memory as an immutable `Data`; engines are functions over it that return changes.
- The database is one Room table of JSON rows. Queries are not needed because the memory answers them, a new optional field
  needs no migration, and the saved copy uses the same form.
- No dependency injection framework: one `App` object creates the store.
- A new database file. The old one is not read: the owner chose to start empty.

**Consequences.** Foreign keys are not checked by the database; engines tolerate missing links. Everything is loaded at start.
Measure again when one person has more than about 50 000 records, or when several devices write at once (stage 7).

**Rejected.** Keeping the old modules and renaming (the rules contradict each other); one table per record type (ten migrations
for the same result).
