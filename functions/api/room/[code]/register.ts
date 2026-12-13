import { Env, json, initDb, validId } from "../../../_lib/db";

// POST /api/room/:code/register { creatorToken, peerId }  (also the heartbeat)
export const onRequestPost = async ({ params, request, env }: { params: { code: string }; request: Request; env: Env }) => {
  const bad = await initDb(env);
  if (bad) return bad;
  const body: any = await request.json().catch(() => null);
  if (!validId(body?.peerId) || typeof body?.creatorToken !== "string") return json({ error: "bad_request" }, 400);
  const res = await env.DB
    .prepare("UPDATE rooms SET peer_id = ?1, updated_at = ?2 WHERE code = ?3 AND creator_token = ?4")
    .bind(body.peerId, Date.now(), params.code, body.creatorToken)
    .run();
  if (!res.meta?.changes) return json({ error: "unauthorized" }, 403);
  return json({ ok: true });
};
