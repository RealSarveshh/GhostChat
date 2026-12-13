import { getWorkerBaseUrl } from "./server-config";

/**
 * A permanent room is a human-readable code (e.g. "amber-fox-9c1a") that
 * always resolves to whichever peer id its creator currently holds. The
 * code itself never expires. Only the browser holding the matching
 * `creatorToken` (saved locally, never shared) can delete it.
 */

export interface OwnedRoom {
  code: string;
  creatorToken: string;
  createdAt: number;
}

export interface ResolvedRoom {
  peerId: string;
  online: boolean;
  createdAt: number;
}

const STORAGE_KEY = "ghostchat-owned-rooms";

function readOwnedRooms(): OwnedRoom[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    return raw ? JSON.parse(raw) : [];
  } catch {
    return [];
  }
}

function writeOwnedRooms(rooms: OwnedRoom[]) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(rooms));
}

export function getOwnedRooms(): OwnedRoom[] {
  return readOwnedRooms();
}

/** The most recently created room this browser still owns, if any. */
export function getMostRecentOwnedRoom(): OwnedRoom | null {
  const rooms = readOwnedRooms();
  if (rooms.length === 0) return null;
  return rooms.reduce((latest, r) => (r.createdAt > latest.createdAt ? r : latest));
}

function saveOwnedRoom(room: OwnedRoom) {
  const rooms = readOwnedRooms().filter((r) => r.code !== room.code);
  rooms.push(room);
  writeOwnedRooms(rooms);
}

function forgetOwnedRoom(code: string) {
  writeOwnedRooms(readOwnedRooms().filter((r) => r.code !== code));
}

async function apiFetch(path: string, init?: RequestInit): Promise<Response> {
  const base = getWorkerBaseUrl();
  return fetch(`${base}${path}`, {
    ...init,
    headers: { "Content-Type": "application/json", ...(init?.headers || {}) },
    signal: AbortSignal.timeout(8000),
  });
}

export async function createPermanentRoom(peerId: string): Promise<OwnedRoom | null> {
  try {
    const res = await apiFetch("/room/create", {
      method: "POST",
      body: JSON.stringify({ peerId }),
    });
    if (!res.ok) return null;
    const data = await res.json();
    const room: OwnedRoom = {
      code: data.code,
      creatorToken: data.creatorToken,
      createdAt: data.createdAt,
    };
    saveOwnedRoom(room);
    return room;
  } catch (err) {
    console.error("[ROOM] create failed:", err);
    return null;
  }
}

/** Re-point a permanent code at the creator's current live peer id. */
export async function registerRoomPeer(
  code: string,
  creatorToken: string,
  peerId: string
): Promise<boolean> {
  try {
    const res = await apiFetch(`/room/${code}/register`, {
      method: "POST",
      body: JSON.stringify({ creatorToken, peerId }),
    });
    return res.ok;
  } catch (err) {
    console.error("[ROOM] register failed:", err);
    return false;
  }
}

export async function resolveRoom(code: string): Promise<ResolvedRoom | null> {
  try {
    const res = await apiFetch(`/room/${code}`);
    if (!res.ok) return null;
    return await res.json();
  } catch (err) {
    console.error("[ROOM] resolve failed:", err);
    return null;
  }
}

export async function deletePermanentRoom(
  code: string,
  creatorToken: string
): Promise<boolean> {
  try {
    const res = await apiFetch(`/room/${code}`, {
      method: "DELETE",
      body: JSON.stringify({ creatorToken }),
    });
    if (res.ok) forgetOwnedRoom(code);
    return res.ok;
  } catch (err) {
    console.error("[ROOM] delete failed:", err);
    return false;
  }
}

/** Matches the "adjective-noun-hex4" codes the worker generates. */
export function looksLikeRoomCode(value: string): boolean {
  return /^[a-z]+-[a-z]+-[a-f0-9]{4}$/i.test(value.trim());
}
