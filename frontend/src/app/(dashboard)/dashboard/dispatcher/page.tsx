'use client';

import React, { useCallback, useEffect, useState } from 'react';
import { MapPin, Power } from 'lucide-react';
import AssignmentCard, { DriverAssignment } from '@/components/tracking/AssignmentCard';

type Toast = { id: string; type: 'success' | 'error'; message: string };

const readError = async (res: Response) => {
  const e = await res.json().catch(() => ({}));
  return e.message || e.error || `HTTP ${res.status}`;
};

const getAuthHeaders = (): HeadersInit => {
  if (typeof window === 'undefined') return {};
  const token =
    localStorage.getItem('accessToken') ||
    sessionStorage.getItem('accessToken') ||
    localStorage.getItem('token');
  return token ? { Authorization: `Bearer ${token}` } : {};
};

const getBrowserPosition = (): Promise<GeolocationPosition> =>
  new Promise((resolve, reject) => {
    if (!navigator.geolocation) return reject(new Error('Geolocation not supported'));
    navigator.geolocation.getCurrentPosition(resolve, reject, {
      enableHighAccuracy: true,
      timeout: 10000,
      maximumAge: 0,
    });
  });

export default function DriverDashboard() {
  const [items, setItems] = useState<DriverAssignment[]>([]);
  const [loading, setLoading] = useState(true);
  const [online, setOnline] = useState(false);
  const [locationOk, setLocationOk] = useState<boolean | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [toasts, setToasts] = useState<Toast[]>([]);

  const toast = useCallback((type: 'success' | 'error', message: string) => {
    const id = crypto.randomUUID();
    setToasts((prev) => [...prev, { id, type, message }]);
    setTimeout(() => setToasts((prev) => prev.filter((t) => t.id !== id)), 4500);
  }, []);

  /* ---------- data ---------- */
  const load = useCallback(async (showSpinner = false) => {
    if (showSpinner) setLoading(true);
    try {
      const res = await fetch('/api/v1/driver/me/assignments', { credentials: 'include', headers: getAuthHeaders() });
      if (!res.ok) console.error('assignments failed', res.status, await res.text());
      setItems(res.ok ? await res.json() : []);
    } catch {
      setItems([]);
    } finally {
      if (showSpinner) setLoading(false);
    }
  }, []);

  /* ---------- location / online ---------- */
  // Returns an error message, or null on success
  const sendLocation = useCallback(async (): Promise<string | null> => {
    try {
      const pos = await getBrowserPosition(); // triggers the browser permission prompt
      const res = await fetch('/api/v1/drivers/me/location', {
        method: 'PUT',
        credentials: 'include',
        headers: {
          'Content-Type': 'application/json',
          ...getAuthHeaders(),
        },
        body: JSON.stringify({
          lat: pos.coords.latitude,
          lng: pos.coords.longitude,
          source: 'GPS', // must match a LocationSource value (not MANUAL)
        }),
      });
      if (!res.ok) {
        setLocationOk(false);
        return `Location update failed: ${await readError(res)}`;
      }
      setLocationOk(true);
      return null;
    } catch {
      setLocationOk(false);
      return 'Location permission denied or unavailable. Allow location in your browser.';
    }
  }, []);

  const goOnline = useCallback(async () => {
    const err = await sendLocation();
    if (err) { toast('error', err); return; }
    const res = await fetch('/api/v1/drivers/me/online', {
      method: 'POST',
      credentials: 'include',
      headers: getAuthHeaders(),
    });
    if (!res.ok) { toast('error', `Could not go online: ${await readError(res)}`); return; }
    setOnline(true);
    toast('success', 'You are online');
  }, [sendLocation, toast]);

  const goOffline = useCallback(async () => {
    const res = await fetch('/api/v1/drivers/me/offline', {
      method: 'POST',
      credentials: 'include',
      headers: getAuthHeaders(),
    });
    if (!res.ok) { toast('error', `Could not go offline: ${await readError(res)}`); return; }
    setOnline(false);
    toast('success', 'You are offline');
  }, [toast]);

  /* ---------- effects ---------- */
  useEffect(() => {
    load(true);
    goOnline();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // keep the assignment list fresh so new requests appear
  useEffect(() => {
    const id = setInterval(() => load(false), 10_000);
    return () => clearInterval(id);
  }, [load]);

  // refresh location every 30s while online (backend treats > 2 min as stale)
  useEffect(() => {
    if (!online) return;
    const id = setInterval(() => { sendLocation(); }, 30_000);
    return () => clearInterval(id);
  }, [online, sendLocation]);

  /* ---------- accept / reject ---------- */
  const handleAction = async (assignmentId: string, action: 'accept' | 'reject') => {
    if (busyId) return;
    setBusyId(assignmentId);
    try {
      if (action === 'accept') {
        const err = await sendLocation(); // fresh location right before the backend checks it
        if (err) toast('error', `${err} Trying anyway…`);
      }
      const res = await fetch(`/api/v1/assignments/${assignmentId}/${action}`, {
        method: 'POST',
        credentials: 'include',
        headers: getAuthHeaders(),
      });
      if (res.ok) {
        toast('success', action === 'accept' ? 'Assignment accepted' : 'Assignment rejected');
        await load(false);
      } else {
        toast('error', `Could not ${action}: ${await readError(res)}`);
      }
    } catch {
      toast('error', 'Network error. Please try again.');
    } finally {
      setBusyId(null);
    }
  };

  /* ---------- derived ---------- */
  const requests = items.filter((i) => i.status === 'ASSIGNED');
  const active = items.filter((i) => i.status !== 'ASSIGNED');

  return (
    <div style={{ padding: 16 }}>
      {/* toasts */}
      <div style={{ position: 'fixed', top: 16, right: 16, zIndex: 3000, display: 'flex', flexDirection: 'column', gap: 8 }}>
        {toasts.map((t) => (
          <div
            key={t.id}
            style={{
              background: t.type === 'success' ? '#16a34a' : '#dc2626', color: '#fff',
              padding: '10px 16px', borderRadius: 8, fontWeight: 600, maxWidth: 420,
              boxShadow: '0 4px 12px rgba(0,0,0,0.3)',
            }}
          >
            {t.message}
          </div>
        ))}
      </div>

      {/* header */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 12, marginBottom: 24 }}>
        <div>
          <h2 style={{ fontSize: 20, fontWeight: 700, margin: 0 }}>My Assignments</h2>
          <p style={{ color: '#9ca3af', fontSize: 14, margin: '4px 0 0' }}>
            Review new requests and manage your active jobs.
          </p>
        </div>

        <div style={{ display: 'flex', gap: 10, alignItems: 'center' }}>
          <span
            style={{
              display: 'flex', alignItems: 'center', gap: 6, fontSize: 13, fontWeight: 600,
              padding: '6px 12px', borderRadius: 999, background: '#1f2937',
              color: locationOk === null ? '#9ca3af' : locationOk ? '#4ade80' : '#f87171',
            }}
          >
            <MapPin size={14} />
            {locationOk === null ? 'Location: checking' : locationOk ? 'Location on' : 'Location off'}
          </span>

          <button
            onClick={online ? goOffline : goOnline}
            style={{
              display: 'flex', alignItems: 'center', gap: 6, border: 'none', borderRadius: 8,
              padding: '8px 16px', color: '#fff', fontWeight: 600, cursor: 'pointer',
              background: online ? '#16a34a' : '#4b5563',
            }}
          >
            <Power size={16} />
            {online ? 'Online' : 'Offline'}
          </button>
        </div>
      </div>

      {loading ? (
        <div style={panel}>Loading your assignments…</div>
      ) : items.length === 0 ? (
        <div style={panel}>No assignments right now. New requests will appear here automatically.</div>
      ) : (
        <>
          {requests.length > 0 && (
            <Section title={`New requests (${requests.length})`}>
              {requests.map((a) => (
                <AssignmentCard
                  key={a.assignmentId}
                  a={a}
                  busy={busyId === a.assignmentId}
                  onAccept={(id) => handleAction(id, 'accept')}
                  onReject={(id) => handleAction(id, 'reject')}
                />
              ))}
            </Section>
          )}

          {active.length > 0 && (
            <Section title={`Active jobs (${active.length})`}>
              {active.map((a) => (
                <AssignmentCard
                  key={a.assignmentId}
                  a={a}
                  onAccept={() => {}}
                  onReject={() => {}}
                />
              ))}
            </Section>
          )}
        </>
      )}
    </div>
  );
}

const panel: React.CSSProperties = {
  padding: 24, background: '#111827', borderRadius: 16, color: '#f9fafb',
};

function Section({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <div style={{ marginBottom: 32 }}>
      <h3 style={{ fontSize: 16, fontWeight: 600, marginBottom: 12 }}>{title}</h3>
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill,minmax(340px,1fr))', gap: 16 }}>
        {children}
      </div>
    </div>
  );
} 