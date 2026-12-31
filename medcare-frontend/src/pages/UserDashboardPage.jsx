import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  FiPackage,
  FiShoppingCart,
  FiFileText,
  FiMessageSquare,
  FiGrid,
  FiArrowRight,
  FiMapPin,
} from 'react-icons/fi';
import api from '../api/client.js';
import { useAuth } from '../context/AuthContext.jsx';
import { formatCurrency, formatDateTime } from '../utils/format.js';
import StatusBadge from '../components/StatusBadge.jsx';
import LoadingSpinner from '../components/LoadingSpinner.jsx';

export default function UserDashboardPage() {
  const { user } = useAuth();
  const [dashboard, setDashboard] = useState(null);
  const [recentOrders, setRecentOrders] = useState([]);
  const [aiStatus, setAiStatus] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!user?.id) return;
    let active = true;
    Promise.all([
      api.get(`/user/dashboard/${user.id}`),
      api.get('/orders/my'),
      api.get('/ai/status'),
    ])
      .then(([dashRes, ordersRes, aiRes]) => {
        if (!active) return;
        setDashboard(dashRes.data);
        setRecentOrders((ordersRes.data || []).slice(0, 5));
        setAiStatus(aiRes.data);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [user?.id]);

  if (loading) return <LoadingSpinner label="Loading your pharmacy dashboard..." />;

  const stats = [
    { label: 'Total Orders', value: dashboard?.totalOrders ?? 0, icon: <FiPackage />, color: '#0f766e', to: '/orders' },
    { label: 'Active Orders', value: dashboard?.activeOrders ?? 0, icon: <FiPackage />, color: '#0284c7', to: '/orders' },
    { label: 'Items in Cart', value: dashboard?.cartItemsCount ?? 0, icon: <FiShoppingCart />, color: '#7c3aed', to: '/cart' },
    { label: 'Prescriptions', value: dashboard?.uploadedPrescriptions ?? 0, icon: <FiFileText />, color: '#d97706', to: '/ai-assistant' },
    { label: 'Saved Addresses', value: dashboard?.savedAddresses ?? 0, icon: <FiMapPin />, color: '#059669', to: '/profile' },
    { label: 'Total Spent', value: formatCurrency(dashboard?.totalSpent ?? 0), icon: <FiGrid />, color: '#334155', to: '/orders' },
  ];

  return (
    <div className="container-fluid px-0">
      <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-4">
        <div>
          <h4 className="fw-bold mb-1">Hello, {user?.name}</h4>
          <p className="text-muted small mb-0">Live overview of your orders, prescriptions, and AI pharmacy services.</p>
        </div>
        {aiStatus && (
          <span className={`badge rounded-pill px-3 py-2 ${aiStatus.geminiConfigured ? 'bg-success' : 'bg-secondary'}`}>
            AI Mode: {aiStatus.mode}
          </span>
        )}
      </div>

      <div className="row g-3 mb-4">
        {stats.map((s) => (
          <div key={s.label} className="col-6 col-md-4 col-xl-2">
            <Link to={s.to} className="text-decoration-none text-reset">
              <div className="mc-card mc-card-hover p-3 h-100">
                <div className="d-flex align-items-center justify-content-between mb-2">
                  <span className="small text-muted fw-medium">{s.label}</span>
                  <span style={{ color: s.color }}>{s.icon}</span>
                </div>
                <div className="fs-4 fw-bold">{s.value}</div>
              </div>
            </Link>
          </div>
        ))}
      </div>

      <div className="row g-3 mb-4">
        <div className="col-md-4">
          <Link to="/medicines" className="text-decoration-none text-reset">
            <div className="mc-card mc-card-hover p-4 h-100 border-start border-4" style={{ borderLeftColor: '#0f766e' }}>
              <FiGrid className="text-teal mb-2" size={24} />
              <h6 className="fw-bold mb-1">Browse Medicines</h6>
              <p className="small text-muted mb-2">Search by brand or active salt, check Rx requirements, and compare same-salt substitutes.</p>
              <span className="small text-teal fw-semibold d-inline-flex align-items-center gap-1">Open Catalog <FiArrowRight /></span>
            </div>
          </Link>
        </div>
        <div className="col-md-4">
          <Link to="/ai-assistant" className="text-decoration-none text-reset">
            <div className="mc-card mc-card-hover p-4 h-100 border-start border-4" style={{ borderLeftColor: '#0284c7' }}>
              <FiMessageSquare className="text-primary mb-2" size={24} />
              <h6 className="fw-bold mb-1">AI Assistant &amp; Rx Scanner</h6>
              <p className="small text-muted mb-2">Chat with our inventory-grounded assistant or upload a prescription image/PDF to match items.</p>
              <span className="small text-primary fw-semibold d-inline-flex align-items-center gap-1">Start AI Session <FiArrowRight /></span>
            </div>
          </Link>
        </div>
        <div className="col-md-4">
          <Link to="/cart" className="text-decoration-none text-reset">
            <div className="mc-card mc-card-hover p-4 h-100 border-start border-4" style={{ borderLeftColor: '#7c3aed' }}>
              <FiShoppingCart className="mb-2" size={24} style={{ color: '#7c3aed' }} />
              <h6 className="fw-bold mb-1">Cart &amp; Safety Check</h6>
              <p className="small text-muted mb-2">Run automatic duplicate-salt &amp; drug-class interaction warnings before placing your order.</p>
              <span className="small fw-semibold d-inline-flex align-items-center gap-1" style={{ color: '#7c3aed' }}>Review Cart <FiArrowRight /></span>
            </div>
          </Link>
        </div>
      </div>

      <div className="mc-card p-3 p-md-4">
        <div className="d-flex justify-content-between align-items-center mb-3">
          <h6 className="fw-bold mb-0">Recent Orders</h6>
          <Link to="/orders" className="small text-teal fw-semibold text-decoration-none">View all</Link>
        </div>

        {recentOrders.length === 0 ? (
          <div className="text-center py-4 text-muted small">
            No orders placed yet. <Link to="/medicines" className="text-teal fw-semibold">Explore the catalog</Link> to get started.
          </div>
        ) : (
          <div className="table-responsive">
            <table className="table table-hover align-middle mb-0 small">
              <thead className="table-light">
                <tr>
                  <th>Order #</th>
                  <th>Date</th>
                  <th>Items</th>
                  <th>Total</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {recentOrders.map((o) => (
                  <tr key={o.id}>
                    <td className="fw-semibold">#{o.id}</td>
                    <td>{formatDateTime(o.createdAt)}</td>
                    <td>{o.items?.length || 0} item(s)</td>
                    <td className="fw-semibold">{formatCurrency(o.totalAmount)}</td>
                    <td><StatusBadge status={o.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
