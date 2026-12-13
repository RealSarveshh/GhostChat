import { Env, json, initDb, validId } from "../../_lib/db";

const ADJ = ["amber","violet","shadow","quiet","misty","ember","hollow","silver","pale","dusk","faint","drift","echo","frost","ash","wisp"];
const NOUN = ["fox","owl","wolf","raven","moth","crow","lynx","hare","wren","stag","moon","comet","ember","reef","cave","veil"];
const pick = (a: string[]) => a[Math.floor(Math.random() * a.length)];

// POST /api/room/create { peerId } -> { code, creatorToken, createdAt }
export const onRequestPost = async ({ request, env }: { request: Request; env: Env }) => {
  const bad = await initDb(env);
  if (bad) return bad;
  const body: any = await request.json().catch(() => null);
  if (!validId(body?.peerId)) return json({ error: "bad_request" }, 400);

  const now = Date.now();
  const creatorToken = crypto.randomUUID();
  for (let i = 0; i < 5; i++) {
    const code = `${pick(ADJ)}-${pick(NOUN)}-${crypto.randomUUID().replace(/-/g, "").slice(0, 4)}`;
    const res = await env.DB
      .prepare("INSERT OR IGNORE INTO rooms (code, peer_id, creator_token, created_at, updated_at) VALUES (?1, ?2, ?3, ?4, ?4)")
      .bind(code, body.peerId, creatorToken, now)
      .run();
    if (res.meta?.changes) return json({ code, creatorToken, createdAt: now });
  }
  return json({ error: "could_not_allocate_code" }, 500);
};
