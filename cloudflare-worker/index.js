const corsHeaders = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, POST, DELETE, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type'
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...corsHeaders, 'Content-Type': 'application/json' }
  });
}

const ADJECTIVES = ['amber', 'violet', 'shadow', 'quiet', 'misty', 'ember', 'hollow', 'silver', 'pale', 'dusk', 'faint', 'drift', 'echo', 'frost', 'ash', 'wisp'];
const NOUNS = ['fox', 'owl', 'wolf', 'raven', 'moth', 'crow', 'lynx', 'hare', 'wren', 'stag', 'moon', 'comet', 'ember', 'reef', 'cave', 'veil'];

function randomRoomCode() {
  const a = ADJECTIVES[Math.floor(Math.random() * ADJECTIVES.length)];
  const n = NOUNS[Math.floor(Math.random() * NOUNS.length)];
  const suffix = crypto.randomUUID().replace(/-/g, '').slice(0, 4);
  return `${a}-${n}-${suffix}`;
}

// A room's reachability is only ever as real as the creator's open tab -
// this DO just remembers the mapping from a permanent code to whichever
// peer id that creator currently holds, plus the secret that proves
// who's allowed to touch it.
export class RoomRegistry {
  constructor(state) {
    this.state = state;
  }

  async fetch(request) {
    const url = new URL(request.url);
    const action = url.searchParams.get('action');

    if (action === 'create') {
      const { peerId } = await request.json();
      const existing = await this.state.storage.get('room');
      if (existing) {
        return json({ error: 'code_taken' }, 409);
      }
      const creatorToken = crypto.randomUUID();
      const now = Date.now();
      const room = { peerId, creatorToken, createdAt: now, updatedAt: now };
      await this.state.storage.put('room', room);
      return json({ creatorToken, createdAt: now });
    }

    if (action === 'register') {
      const { creatorToken, peerId } = await request.json();
      const room = await this.state.storage.get('room');
      if (!room || room.creatorToken !== creatorToken) {
        return json({ error: 'unauthorized' }, 403);
      }
      room.peerId = peerId;
      room.updatedAt = Date.now();
      await this.state.storage.put('room', room);
      return json({ ok: true });
    }

    if (action === 'resolve') {
      const room = await this.state.storage.get('room');
      if (!room) return json({ error: 'not_found' }, 404);
      const online = Date.now() - room.updatedAt < 45000;
      return json({ peerId: room.peerId, online, createdAt: room.createdAt });
    }

    if (action === 'delete') {
      const { creatorToken } = await request.json();
      const room = await this.state.storage.get('room');
      if (!room) return json({ ok: true });
      if (room.creatorToken !== creatorToken) {
        return json({ error: 'unauthorized' }, 403);
      }
      await this.state.storage.delete('room');
      return json({ ok: true });
    }

    return json({ error: 'unknown_action' }, 400);
  }
}

export class PeerSession {
  constructor(state) {
    this.state = state;
    this.sessions = new Map();
  }

  async fetch(request) {
    const upgrade = request.headers.get('Upgrade');
    if (upgrade === 'websocket') {
      const pair = new WebSocketPair();
      const [client, server] = Object.values(pair);

      const url = new URL(request.url);
      const id = url.searchParams.get('id');

      this.state.acceptWebSocket(server, [id]);

      server.send(JSON.stringify({ type: 'OPEN' }));

      return new Response(null, { status: 101, webSocket: client });
    }

    return new Response('PeerJS Server', { headers: corsHeaders });
  }

  async webSocketMessage(ws, message) {
    const data = JSON.parse(message);

    if (data.dst) {
      const sockets = this.state.getWebSockets();
      for (const socket of sockets) {
        const tags = this.state.getTags(socket);
        if (tags && tags[0] === data.dst) {
          socket.send(message);
          break;
        }
      }
    }
  }

  async webSocketClose(ws) {
    // Socket already closed, just cleanup
  }
}

async function handleRoomRequest(request, env, pathname) {
  const parts = pathname.split('/').filter(Boolean); // ['room', ':code?']

  // POST /room/create { peerId } -> { code, creatorToken }
  if (request.method === 'POST' && parts.length === 2 && parts[1] === 'create') {
    const body = await request.json();
    for (let attempt = 0; attempt < 5; attempt++) {
      const code = randomRoomCode();
      const id = env.ROOM_REGISTRY.idFromName(code);
      const stub = env.ROOM_REGISTRY.get(id);
      const res = await stub.fetch(new Request('https://do/?action=create', {
        method: 'POST',
        body: JSON.stringify({ peerId: body.peerId })
      }));
      if (res.status === 409) continue;
      const data = await res.json();
      return json({ code, ...data });
    }
    return json({ error: 'could_not_allocate_code' }, 500);
  }

  if (parts.length < 2) return json({ error: 'not_found' }, 404);
  const code = parts[1];
  const id = env.ROOM_REGISTRY.idFromName(code);
  const stub = env.ROOM_REGISTRY.get(id);

  // POST /room/:code/register { creatorToken, peerId }
  if (request.method === 'POST' && parts.length === 3 && parts[2] === 'register') {
    const body = await request.json();
    const res = await stub.fetch(new Request('https://do/?action=register', {
      method: 'POST',
      body: JSON.stringify(body)
    }));
    const data = await res.json();
    return json(data, res.status);
  }

  // GET /room/:code -> resolve
  if (request.method === 'GET' && parts.length === 2) {
    const res = await stub.fetch(new Request('https://do/?action=resolve'));
    const data = await res.json();
    return json(data, res.status);
  }

  // DELETE /room/:code { creatorToken }
  if (request.method === 'DELETE' && parts.length === 2) {
    const body = await request.json();
    const res = await stub.fetch(new Request('https://do/?action=delete', {
      method: 'POST',
      body: JSON.stringify(body)
    }));
    const data = await res.json();
    return json(data, res.status);
  }

  return json({ error: 'not_found' }, 404);
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    console.log('[WORKER] Request:', request.method, url.pathname);

    if (request.method === 'OPTIONS') {
      return new Response(null, { headers: corsHeaders });
    }

    if (url.pathname.startsWith('/room')) {
      return handleRoomRequest(request, env, url.pathname);
    }

    if (url.pathname === '/peerjs/id' || url.pathname === '/peerjs/peerjs/id') {
      return new Response(crypto.randomUUID(), {
        headers: { ...corsHeaders, 'Content-Type': 'text/plain' }
      });
    }

    if (request.headers.get('Upgrade') === 'websocket') {
      const id = env.PEER_SESSION.idFromName('global');
      const stub = env.PEER_SESSION.get(id);
      return stub.fetch(request);
    }

    return new Response('PeerJS Server', { headers: corsHeaders });
  }
};
