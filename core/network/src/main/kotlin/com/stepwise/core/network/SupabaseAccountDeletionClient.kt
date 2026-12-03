package com.stepwise.core.network

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.ktor.client.statement.HttpResponse
import io.ktor.http.isSuccess

private const val DELETE_ACCOUNT_FUNCTION_NAME = "delete-account"

/**
 * The one place this app calls supabase-kt's `Functions` plugin (`/DEVELOPMENT_PROTOCOL.md`'s
 * centralization principle, same reasoning [SupabaseAuthClient] already states for `Auth`) —
 * `:data`'s `AuthRepositoryImpl` depends on this, not on [SupabaseClient] directly.
 *
 * [DELETE_ACCOUNT_FUNCTION_NAME] is the first (and so far only) Edge Function this project has
 * (`ADR-021`, DEV-030) — a real server-side hard delete of the caller's own `auth.users` row
 * plus every `user_id`-owned row across every table, authenticated by the caller's own current
 * session JWT (the Functions plugin forwards it automatically), never a service-role key the
 * client would otherwise need to hold. `ARCHITECTURE.md` §21's "never trust the client's local
 * state as the source of truth" principle applies here exactly as it does to Billing's own
 * deferred Edge Function (`ADR-021`'s own analogy) - this call either succeeds server-side or it
 * didn't happen; [deleteAccount] throws on any non-2xx response rather than guessing.
 */
class SupabaseAccountDeletionClient(
    private val client: SupabaseClient,
) {
    suspend fun deleteAccount() {
        val response: HttpResponse = client.functions.invoke(function = DELETE_ACCOUNT_FUNCTION_NAME)
        check(response.status.isSuccess()) { "delete-account Edge Function returned ${response.status}" }
    }
}
