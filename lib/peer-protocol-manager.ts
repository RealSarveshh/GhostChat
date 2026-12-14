import * as PeerJSProtocol from './peer-peerjs';

type Protocol = 'peerjs';
let currentProtocol: Protocol | null = null;

/**
 * Cloudflare Pages hosts the static app. Peer discovery/signaling is handled
 * by the public PeerJS service; no custom signaling Worker is needed.
 */
export async function initPeer(
  onMessage: (peerId: string, data: string) => void,
  onConnect: (remotePeerId?: string) => void,
  onDisconnect?: (reason?: string) => void,
  _onFallback?: () => void
): Promise<string | null> {
  const id = await PeerJSProtocol.initPeerJS(onMessage, onConnect, onDisconnect);
  currentProtocol = 'peerjs';
  return id;
}

export function connectToPeer(
  remotePeerId: string,
  onMessage: (peerId: string, data: string) => void,
  onConnect: (remotePeerId?: string) => void,
  onDisconnect?: (reason?: string) => void
) {
  if (!currentProtocol) throw new Error('No protocol initialized');
  PeerJSProtocol.connectPeerJS(remotePeerId, onMessage, onConnect, onDisconnect);
}

export function sendToAll(data: string) {
  if (currentProtocol) PeerJSProtocol.sendPeerJS(data);
}

export function destroy() {
  PeerJSProtocol.destroyPeerJS();
  currentProtocol = null;
}

export function getCurrentProtocol(): Protocol | null {
  return currentProtocol;
}
