// Shared helpers for Pages Functions. No route is generated from this file
// (it exports no onRequest* handlers).
export interface Env {
  DB: any; // D1 binding named "DB"
}

export const json = (data: unknown, status = 200) =>
  new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
  });

export const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

let ready = false;
export async function initDb(env: Env): Promise<Response | null> {
  if (!env.DB) {
    return json(
      { error: "D1 binding 'DB' missing. Pages -> Settings -> Bindings -> add D1 database as variable DB." },
      500
    );
  }
  if (!ready) {
    await env.DB.batch([
      env.DB.prepare(
        "CREATE TABLE IF NOT EXISTS signals (seq INTEGER PRIMARY KEY AUTOINCREMENT, dst TEXT NOT NULL, payload TEXT NOT NULL, created INTEGER NOT NULL)"
      ),
      env.DB.prepare("CREATE INDEX IF NOT EXISTS idx_signals_dst ON signals (dst, seq)"),
      env.DB.prepare(
        "CREATE TABLE IF NOT EXISTS rooms (code TEXT PRIMARY KEY, peer_id TEXT NOT NULL, creator_token TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)"
      ),
    ]);
    ready = true;
  }
  return null;
}

export const validId = (v: unknown): v is string =>
  typeof v === "string" && /^[A-Za-z0-9_-]{4,64}$/.test(v);
