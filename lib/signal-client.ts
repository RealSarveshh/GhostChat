// HTTP long-poll signaling against Cloudflare Pages Functions (/api/signal/*).
// Same origin as the site, so no separate worker/host config is needed.

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

export class SignalChannel {
  private closed = false;
  private after = 0;
  private ctrl: AbortController | null = null;
  private sendChain: Promise<unknown> = Promise.resolve();

  constructor(
    private id: string,
    private onMessage: (msg: any) => void,
    private onClose: () => void
  ) {}

  /** Verifies the backend is reachable, then starts the poll loop. */
  async start(): Promise<void> {
    const res = await fetch(`/api/signal/poll?id=${this.id}&after=0&wait=0`, {
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) throw new Error(`Signaling backend error ${res.status}`);
    this.handle(await res.json());
    void this.loop();
  }

  private handle(data: { last: number; messages: string[] }) {
    this.after = data.last ?? this.after;
    for (const raw of data.messages || []) {
      try {
        this.onMessage(JSON.parse(raw));
      } catch (e) {
        console.error("[SIGNAL] bad message", e);
      }
    }
  }

  private async loop() {
    let fails = 0;
    while (!this.closed) {
      try {
        this.ctrl = new AbortController();
        const res = await fetch(`/api/signal/poll?id=${this.id}&after=${this.after}&wait=15`, {
          signal: this.ctrl.signal,
        });
        if (!res.ok) throw new Error(`poll ${res.status}`);
        fails = 0;
        this.handle(await res.json());
      } catch (e) {
        if (this.closed) return;
        if (++fails >= 5) {
          this.closed = true;
          this.onClose();
          return;
        }
        await sleep(1000 * fails);
      }
    }
  }

  /** Sends are chained so trickle-ICE signals arrive in order. */
  send(msg: { dst: string; [k: string]: any }): Promise<void> {
    const job = this.sendChain.then(async () => {
      for (let attempt = 0; attempt < 3; attempt++) {
        try {
          const res = await fetch("/api/signal/send", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ dst: msg.dst, payload: JSON.stringify(msg) }),
          });
          if (res.ok) return;
        } catch {}
        await sleep(300 * (attempt + 1));
      }
      console.error("[SIGNAL] send failed for", msg.dst);
    });
    this.sendChain = job;
    return job;
  }

  close() {
    this.closed = true;
    this.ctrl?.abort();
  }
}
