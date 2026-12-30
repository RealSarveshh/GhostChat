export interface PagesEnv {
  ROOM_API?: { fetch(request: Request): Promise<Response> };
}

export async function proxyRoom(request: Request, env: PagesEnv): Promise<Response> {
  if (!env.ROOM_API) {
    return new Response(JSON.stringify({ error: "Room backend service binding is missing" }), {
      status: 503,
      headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
    });
  }
  const url = new URL(request.url);
  url.pathname = url.pathname.replace(/^\/api(?=\/)/, "");
  return env.ROOM_API.fetch(new Request(url.toString(), request));
}
