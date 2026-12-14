/**
 * GhostChat Pages deployment:
 * Signaling is provided by the public PeerJS server. No custom signaling
 * Worker URL or Durable Object binding is required.
 */
export interface ServerConfig {
  host: string;
  port: number;
  path: string;
  secure: boolean;
}

const PRIMARY_SERVER: ServerConfig = {
  host: '0.peerjs.com',
  port: 443,
  path: '/',
  secure: true
};

export async function getServerConfig(customConfig?: ServerConfig): Promise<{ config: ServerConfig; isUsingFallback: boolean }> {
  return { config: customConfig || PRIMARY_SERVER, isUsingFallback: false };
}

export function isUsingFallback(): boolean { return false; }
export function getPrimaryServer(): ServerConfig { return PRIMARY_SERVER; }
export function getFallbackServer(): ServerConfig { return PRIMARY_SERVER; }
