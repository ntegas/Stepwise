// delete-account — the one Edge Function this project has (ADR-021, DEV-030, THREAT_MODEL.md §8).
//
// Deletes the CALLER'S OWN account: a real hard delete of the auth.users row, not a
// tombstone/soft-disable (ADR-021 point 4 — a stale/offline second device must not be able to
// resurrect a deleted account's data, which a soft-disable alone would not close since RLS would
// still treat a disabled row as a valid principal unless every policy also checked a disabled
// flag).
//
// Every user_id-owned table in supabase/migrations/*.sql declares
// `references auth.users(id) on delete cascade`, and every nested-ownership table (milestones,
// goal_activity_links, session_metric_values, recurrence_occurrences) cascades again from its own
// parent the same way — so a single auth.admin.deleteUser call is the entire cascade: Postgres's
// own FK cascade deletes every owned row transitively, nothing here re-implements that
// table-by-table.
//
// Runs only with the service-role key (SECURITY_ARCHITECTURE.md — "service role protection": this
// key exists only in Edge Function runtime configuration, never in any client artifact), but
// never on anyone's behalf but the caller's own: the caller's JWT identifies them via
// callerClient.auth.getUser() first, and that resolved id — never a client-supplied body field —
// is the only id ever passed to deleteUser.
import { createClient } from "jsr:@supabase/supabase-js@2";

Deno.serve(async (req: Request) => {
  const authHeader = req.headers.get("Authorization");
  if (!authHeader) {
    return new Response(JSON.stringify({ error: "Missing Authorization header" }), {
      status: 401,
      headers: { "Content-Type": "application/json" },
    });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL")!;
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY")!;
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;

  // Scoped to the caller's own JWT only — resolves *who is calling*, nothing more.
  const callerClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authHeader } },
  });

  const { data: callerData, error: callerError } = await callerClient.auth.getUser();
  if (callerError || !callerData?.user) {
    return new Response(JSON.stringify({ error: "Invalid or expired session" }), {
      status: 401,
      headers: { "Content-Type": "application/json" },
    });
  }
  const callerUserId = callerData.user.id;

  // Service-role client — RLS-exempt, used only for this one resolved-above id, never a
  // caller-supplied one (THREAT_MODEL.md's Supabase/RLS section: Edge Functions are the only
  // context trusted to bypass RLS, and only ever on the caller's own account here).
  const adminClient = createClient(supabaseUrl, serviceRoleKey);

  const { error: deleteError } = await adminClient.auth.admin.deleteUser(callerUserId);
  if (deleteError) {
    // DEV-030 review fix (security reviewer, LOW): deleteError.message is a Supabase admin SDK
    // internal detail, not something to hand back to the client verbatim - logged server-side
    // (Edge Function logs) instead, same "don't leak details that would help an attacker"
    // instinct this project's own SECURITY_ARCHITECTURE.md applies to every other error path.
    console.error("delete-account: adminClient.auth.admin.deleteUser failed", deleteError);
    return new Response(JSON.stringify({ error: "Account deletion failed" }), {
      status: 500,
      headers: { "Content-Type": "application/json" },
    });
  }

  return new Response(JSON.stringify({ success: true }), {
    status: 200,
    headers: { "Content-Type": "application/json" },
  });
});
