import { createContext, useCallback, useContext, useState } from 'react';
import { FiCheckCircle, FiAlertTriangle, FiInfo, FiX } from 'react-icons/fi';

const ToastContext = createContext(null);

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);

  const removeToast = useCallback((id) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const showToast = useCallback((message, variant = 'success', duration = 3500) => {
    const id = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
    setToasts((prev) => [...prev, { id, message, variant }]);
    setTimeout(() => removeToast(id), duration);
  }, [removeToast]);

  const iconFor = (variant) => {
    if (variant === 'danger' || variant === 'warning') return <FiAlertTriangle className="me-2 flex-shrink-0" />;
    if (variant === 'info') return <FiInfo className="me-2 flex-shrink-0" />;
    return <FiCheckCircle className="me-2 flex-shrink-0" />;
  };

  return (
    <ToastContext.Provider value={{ showToast }}>
      {children}
      <div className="mc-toast-container no-print">
        {toasts.map((t) => (
          <div
            key={t.id}
            className={`alert alert-${t.variant} shadow d-flex align-items-center justify-content-between mb-0 py-2 px-3`}
            role="alert"
          >
            <div className="d-flex align-items-center small fw-medium">
              {iconFor(t.variant)}
              <span>{t.message}</span>
            </div>
            <button
              type="button"
              className="btn btn-sm p-0 ms-2 border-0 bg-transparent text-reset"
              onClick={() => removeToast(t.id)}
              aria-label="Close"
            >
              <FiX />
            </button>
          </div>
        ))}
      </div>
    </ToastContext.Provider>
  );
}

export function useToast() {
  const ctx = useContext(ToastContext);
  if (!ctx) throw new Error('useToast must be used within ToastProvider');
  return ctx;
}
