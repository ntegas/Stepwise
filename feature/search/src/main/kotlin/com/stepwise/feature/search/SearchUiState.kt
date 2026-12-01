package com.stepwise.feature.search

/**
 * The same explicit loading/signed-out/error shape every other list `UiState` in this project
 * already establishes ([TaskInboxUiState][com.stepwise.feature.tasksinbox.TaskInboxUiState],
 * `ProjectListUiState`). [Content.query] and [Content.results] live together since a query
 * change never leaves [Content] - there is no separate "searching" state because filtering is
 * synchronous substring matching over an already-loaded in-memory list, not a new round-trip.
 */
sealed interface SearchUiState {
    data object Loading : SearchUiState

    data object SignedOut : SearchUiState

    data class Content(
        val query: String = "",
        val results: List<SearchResult> = emptyList(),
    ) : SearchUiState

    data object Error : SearchUiState
}
