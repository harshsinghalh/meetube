import React from 'react';
import { X } from 'lucide-react';
import { useApp } from '../../state/appStore';

export const ToastStack: React.FC = () => {
  const { toasts, dismissToast } = useApp();
  if (!toasts.length) return null;

  return (
    <div className="toast-stack" aria-live="polite">
      {toasts.map((t) => (
        <div key={t.id} className="toast-pill">
          <span>{t.text}</span>
          {t.actionLabel && t.onAction && (
            <button
              style={{ color: '#64D2FF', fontWeight: 700, fontSize: 12.5 }}
              onClick={() => {
                t.onAction?.();
                dismissToast(t.id);
              }}
            >
              {t.actionLabel}
            </button>
          )}
          <button onClick={() => dismissToast(t.id)} aria-label="Dismiss" style={{ opacity: 0.7 }}>
            <X size={13} />
          </button>
        </div>
      ))}
    </div>
  );
};
