import SimplePeer from 'simple-peer';
import { getTURNServers } from './turn-config';
import { SignalChannel } from './signal-client';

let channel: SignalChannel | null = null;
let myId: string | null = null;
let peer: SimplePeer.Instance | null = null;
let remotePeerId: string | null = null;
let storedOnMessage: ((peerId: string, data: string) => void) | null = null;
let storedOnConnect: ((remotePeerId?: string) => void) | null = null;
let storedOnDisconnect: ((reason?: string) => void) | undefined = undefined;

function handleSignalMessage(msg: any) {
  if (msg.type === 'SIGNAL' && msg.signal) {
    if (!peer) {
      console.log('[SIMPLEPEER] Incoming connection from:', msg.src);
      remotePeerId = msg.src;
      peer = new SimplePeer({
        initiator: false,
        config: {
          iceServers: getTURNServers(),
          iceTransportPolicy: 'all'
        }
      });

      setupPeer(peer, storedOnMessage!, storedOnConnect!, storedOnDisconnect, msg.src);
    }

    peer.signal(msg.signal);
  }
}

export async function initSimplePeer(
  onMessage: (peerId: string, data: string) => void,
  onConnect: (remotePeerId?: string) => void,
  onDisconnect?: (reason?: string) => void
): Promise<string | null> {
  storedOnMessage = onMessage;
  storedOnConnect = onConnect;
  storedOnDisconnect = onDisconnect;

  if (peer) {
    peer.destroy();
    peer = null;
  }
  if (channel) {
    channel.close();
    channel = null;
  }

  myId = Math.random().toString(36).substr(2, 9);
  channel = new SignalChannel(myId, handleSignalMessage, () => {
    console.log('[SIMPLEPEER] Signaling channel closed');
    if (peer && peer.connected) return;
    if (!peer && storedOnDisconnect) storedOnDisconnect('peer-left');
  });
  await channel.start();
  console.log('[SIMPLEPEER] Signaling ready (Pages Functions), ID:', myId);
  return myId;
}

function setupPeer(
  p: SimplePeer.Instance,
  onMessage: (peerId: string, data: string) => void,
  onConnect: (remotePeerId?: string) => void,
  onDisconnect?: (reason?: string) => void,
  targetPeerId?: string
) {
  let disconnectCalled = false;
  const callDisconnect = (reason: string) => {
    if (!disconnectCalled && onDisconnect) {
      disconnectCalled = true;
      onDisconnect(reason);
    }
  };
  p.on('signal', (signal) => {
    const dst = targetPeerId || remotePeerId || 'unknown';
    const msg = { type: 'SIGNAL', src: myId, dst, signal };
    console.log('[SIMPLEPEER] Sending signal to:', dst);
    channel?.send(msg);
  });
  
  let iceRecoveryTimer: ReturnType<typeof setTimeout> | null = null;

  p.on('connect', () => {
    console.log('[SIMPLEPEER] P2P connected');
    onConnect(targetPeerId || remotePeerId || undefined);
    
    const pc = (p as any)._pc;
    if (pc) {
      pc.oniceconnectionstatechange = () => {
        const state = pc.iceConnectionState;
        console.log('[SIMPLEPEER] ICE state:', state);

        if (state === 'connected' || state === 'completed') {
          if (iceRecoveryTimer) {
            clearTimeout(iceRecoveryTimer);
            iceRecoveryTimer = null;
            console.log('[SIMPLEPEER] ICE recovered');
          }
        } else if (state === 'disconnected') {
          if (!iceRecoveryTimer) {
            iceRecoveryTimer = setTimeout(() => {
              if (pc.iceConnectionState === 'disconnected' || pc.iceConnectionState === 'failed') {
                console.log('[SIMPLEPEER] ICE did not recover, closing');
                callDisconnect('peer-left');
              }
              iceRecoveryTimer = null;
            }, 5000);
          }
        } else if (state === 'failed') {
          if (iceRecoveryTimer) {
            clearTimeout(iceRecoveryTimer);
            iceRecoveryTimer = null;
          }
          callDisconnect('peer-left');
        }
      };
    }
  });
  
  p.on('data', (data) => {
    onMessage('remote', data.toString());
  });
  
  p.on('close', () => {
    console.log('[SIMPLEPEER] P2P closed gracefully');
    callDisconnect('peer-left');
  });
  
  p.on('error', (err) => {
    console.error('[SIMPLEPEER] P2P error:', err);
    const errMsg = err?.message || err?.toString() || '';
    if (errMsg.includes('Ice connection failed')) {
      callDisconnect('peer-left');
    } else {
      callDisconnect('network-error');
    }
  });
}

export function connectSimplePeer(
  targetPeerId: string,
  onMessage: (peerId: string, data: string) => void,
  onConnect: (remotePeerId?: string) => void,
  onDisconnect?: (reason?: string) => void
) {
  console.log('[SIMPLEPEER] Connecting to:', targetPeerId);
  remotePeerId = targetPeerId;
  
  peer = new SimplePeer({
    initiator: true,
    config: { 
      iceServers: getTURNServers(),
      iceTransportPolicy: 'all'
    }
  });
  
  setupPeer(peer, onMessage, onConnect, onDisconnect, targetPeerId);
}

export function sendSimplePeer(data: string) {
  if (peer) {
    peer.send(data);
  }
}

export function destroySimplePeer() {
  peer?.destroy();
  channel?.close();
  peer = null;
  channel = null;
  myId = null;
  remotePeerId = null;
  storedOnMessage = null;
  storedOnConnect = null;
  storedOnDisconnect = undefined;
}
