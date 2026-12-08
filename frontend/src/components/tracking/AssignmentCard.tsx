'use client';
import React from 'react';
import { MapPin, Flag, Phone, User, Clock, Navigation, StickyNote } from 'lucide-react';

export type DriverAssignment = {
  assignmentId: string;
  deliveryId: string;
  status: string;
  priority: number;
  pickupAddress: string;
  dropoffAddress: string;
  pickupLat: number;
  pickupLng: number;
  dropoffLat: number;
  dropoffLng: number;
  customerName: string | null;
  customerPhone: string | null;
  specialInstructions: string | null;
  notes: string | null;
  requestedPickupTime: string | null;
  deadline: string | null;
};

const fmt = (iso: string | null) => (iso ? new Date(iso).toLocaleString() : '—');
const priorityLabel = (p: number) => (p >= 3 ? 'HIGH' : p === 2 ? 'MEDIUM' : 'LOW');
const priorityColor = (p: number) => (p >= 3 ? '#dc2626' : p === 2 ? '#d97706' : '#16a34a');
const navUrl = (lat: number, lng: number) =>
  `https://www.google.com/maps/dir/?api=1&destination=${lat},${lng}`;

export default function AssignmentCard({
  a, onAccept, onReject, busy = false,
}: {
  a: DriverAssignment;
  onAccept: (id: string) => void;
  onReject: (id: string) => void;
  busy?: boolean;
}) {
  const note = [a.specialInstructions, a.notes].filter(Boolean).join(' · ');

  return (
    <div style={{
      background: '#111827', border: '1px solid #1f2937', borderRadius: 16,
      padding: 20, color: '#f9fafb', display: 'grid', gap: 14,
    }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', paddingRight: 36 }}>
        <div style={{ fontWeight: 700 }}>#{a.assignmentId.slice(0, 8)}</div>
        <div style={{ display: 'flex', gap: 8 }}>
          <span style={{ background: priorityColor(a.priority), padding: '3px 10px', borderRadius: 999, fontSize: 12, fontWeight: 700 }}>
            {priorityLabel(a.priority)}
          </span>
          <span style={{ background: '#1d4ed8', padding: '3px 10px', borderRadius: 999, fontSize: 12, fontWeight: 700 }}>
            {a.status}
          </span>
        </div>
      </div>

      <div style={{ display: 'grid', gap: 10 }}>
        <Row icon={<MapPin size={16} color="#3b82f6" />} label="Pickup" text={a.pickupAddress} href={navUrl(a.pickupLat, a.pickupLng)} />
        <Row icon={<Flag size={16} color="#ef4444" />} label="Drop-off" text={a.dropoffAddress} href={navUrl(a.dropoffLat, a.dropoffLng)} />
      </div>

      <div style={{ background: '#1f2937', borderRadius: 12, padding: 12, display: 'grid', gap: 8 }}>
        <div style={{ color: '#9ca3af', fontSize: 12, letterSpacing: '0.05em' }}>CUSTOMER</div>
        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          <User size={16} /> {a.customerName ?? 'Unknown'}
        </div>
        {a.customerPhone && (
          <a href={`tel:${a.customerPhone}`} style={{ display: 'flex', alignItems: 'center', gap: 8, color: '#60a5fa' }}>
            <Phone size={16} /> {a.customerPhone}
          </a>
        )}
        {note && (
          <div style={{ display: 'flex', gap: 8, fontSize: 14, color: '#d1d5db' }}>
            <StickyNote size={16} style={{ flexShrink: 0, marginTop: 2 }} />
            <span>{note}</span>
          </div>
        )}
      </div>

      <div style={{ display: 'flex', gap: 16, fontSize: 13, color: '#9ca3af', flexWrap: 'wrap' }}>
        <span style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
          <Clock size={14} /> Pickup: {fmt(a.requestedPickupTime)}
        </span>
        <span>Deadline: {fmt(a.deadline)}</span>
      </div>

      <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
        {a.status === 'ASSIGNED' && (
          <>
            <button disabled={busy} onClick={() => onAccept(a.assignmentId)} style={btn('#16a34a', busy)}>
              {busy ? 'Working…' : 'Accept'}
            </button>
            <button disabled={busy} onClick={() => onReject(a.assignmentId)} style={btn('#dc2626', busy)}>
              Reject
            </button>
          </>
        )}
        <a
          href={navUrl(a.status === 'IN_TRANSIT' ? a.dropoffLat : a.pickupLat, a.status === 'IN_TRANSIT' ? a.dropoffLng : a.pickupLng)}
          target="_blank"
          rel="noreferrer"
          style={{ ...btn('#374151', false), textDecoration: 'none', display: 'flex', alignItems: 'center', gap: 6 }}
        >
          <Navigation size={14} /> Navigate
        </a>
      </div>
    </div>
  );
}

const btn = (bg: string, disabled: boolean): React.CSSProperties => ({
  background: bg, border: 'none', borderRadius: 8, padding: '8px 16px', color: '#fff',
  fontWeight: 600, cursor: disabled ? 'not-allowed' : 'pointer', opacity: disabled ? 0.6 : 1,
});

function Row({ icon, label, text, href }: { icon: React.ReactNode; label: string; text: string; href: string }) {
  return (
    <div style={{ display: 'flex', gap: 10, alignItems: 'flex-start' }}>
      <span style={{ marginTop: 2 }}>{icon}</span>
      <div>
        <div style={{ color: '#9ca3af', fontSize: 12 }}>{label}</div>
        <a href={href} target="_blank" rel="noreferrer" style={{ color: '#f9fafb' }}>{text || '—'}</a>
      </div>
    </div>
  );
}