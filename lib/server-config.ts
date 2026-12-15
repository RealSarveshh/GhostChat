/**
 * Pages serves the frontend and proxies /api/* to the Cloudflare room Worker.
 * Relative URLs keep the backend same-origin; no frontend URL needs manual setup.
 */
export interface ServerConfig {
  host: string;
  port: number;
  path: string;
  secure: boolean;
}

const PRIMARY_SERVER: ServerConfig = {
  host: "0.peerjs.com",
  port: 443,
  path: "/",
  secure: true,
};

export function getWorkerBaseUrl(): string {
  return "/api";
}

export async function getServerConfig(customConfig?: ServerConfig): Promise<{ config: ServerConfig; isUsingFallback: boolean }> {
  return { config: customConfig || PRIMARY_SERVER, isUsingFallback: false };
}

export function isUsingFallback(): boolean { return false; }
export function getPrimaryServer(): ServerConfig { return PRIMARY_SERVER; }
export function getFallbackServer(): ServerConfig { return PRIMARY_SERVER; }
