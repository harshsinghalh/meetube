import React, { useEffect, useState } from 'react';
import { Bell } from 'lucide-react';
import { api } from '../api/client';
import { useApp } from '../state/appStore';
import type { NotificationItem } from '../types';

export const NotificationsPage: React.FC = () => {
  const { navigate } = useApp();
  const [items, setItems] = useState<NotificationItem[]>([]);

  useEffect(() => {
    api.listNotifications().then(setItems).catch(() => setItems([]));
  }, []);

  return (
    <div className="content-max">
      <div className="glass" style={{ padding: 20, borderRadius: 22 }}>
        <h2 style={{ margin: '0 0 14px', fontSize: 18, display: 'flex', alignItems: 'center', gap: 8 }}>
          <Bell size={18} /> Inbox &amp; Missed Uploads
        </h2>
        {items.length === 0 ? (
          <div style={{ color: 'var(--mt-fg-secondary)', fontSize: 13.5, padding: 14 }}>
            You&apos;re all caught up. New uploads and replies from subscribed channels appear here.
          </div>
        ) : (
          items.map((n) => (
            <button
              key={n.id}
              className="glass-soft"
              style={{ width: '100%', display: 'flex', gap: 12, padding: 12, borderRadius: 14, marginBottom: 8, textAlign: 'left' }}
              onClick={() => n.videoId && navigate('watch', { videoId: n.videoId })}
            >
              <div>
                <div style={{ fontWeight: 700, fontSize: 14 }}>{n.title}</div>
                <div style={{ fontSize: 12.5, color: 'var(--mt-fg-secondary)' }}>{n.body}</div>
              </div>
            </button>
          ))
        )}
      </div>
    </div>
  );
};
