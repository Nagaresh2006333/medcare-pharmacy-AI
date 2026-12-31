import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { FiAlertTriangle, FiClock, FiPackage, FiRefreshCw, FiArrowLeft } from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';
import { useToast } from '../context/ToastContext.jsx';
import { formatDate } from '../utils/format.js';
import LoadingSpinner from '../components/LoadingSpinner.jsx';

function AlertsTable({ items, emptyText, mode }) {
  if (!items || items.length === 0) {
    return (
      <div className="alert alert-light border text-muted text-center small mb-0 py-3">
        {emptyText}
      </div>
    );
  }

  return (
    <div className="table-responsive">
      <table className="table table-hover align-middle small mb-0">
        <thead className="table-light">
          <tr>
            <th>Medicine</th>
            <th>Form / Strength</th>
            <th>Batch / Expiry</th>
            <th>Days to Expiry</th>
            <th>Stock</th>
            <th>Sold (30d)</th>
            <th>Est. Days of Stock Left</th>
          </tr>
        </thead>
        <tbody>
          {items.map((item) => (
            <tr key={`${mode}-${item.id}`}>
              <td>
                <div className="fw-semibold">{item.name}</div>
                <div className="text-muted" style={{ fontSize: 11 }}>{item.ingredient}</div>
              </td>
              <td className="text-nowrap">
                {item.dosageForm}
                {item.strength && item.strength !== 'Standard' ? ` · ${item.strength}` : ''}
              </td>
              <td className="text-nowrap">
                <div>{item.batchNumber}</div>
                <div className="text-muted" style={{ fontSize: 11 }}>{formatDate(item.expiryDate)}</div>
              </td>
              <td className="text-nowrap">
                {item.daysUntilExpiry < 0 ? (
                  <span className="badge bg-danger">Expired ({Math.abs(item.daysUntilExpiry)}d ago)</span>
                ) : item.daysUntilExpiry <= 60 ? (
                  <span className="badge bg-warning text-dark">{item.daysUntilExpiry} day(s)</span>
                ) : (
                  <span className="text-muted">{item.daysUntilExpiry} day(s)</span>
                )}
              </td>
              <td>
                <span
                  className={`badge ${
                    item.stockQuantity === 0
                      ? 'bg-danger'
                      : item.stockQuantity <= 10
                        ? 'bg-warning text-dark'
                        : 'bg-success-subtle text-success-emphasis'
                  }`}
                >
                  {item.stockQuantity}
                </span>
              </td>
              <td>
                {item.unitsSoldLast30Days}
                {item.avgDailyUsage != null && (
                  <span className="text-muted ms-1" style={{ fontSize: 11 }}>
                    ({item.avgDailyUsage}/day)
                  </span>
                )}
              </td>
              <td>
                {item.estimatedDaysLeft === null ? (
                  <span className="badge bg-secondary-subtle text-secondary-emphasis">not enough data</span>
                ) : item.estimatedDaysLeft === 0 ? (
                  <span className="badge bg-danger">{item.daysOfStockLeftLabel}</span>
                ) : item.estimatedDaysLeft <= 14 ? (
                  <span className="badge bg-warning text-dark">{item.daysOfStockLeftLabel}</span>
                ) : (
                  <span className="fw-semibold text-teal">{item.daysOfStockLeftLabel}</span>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export default function AdminInventoryAlertsPage() {
  const { showToast } = useToast();
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [lowStockThreshold, setLowStockThreshold] = useState(10);
  const [expiringDays, setExpiringDays] = useState(60);

  const fetchAlerts = (low = lowStockThreshold, exp = expiringDays) => {
    setLoading(true);
    api.get('/admin/inventory-alerts', {
      params: { lowStockThreshold: low, expiringDays: exp },
    })
      .then((res) => setData(res.data))
      .catch((err) => showToast(extractErrorMessage(err, 'Failed to load inventory alerts'), 'danger'))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    fetchAlerts(10, 60);
  }, []);

  if (loading && !data) return <LoadingSpinner label="Calculating inventory alerts & stock runway..." />;

  const kpis = [
    { label: 'Expired Medicines', value: data?.expired?.length ?? 0, icon: <FiAlertTriangle />, color: '#dc2626' },
    { label: `Expiring ≤ ${data?.expiringSoonDays ?? expiringDays}d`, value: data?.expiringSoon?.length ?? 0, icon: <FiClock />, color: '#d97706' },
    { label: `Low Stock (≤ ${data?.lowStockThreshold ?? lowStockThreshold})`, value: data?.lowStock?.length ?? 0, icon: <FiPackage />, color: '#0f766e' },
  ];

  return (
    <div className="container-fluid px-0">
      <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
        <div>
          <Link to="/admin" className="small text-teal text-decoration-none d-inline-flex align-items-center gap-1 mb-1">
            <FiArrowLeft size={13} /> Back to Admin Console
          </Link>
          <h4 className="fw-bold mb-1">Inventory Health &amp; Stock Alerts</h4>
          <p className="text-muted small mb-0">
            Expired, soon-to-expire, and low-stock medicines with simple 30-day usage estimates (cancelled orders excluded).
          </p>
        </div>

        <form
          className="d-flex flex-wrap align-items-end gap-2"
          onSubmit={(e) => {
            e.preventDefault();
            fetchAlerts(Number(lowStockThreshold) || 10, Number(expiringDays) || 60);
          }}
        >
          <div>
            <label className="form-label small fw-semibold mb-1">Low Stock ≤</label>
            <input
              type="number"
              min="0"
              className="form-control form-control-sm"
              style={{ width: 88 }}
              value={lowStockThreshold}
              onChange={(e) => setLowStockThreshold(e.target.value)}
            />
          </div>
          <div>
            <label className="form-label small fw-semibold mb-1">Expiring Within (days)</label>
            <input
              type="number"
              min="1"
              className="form-control form-control-sm"
              style={{ width: 110 }}
              value={expiringDays}
              onChange={(e) => setExpiringDays(e.target.value)}
            />
          </div>
          <button type="submit" className="btn btn-teal btn-sm d-flex align-items-center gap-1">
            <FiRefreshCw size={13} /> Update
          </button>
        </form>
      </div>

      <div className="row g-3 mb-3">
        {kpis.map((k) => (
          <div key={k.label} className="col-12 col-md-4">
            <div className="mc-card p-3 h-100 d-flex align-items-center justify-content-between">
              <div>
                <div className="small text-muted fw-medium">{k.label}</div>
                <div className="fs-3 fw-bold">{k.value}</div>
              </div>
              <div className="rounded-3 p-3 d-flex" style={{ background: `${k.color}18`, color: k.color }}>
                {k.icon}
              </div>
            </div>
          </div>
        ))}
      </div>

      <div className="alert alert-light border small mb-4">
        <strong>Calculation formula:</strong>{' '}
        <code>Days of Stock Left = floor(Current Stock ÷ (Units Sold in Last {data?.lookbackDays ?? 30} Days ÷ {data?.lookbackDays ?? 30}))</code>
        . Cancelled orders are excluded. When a medicine has stock but zero non-cancelled units sold in the last 30 days, it shows{' '}
        <span className="badge bg-secondary-subtle text-secondary-emphasis">not enough data</span>.
      </div>

      <div className="mc-card p-3 p-md-4 mb-4">
        <h6 className="fw-bold text-danger mb-3 d-flex align-items-center gap-2">
          <FiAlertTriangle /> Expired Medicines ({data?.expired?.length ?? 0})
        </h6>
        <AlertsTable items={data?.expired} emptyText="No expired active medicines found." mode="exp" />
      </div>

      <div className="mc-card p-3 p-md-4 mb-4">
        <h6 className="fw-bold text-warning mb-3 d-flex align-items-center gap-2">
          <FiClock /> Soon-to-Expire Medicines (within {data?.expiringSoonDays ?? expiringDays} days) ({data?.expiringSoon?.length ?? 0})
        </h6>
        <AlertsTable
          items={data?.expiringSoon}
          emptyText={`No medicines expiring within ${data?.expiringSoonDays ?? expiringDays} days.`}
          mode="soon"
        />
      </div>

      <div className="mc-card p-3 p-md-4">
        <h6 className="fw-bold text-teal mb-3 d-flex align-items-center gap-2">
          <FiPackage /> Low-Stock &amp; Out-of-Stock Medicines (≤ {data?.lowStockThreshold ?? lowStockThreshold} units) ({data?.lowStock?.length ?? 0})
        </h6>
        <AlertsTable
          items={data?.lowStock}
          emptyText={`No medicines at or below ${data?.lowStockThreshold ?? lowStockThreshold} units.`}
          mode="low"
        />
      </div>
    </div>
  );
}
