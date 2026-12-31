import { FiAlertTriangle, FiInfo, FiShield } from 'react-icons/fi';

export default function SafetyBanner({ safety }) {
  if (!safety || (!safety.alerts?.length && !safety.aiSummary)) return null;

  const hasHigh = safety.alerts?.some((a) => a.severity === 'HIGH');
  const hasMed = safety.alerts?.some((a) => a.severity === 'MEDIUM');
  const alertClass = hasHigh ? 'alert-danger' : hasMed ? 'alert-warning' : 'alert-info';

  return (
    <div className={`alert ${alertClass} rounded-3 border shadow-sm`} role="alert">
      <div className="d-flex align-items-center justify-content-between flex-wrap gap-2 mb-2">
        <div className="d-flex align-items-center gap-2 fw-bold">
          {hasHigh || hasMed ? <FiAlertTriangle size={18} /> : <FiShield size={18} />}
          <span>AI Cart Safety &amp; Duplicate-Salt Check</span>
        </div>
        <span className="badge bg-white text-dark border small">{safety.mode}</span>
      </div>

      {safety.aiSummary && <p className="small mb-2">{safety.aiSummary}</p>}

      {safety.alerts?.length > 0 && (
        <ul className="mb-2 ps-3 small">
          {safety.alerts.map((a, idx) => (
            <li key={idx} className="mb-1">
              <span className="badge bg-dark bg-opacity-75 me-1">{a.severity}</span>
              <strong>{a.title}:</strong> {a.message}
              {a.involvedMedicines?.length > 0 && (
                <span className="text-muted"> ({a.involvedMedicines.join(', ')})</span>
              )}
            </li>
          ))}
        </ul>
      )}

      <div className="small opacity-75 d-flex align-items-center gap-1">
        <FiInfo size={13} />
        <span>{safety.disclaimer}</span>
      </div>
    </div>
  );
}
