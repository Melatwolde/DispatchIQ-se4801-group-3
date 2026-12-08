'use client';
import React, { useEffect, useState } from 'react';
import dynamic from 'next/dynamic';
import { Phone, User, Hash } from 'lucide-react';

const MapComponent = dynamic(() => import('@/components/MapComponent'), { ssr: false });

type Tracking = {
  deliveryStatus: string;
  assignmentStatus: string | null;
  pickupAddress: string;
  dropoffAddress: string;
  pickupLat: number | null;
  pickupLng: number | null;
  dropoffLat: number | null;
  dropoffLng: number | null;
  driverName: string | null;
  driverPhone: string | null;
  vehiclePlate: string | null;
  driverLat: number | null;
  driverLng: number | null;
  driverLocationUpdatedAt: string | null;
};

const ago = (iso: string | null) => {
  if (!iso) return 'no location yet';
  const s = Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 1000));
  return s < 60 ? `${s}s ago` : `${Math.round(s / 60)} min ago`;
};

export default function TrackingPanel({ deliveryId }: { deliveryId: string }) {
  const [t, setT] = useState<Tracking | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [, setTick] = useState(0); // re-render so "updated Xs ago" stays current

  useEffect(() => {
    let alive = true;
    const load = async () => {
    try {
      const res = await fetch(`/api/v1/tracking/deliveries/${deliveryId}`, { credentials: 'include' });
      if (!res.ok) {
        const body = await res.json().catch(() => ({}));
        throw new Error(body.message || `HTTP ${res.status}`);
      }
      const data = await res.json();
      if (alive) { setT(data); setError(null); }
    } catch (e: any) {
      if (alive) setError(e.message);
    }
  };
    load();
    const poll = setInterval(load, 5000);
    const tick = setInterval(() => setTick((n) => n + 1), 1000);
    return () => { alive = false; clearInterval(poll); clearInterval(tick); };
  }, [deliveryId]);

  if (error && !t) return <div style={box}>Could not load tracking ({error})</div>;
  if (!t) return <div style={box}>Loading…</div>;

  if (!t.assignmentStatus) {
    return (
      <div style={box}>
        <h3 style={{ margin: 0, fontSize: 18 }}>Your delivery</h3>
        <p style={{ color: '#9ca3af', marginBottom: 0 }}>
          Waiting for a driver to be assigned. Status: <b style={{ color: '#f9fafb' }}>{t.deliveryStatus}</b>
        </p>
      </div>
    );
  }

  return (
    <div style={{ ...box, display: 'grid', gap: 16 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', paddingRight: 40 }}>
        <h3 style={{ margin: 0, fontSize: 18 }}>Your delivery</h3>
        <span style={{ background: '#1d4ed8', padding: '4px 12px', borderRadius: 999, fontWeight: 600, fontSize: 13 }}>
          {t.assignmentStatus}
        </span>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit,minmax(180px,1fr))', gap: 12 }}>
        <Info icon={<User size={16} />} label="Driver" value={t.driverName ?? '—'} />
        <Info icon={<Hash size={16} />} label="Plate" value={t.vehiclePlate ?? '—'} />
        <Info
          icon={<Phone size={16} />}
          label="Phone"
          value={
            t.driverPhone
              ? <a href={`tel:${t.driverPhone}`} style={{ color: '#60a5fa' }}>{t.driverPhone}</a>
              : '—'
          }
        />
      </div>

      <div style={{ fontSize: 14, color: '#9ca3af', display: 'grid', gap: 4 }}>
        <div>📍 {t.pickupAddress}</div>
        <div>🏁 {t.dropoffAddress}</div>
      </div>

      <div style={{ height: 320, borderRadius: 12, overflow: 'hidden' }}>
        <MapComponent
          pickupLat={t.pickupLat ?? 0}
          pickupLng={t.pickupLng ?? 0}
          pickupAddress={t.pickupAddress}
          dropoffLat={t.dropoffLat ?? 0}
          dropoffLng={t.dropoffLng ?? 0}
          dropoffAddress={t.dropoffAddress}
          routeMetrics={null}
          driverLat={t.driverLat}
          driverLng={t.driverLng}
        />
      </div>

      <div style={{ fontSize: 12, color: '#9ca3af' }}>
        {t.driverLat != null
          ? `Driver location updated ${ago(t.driverLocationUpdatedAt)}`
          : 'Driver location not available yet'}
      </div>
    </div>
  );
}

const box: React.CSSProperties = { padding: 20, background: '#111827', borderRadius: 16, color: '#f9fafb' };

function Info({ icon, label, value }: { icon: React.ReactNode; label: string; value: React.ReactNode }) {
  return (
    <div style={{ background: '#1f2937', borderRadius: 12, padding: 12 }}>
      <div style={{ display: 'flex', gap: 6, alignItems: 'center', color: '#9ca3af', fontSize: 12 }}>
        {icon}{label}
      </div>
      <div style={{ fontWeight: 600, marginTop: 4 }}>{value}</div>
    </div>
  );
}