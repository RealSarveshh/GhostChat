"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { decodeInviteLink } from "@/lib/link-encoder";

export default function Home() {
  const router = useRouter();
  const [invite, setInvite] = useState("");
  const [error, setError] = useState("");

  function openInvite() {
    const target = decodeInviteLink(invite.trim());
    if (!target) { setError("That invite code doesn't look valid. Check it and try again."); return; }
    window.location.href = target;
  }

  return (
    <main className="landing">
      <nav className="topbar">
        <a className="brand" href="/" aria-label="GhostChat home">
          <span className="brand-mark">g</span><span>ghostchat<span className="brand-dot">.</span></span>
        </a>
        <span className="privacy-pill"><i /> Private by design</span>
      </nav>

      <section className="hero">
        <div className="eyebrow"><span className="eyebrow-line" /> PEER TO PEER · NO ACCOUNT NEEDED</div>
        <h1>Talk freely.<br/><span>Leave no trace.</span></h1>
        <p className="hero-copy">A quiet space for private conversations. Connect directly, share messages and files, and keep control of your data.</p>
        <div className="hero-actions">
          <button className="primary-cta" onClick={() => router.push("/chat")}>
            Start a private chat <span aria-hidden>↗</span>
          </button>
          <a className="secondary-cta" href="#join">I have an invite <span aria-hidden>↓</span></a>
        </div>
        <div className="trust-row">
          <span><b>01</b> No sign-up</span><span><b>02</b> Direct connection</span><span><b>03</b> No chat history stored</span>
        </div>
      </section>

      <section className="join-card" id="join">
        <div className="join-icon">↳</div>
        <div className="join-content">
          <div className="join-title">Joining a conversation?</div>
          <p>Paste the invite code you received to connect.</p>
          <div className="invite-form">
            <label className="sr-only" htmlFor="invite-code">Invite code</label>
            <input id="invite-code" value={invite} onChange={e => {setInvite(e.target.value); setError("");}} onKeyDown={e => e.key === "Enter" && openInvite()} placeholder="Paste invite code here…" autoComplete="off" />
            <button onClick={openInvite} disabled={!invite.trim()}>Join chat <span>→</span></button>
          </div>
          {error && <p className="form-error" role="alert">{error}</p>}
        </div>
      </section>

      <section className="feature-grid" aria-label="How GhostChat works">
        <article className="feature"><span className="feature-number">01 / CONNECTION</span><div className="feature-icon">⌁</div><h2>Direct, not central</h2><p>Your devices connect peer-to-peer using WebRTC. Signaling helps them find each other; messages and files travel over the direct connection when possible.</p></article>
        <article className="feature"><span className="feature-number">02 / CONTROL</span><div className="feature-icon">◷</div><h2>Here for a moment</h2><p>Conversations are designed to be temporary. Close the session and the in-page conversation is gone.</p></article>
        <article className="feature"><span className="feature-number">03 / SIMPLE</span><div className="feature-icon">⌘</div><h2>Works across screens</h2><p>A responsive interface for Android phones, tablets, laptops and desktop browsers.</p></article>
      </section>

      <footer className="footer"><a className="brand" href="/"><span className="brand-mark">g</span><span>ghostchat<span className="brand-dot">.</span></span></a><span>Private conversations, made simple.</span><a href="https://github.com/Teycir/GhostChat" target="_blank" rel="noreferrer">Open source ↗</a></footer>
    </main>
  );
}
