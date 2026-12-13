import { Env, json, initDb, sleep, validId } from "../../_lib/db";

// GET /api/signal/poll?id=ME&after=SEQ&wait=15
// Long-poll: holds up to `wait` seconds (max 15) until a message for ME arrives.
export const onRequestGet = async ({ request, env }: { request: Request; env: Env }) => {
  const bad = await initDb(env);
  if (bad) return bad;

  const url = new URL(request.url);
  const id = url.searchParams.get("id");
  const after = Number(url.searchParams.get("after") || 0) || 0;
  const wait = Math.min(Math.max(Number(url.searchParams.get("wait") ?? 15) || 0, 0), 15);
  if (!validId(id)) return json({ error: "bad_id" }, 400);

  const deadline = Date.now() + wait * 1000;
  for (;;) {
    const { results } = await env.DB
      .prepare("SELECT seq, payload FROM signals WHERE dst = ?1 AND seq > ?2 ORDER BY seq LIMIT 50")
      .bind(id, after)
      .all();
    if (results.length || Date.now() >= deadline) {
      const last = results.length ? results[results.length - 1].seq : after;
      return json({ last, messages: results.map((r: any) => r.payload) });
    }
    await sleep(1000);
  }
};
