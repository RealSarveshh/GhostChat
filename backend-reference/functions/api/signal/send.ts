import { Env, json, initDb, validId } from "../../_lib/db";

// POST /api/signal/send  { dst, payload }  -> queues a signaling message for `dst`
export const onRequestPost = async ({ request, env }: { request: Request; env: Env }) => {
  const bad = await initDb(env);
  if (bad) return bad;

  let body: any;
  try {
    body = await request.json();
  } catch {
    return json({ error: "bad_json" }, 400);
  }
  if (!validId(body?.dst) || typeof body?.payload !== "string" || body.payload.length > 32768) {
    return json({ error: "bad_request" }, 400);
  }

  const now = Date.now();
  await env.DB.batch([
    env.DB.prepare("INSERT INTO signals (dst, payload, created) VALUES (?1, ?2, ?3)").bind(body.dst, body.payload, now),
    env.DB.prepare("DELETE FROM signals WHERE created < ?1").bind(now - 5 * 60 * 1000),
  ]);
  return json({ ok: true });
};
