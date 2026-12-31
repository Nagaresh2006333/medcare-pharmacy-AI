import { useEffect, useState } from 'react';
import {
  FiChevronLeft,
  FiChevronRight,
  FiClipboard,
  FiLock,
  FiRefreshCw,
  FiSearch,
} from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';
import { useToast } from '../context/ToastContext.jsx';
import { formatDateTime } from '../utils/format.js';
import LoadingSpinner from '../components/LoadingSpinner.jsx';

const ACTION_OPTIONS = [
  { value: '', label: 'All Actions' },
  { value: 'STOCK_INITIALIZED', label: 'Stock Initialized' },
  { value: 'STOCK_UPDATED', label: 'Stock Updated' },
  { value: 'STOCK_DEDUCTED_ORDER', label: 'Stock Deducted (Order)' },
  { value: 'STOCK_RESTORED_CANCEL', label: 'Stock Restored (Cancel/Reject)' },
  { value: 'PRESCRIPTION_APPROVED', label: 'Prescription Approved' },
  { value: 'PRESCRIPTION_REJECTED', label: 'Prescription Rejected' },
];

const ACTION_BADGE_MAP = {
  STOCK_INITIALIZED: 'bg-info-subtle text-info-emphasis',
  STOCK_UPDATED: 'bg-primary-subtle text-primary-emphasis',
  STOCK_DEDUCTED_ORDER: 'bg-warning-subtle text-warning-emphasis',
  STOCK_RESTORED_CANCEL: 'bg-success-subtle text-success-emphasis',
  PRESCRIPTION_APPROVED: 'bg-success text-white',
  PRESCRIPTION_REJECTED: 'bg-danger text-white',
};

export default function AdminAuditLogsPage() {
  const { showToast } = useToast();
  const [logs, setLogs] = useState([]);
  const [action, setAction] = useState('');
  const [entityType, setEntityType] = useState('');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(0);
  const [meta, setMeta] = useState({
    page: 0,
    size: 20,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  });
  const [loading, setLoading] = useState(true);

  const loadLogs = (targetPage = page) => {
    setLoading(true);
    const params = { page: targetPage, size: 20 };
    if (action) params.action = action;
    if (entityType) params.entityType = entityType;
    if (query.trim()) params.q = query.trim();

    api.get('/admin/audit-logs', { params })
      .then((res) => {
        setLogs(res.data?.content || []);
        setMeta({
          page: res.data?.page ?? 0,
          size: res.data?.size ?? 20,
          totalElements: res.data?.totalElements ?? 0,
          totalPages: res.data?.totalPages ?? 0,
          first: Boolean(res.data?.first ?? true),
          last: Boolean(res.data?.last ?? true),
        });
      })
      .catch((err) => {
        showToast(extractErrorMessage(err, 'Failed to load audit log'), 'danger');
        setLogs([]);
      })
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    setPage(0);
  }, [action, entityType, query]);

  useEffect(() => {
    const timer = setTimeout(() => loadLogs(page), 160);
    return () => clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [action, entityType, query, page]);

  return (
    <div className="container-fluid px-0">
      <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
        <div>
          <h4 className="fw-bold mb-1 d-flex align-items-center gap-2">
            <FiClipboard className="text-teal" /> Audit Log
            <span className="badge bg-secondary-subtle text-secondary-emphasis fs-6 fw-normal d-inline-flex align-items-center gap-1">
              <FiLock size={12} /> Read-Only
            </span>
          </h4>
          <p className="text-muted small mb-0">
            Tracks who changed stock or approved/rejected prescriptions, what changed, and when. Passwords and tokens are never logged.
          </p>
        </div>
        <div className="d-flex align-items-center gap-2">
          <span className="badge bg-teal-soft rounded-pill px-3 py-2">
            {meta.totalElements} entr{meta.totalElements === 1 ? 'y' : 'ies'}
          </span>
          <button type="button" className="btn btn-outline-teal btn-sm" onClick={() => loadLogs(page)}>
            <FiRefreshCw size={13} className="me-1" /> Refresh
          </button>
        </div>
      </div>

      <div className="mc-card p-3 mb-3">
        <div className="row g-2 align-items-end">
          <div className="col-md-4">
            <label className="form-label small fw-semibold mb-1">Search</label>
            <div className="input-group input-group-sm">
              <span className="input-group-text bg-light"><FiSearch /></span>
              <input
                type="text"
                className="form-control"
                placeholder="Actor, medicine, prescription, or details..."
                value={query}
                onChange={(e) => setQuery(e.target.value)}
              />
            </div>
          </div>
          <div className="col-md-4">
            <label className="form-label small fw-semibold mb-1">Action</label>
            <select
              className="form-select form-select-sm"
              value={action}
              onChange={(e) => setAction(e.target.value)}
            >
              {ACTION_OPTIONS.map((opt) => (
                <option key={opt.value || 'all'} value={opt.value}>{opt.label}</option>
              ))}
            </select>
          </div>
          <div className="col-md-4">
            <label className="form-label small fw-semibold mb-1">Target Type</label>
            <select
              className="form-select form-select-sm"
              value={entityType}
              onChange={(e) => setEntityType(e.target.value)}
            >
              <option value="">All Types</option>
              <option value="MEDICINE">Stock / Medicine</option>
              <option value="PRESCRIPTION">Prescription</option>
            </select>
          </div>
        </div>
      </div>

      <div className="mc-card p-3 p-md-4">
        {loading ? (
          <LoadingSpinner label="Loading read-only audit trail..." />
        ) : logs.length === 0 ? (
          <div className="text-center text-muted py-5">
            No audit records match the current filters.
          </div>
        ) : (
          <div className="table-responsive">
            <table className="table table-hover align-middle small mb-0">
              <thead className="table-light">
                <tr>
                  <th>When</th>
                  <th>Action</th>
                  <th>Who</th>
                  <th>Target</th>
                  <th>Change</th>
                  <th>Details</th>
                </tr>
              </thead>
              <tbody>
                {logs.map((entry) => (
                  <tr key={entry.id}>
                    <td className="text-nowrap">{formatDateTime(entry.createdAt)}</td>
                    <td>
                      <span className={`badge ${ACTION_BADGE_MAP[entry.action] || 'bg-secondary'}`}>
                        {entry.action.replaceAll('_', ' ')}
                      </span>
                    </td>
                    <td>
                      <div className="fw-semibold">{entry.actorName}</div>
                      <div className="text-muted" style={{ fontSize: 11 }}>
                        {entry.actorEmail} · {entry.actorRole}
                      </div>
                    </td>
                    <td>
                      <div className="fw-medium">{entry.entityName}</div>
                      <div className="text-muted" style={{ fontSize: 11 }}>
                        {entry.entityType} #{entry.entityId}
                      </div>
                    </td>
                    <td className="text-nowrap">
                      <span>{entry.previousValue}</span>
                      <span className="text-muted mx-1">&rarr;</span>
                      <span className="fw-semibold">{entry.newValue}</span>
                      {entry.delta !== null && entry.delta !== undefined && (
                        <span
                          className={`badge ms-2 ${
                            entry.delta > 0
                              ? 'bg-success-subtle text-success-emphasis'
                              : entry.delta < 0
                                ? 'bg-danger-subtle text-danger-emphasis'
                                : 'bg-secondary-subtle text-secondary-emphasis'
                          }`}
                        >
                          {entry.delta > 0 ? `+${entry.delta}` : entry.delta}
                        </span>
                      )}
                    </td>
                    <td className="text-muted" style={{ maxWidth: 320 }}>
                      {entry.details || '—'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {meta.totalPages > 1 && (
          <div className="d-flex justify-content-between align-items-center mt-3 pt-2 border-top">
            <div className="small text-muted">
              Page {meta.page + 1} of {meta.totalPages} ({meta.totalElements} total)
            </div>
            <div className="d-flex gap-2">
              <button
                type="button"
                className="btn btn-outline-secondary btn-sm"
                disabled={meta.first}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
              >
                <FiChevronLeft size={14} className="me-1" /> Prev
              </button>
              <button
                type="button"
                className="btn btn-outline-secondary btn-sm"
                disabled={meta.last}
                onClick={() => setPage((p) => p + 1)}
              >
                Next <FiChevronRight size={14} className="ms-1" />
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
