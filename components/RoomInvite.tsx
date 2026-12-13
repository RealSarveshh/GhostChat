"use client";

import { useEffect, useRef, useState } from "react";
import { generateQRCode } from "@/lib/qr-code";
import { encodeInviteLink } from "@/lib/link-encoder";
import {
  createPermanentRoom,
  deletePermanentRoom,
  getMostRecentOwnedRoom,
  registerRoomPeer,
  type OwnedRoom,
} from "@/lib/permanent-room";

interface RoomInviteProps {
  peerId: string;
  inviteLink: string;
  connected: boolean;
}

type Tab = "permanent" | "quick";

export default function RoomInvite({ peerId, inviteLink, connected }: RoomInviteProps) {
  const [tab, setTab] = useState<Tab>("permanent");
  const [room, setRoom] = useState<OwnedRoom | null>(null);
  const [opening, setOpening] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const [copied, setCopied] = useState<string | null>(null);
  const [showQR, setShowQR] = useState(false);
  const [quickRevealed, setQuickRevealed] = useState(false);
  const [quickShowQR, setQuickShowQR] = useState(false);

  const heartbeat = useRef<ReturnType<typeof setInterval> | null>(null);

  useEffect(() => {
    const existing = getMostRecentOwnedRoom();
    if (existing) setRoom(existing);
  }, []);

  useEffect(() => {
    if (!room || !peerId) return;
    registerRoomPeer(room.code, room.creatorToken, peerId);
    heartbeat.current = setInterval(() => {
      registerRoomPeer(room.code, room.creatorToken, peerId);
    }, 20000);
    return () => {
      if (heartbeat.current) clearInterval(heartbeat.current);
    };
  }, [room, peerId]);

  if (connected) return null;

  const roomLink = room && typeof window !== "undefined" ? `${window.location.origin}/chat?room=${room.code}` : "";

  const copy = async (text: string, key: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(key);
      setTimeout(() => setCopied((k) => (k === key ? null : k)), 1600);
    } catch (err) {
      console.error("Clipboard failed:", err);
    }
  };

  const openRoom = async () => {
    if (!peerId) return;
    setOpening(true);
    const created = await createPermanentRoom(peerId);
    setOpening(false);
    if (created) setRoom(created);
  };

  const confirmDelete = async () => {
    if (!room) return;
    setDeleting(true);
    const ok = await deletePermanentRoom(room.code, room.creatorToken);
    setDeleting(false);
    setConfirmingDelete(false);
    if (ok) setRoom(null);
  };

  return (
    <div className="room-invite">
      <div className="room-invite-tabs" role="tablist">
        <button
          type="button"
          role="tab"
          aria-selected={tab === "permanent"}
          className={`room-tab ${tab === "permanent" ? "room-tab-active" : ""}`}
          onClick={() => setTab("permanent")}
        >
          Permanent room
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === "quick"}
          className={`room-tab ${tab === "quick" ? "room-tab-active" : ""}`}
          onClick={() => setTab("quick")}
        >
          One-time link
        </button>
      </div>

      {tab === "permanent" ? (
        room ? (
          <div className="room-card">
            <div className="room-status">
              <span className="room-status-dot" />
              Online now — reachable at this code
            </div>
            <button type="button" className="room-code" onClick={() => copy(room.code, "code")} title="Copy code">
              {copied === "code" ? "Copied" : room.code}
            </button>
            <div className="room-actions">
              <button type="button" className="room-btn" onClick={() => copy(roomLink, "link")}>
                {copied === "link" ? "Link copied" : "Copy link"}
              </button>
              <button type="button" className="room-btn" onClick={() => setShowQR((v) => !v)}>
                {showQR ? "Hide QR" : "Show QR"}
              </button>
            </div>
            {showQR && (
              <div className="room-qr">
                <img src={generateQRCode(roomLink)} alt="Scan to join this room" width={160} height={160} />
              </div>
            )}
            <p className="room-hint">
              Share this once. It keeps working whenever you reopen GhostChat and come back online.
            </p>
            {confirmingDelete ? (
              <div className="room-delete-confirm">
                <span>Delete this room for good?</span>
                <button type="button" className="room-link-btn room-danger" onClick={confirmDelete} disabled={deleting}>
                  {deleting ? "Deleting…" : "Yes, delete it"}
                </button>
                <button type="button" className="room-link-btn" onClick={() => setConfirmingDelete(false)}>
                  Cancel
                </button>
              </div>
            ) : (
              <button type="button" className="room-link-btn room-danger" onClick={() => setConfirmingDelete(true)}>
                Delete this room
              </button>
            )}
          </div>
        ) : (
          <div className="room-card room-card-empty">
            <button type="button" className="room-open-btn" onClick={openRoom} disabled={!peerId || opening}>
              {opening ? "Opening…" : peerId ? "Open a permanent room" : "Preparing…"}
            </button>
            <p className="room-hint">
              Get one code you can reuse forever. Only this browser holds the key to close it later.
            </p>
          </div>
        )
      ) : (
        <div className="room-card room-card-empty">
          {!quickRevealed ? (
            <button
              type="button"
              className="room-open-btn room-open-btn-secondary"
              disabled={!peerId}
              onClick={() => setQuickRevealed(true)}
            >
              {peerId ? "Get a one-time link" : "Preparing…"}
            </button>
          ) : (
            <>
              <button
                type="button"
                className="room-code room-code-quick"
                onClick={() => copy(encodeInviteLink(inviteLink), "quick")}
                title="Copy link"
              >
                {copied === "quick" ? "Copied" : encodeInviteLink(inviteLink)}
              </button>
              <div className="room-actions">
                <button type="button" className="room-btn" onClick={() => setQuickShowQR((v) => !v)}>
                  {quickShowQR ? "Hide QR" : "Show QR"}
                </button>
              </div>
              {quickShowQR && (
                <div className="room-qr">
                  <img src={generateQRCode(inviteLink)} alt="Scan to join" width={160} height={160} />
                </div>
              )}
              <p className="room-hint room-hint-warn">This link stops working the moment you close this tab.</p>
            </>
          )}
        </div>
      )}
    </div>
  );
}
