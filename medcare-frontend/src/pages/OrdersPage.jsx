import { useEffect, useMemo, useState } from 'react';
import { FiDownload, FiFileText, FiPrinter, FiXCircle, FiPackage } from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';
import { useToast } from '../context/ToastContext.jsx';
import { formatCurrency, formatDateTime } from '../utils/format.js';
import StatusBadge from '../components/StatusBadge.jsx';
import LoadingSpinner from '../components/LoadingSpinner.jsx';

const STATUS_FILTERS = [
  'ALL',
  'PLACED',
  'CONFIRMED',
  'PACKED',
  'SHIPPED',
  'OUT_FOR_DELIVERY',
  'DELIVERED',
  'CANCELLED',
];

export default function OrdersPage() {
  const { showToast } = useToast();
  const [orders, setOrders] = useState([]);
  const [loading, setLoading] = useState(true);
  const [billOrder, setBillOrder] = useState(null);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [downloadingId, setDownloadingId] = useState(null);

  const loadOrders = () => {
    setLoading(true);
    api.get('/orders/my')
      .then((res) => setOrders(res.data || []))
      .catch((err) => showToast(extractErrorMessage(err, 'Failed to load order history'), 'danger'))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadOrders();
  }, []);

  const filteredOrders = useMemo(() => {
    if (statusFilter === 'ALL') return orders;
    return orders.filter((o) => o.status === statusFilter);
  }, [orders, statusFilter]);

  const handleCancel = async (orderId) => {
    if (!window.confirm(`Cancel Order #${orderId}? Stock will be restored automatically.`)) return;
    try {
      const res = await api.post(`/orders/${orderId}/cancel`);
      setOrders((prev) => prev.map((o) => (o.id === orderId ? res.data : o)));
      if (billOrder?.id === orderId) setBillOrder(res.data);
      showToast(`Order #${orderId} cancelled and stock restored`, 'info');
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not cancel order'), 'danger');
    }
  };

  const handleDownloadPdf = async (orderId) => {
    setDownloadingId(orderId);
    try {
      const res = await api.get(`/orders/${orderId}/bill`, { responseType: 'blob' });
      const url = window.URL.createObjectURL(new Blob([res.data], { type: 'application/pdf' }));
      const link = document.createElement('a');
      link.href = url;
      link.setAttribute('download', `medcare-bill-order-${orderId}.pdf`);
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.URL.revokeObjectURL(url);
      showToast(`Downloaded PDF bill for Order #${orderId}`, 'success');
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not download PDF bill'), 'danger');
    } finally {
      setDownloadingId(null);
    }
  };

  if (loading) return <LoadingSpinner label="Loading your order history..." />;

  return (
    <div className="container-fluid px-0">
      <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3 no-print">
        <div>
          <h4 className="fw-bold mb-1">Order History</h4>
          <p className="text-muted small mb-0">
            Unit prices are locked when each order is placed. Bills are marked UNPAID (not payment receipts).
          </p>
        </div>
        <span className="badge bg-teal-soft rounded-pill px-3 py-2">
          {filteredOrders.length} order(s)
        </span>
      </div>

      {orders.length > 0 && (
        <div className="d-flex flex-wrap gap-1 mb-3 no-print">
          {STATUS_FILTERS.map((st) => {
            const count = st === 'ALL' ? orders.length : orders.filter((o) => o.status === st).length;
            if (st !== 'ALL' && count === 0) return null;
            return (
              <button
                key={st}
                type="button"
                className={`btn btn-sm rounded-pill ${statusFilter === st ? 'btn-teal' : 'btn-outline-secondary'}`}
                onClick={() => setStatusFilter(st)}
              >
                {st.replaceAll('_', ' ')} ({count})
              </button>
            );
          })}
        </div>
      )}

      {billOrder && (
        <div className="mc-card p-4 mb-4 border border-2 border-teal">
          <div className="d-flex flex-wrap justify-content-between align-items-start gap-2 mb-3">
            <div>
              <h5 className="fw-bold text-teal mb-0">Med-Care Pharmacy AI — Order Bill</h5>
              <div className="small text-muted">
                Order #{billOrder.id} · {formatDateTime(billOrder.createdAt)} · Not a Payment Receipt
              </div>
            </div>
            <div className="d-flex flex-wrap gap-2 no-print">
              <button
                type="button"
                className="btn btn-teal btn-sm"
                disabled={downloadingId === billOrder.id}
                onClick={() => handleDownloadPdf(billOrder.id)}
              >
                <FiDownload className="me-1" />
                {downloadingId === billOrder.id ? 'Downloading...' : 'Download PDF'}
              </button>
              <button type="button" className="btn btn-outline-teal btn-sm" onClick={() => window.print()}>
                <FiPrinter className="me-1" /> Print
              </button>
              <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => setBillOrder(null)}>
                Close
              </button>
            </div>
          </div>

          <div className="alert alert-warning py-2 px-3 small fw-semibold mb-3">
            Payment Status: {billOrder.paymentStatus || 'UNPAID'} (Not Paid) · Payment Method: {billOrder.paymentMethod} · Amount Due: {formatCurrency(billOrder.totalAmount)}
          </div>

          <div className="row small mb-3">
            <div className="col-md-6">
              <strong>Billed / Delivered To:</strong>
              <div>{billOrder.address?.fullName} ({billOrder.address?.phone})</div>
              <div>{billOrder.address?.street}</div>
              <div>{billOrder.address?.city}, {billOrder.address?.state} - {billOrder.address?.pincode}</div>
            </div>
            <div className="col-md-6 text-md-end">
              <div><strong>Order Status:</strong> <StatusBadge status={billOrder.status} /></div>
              <div>
                <strong>Payment Status:</strong>{' '}
                <span className="badge bg-warning text-dark">{billOrder.paymentStatus || 'UNPAID'}</span>
              </div>
              <div><strong>Payment Method:</strong> {billOrder.paymentMethod}</div>
              {billOrder.prescriptionId && <div><strong>Rx Ref:</strong> #{billOrder.prescriptionId}</div>}
            </div>
          </div>

          <table className="table table-sm table-bordered small mb-2">
            <thead className="table-light">
              <tr>
                <th>Medicine</th>
                <th>Active Salt</th>
                <th className="text-center">Qty</th>
                <th className="text-end">Unit Price (Saved)</th>
                <th className="text-end">Line Total</th>
              </tr>
            </thead>
            <tbody>
              {billOrder.items?.map((item) => (
                <tr key={item.id}>
                  <td>
                    {item.medicineName} {item.rxRequired && <span className="badge bg-danger ms-1">Rx</span>}
                    {item.substitutedFromMedicineName && (
                      <div className="text-muted" style={{ fontSize: 11 }}>
                        Substituted from: {item.substitutedFromMedicineName}
                      </div>
                    )}
                  </td>
                  <td>{item.activeSalt}</td>
                  <td className="text-center">{item.quantity}</td>
                  <td className="text-end">{formatCurrency(item.unitPrice)}</td>
                  <td className="text-end fw-semibold">{formatCurrency(item.lineTotal)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <div className="d-flex flex-wrap justify-content-between align-items-center mt-2">
            <div className="small text-muted">
              Unit prices were locked when this order was placed and do not change if catalog prices change later.
            </div>
            <div className="fw-bold fs-6">Grand Total: {formatCurrency(billOrder.totalAmount)}</div>
          </div>
        </div>
      )}

      {filteredOrders.length === 0 ? (
        <div className="mc-card p-5 text-center text-muted">
          <FiPackage size={40} className="mb-2" />
          <div>
            {orders.length === 0
              ? 'You have not placed any orders yet.'
              : 'No orders match the selected status filter.'}
          </div>
        </div>
      ) : (
        <div className="d-flex flex-column gap-3 no-print">
          {filteredOrders.map((order) => {
            const canCancel = ['PLACED', 'CONFIRMED', 'PACKED'].includes(order.status);
            return (
              <div key={order.id} className="mc-card p-3 p-md-4">
                <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
                  <div>
                    <span className="fw-bold fs-6 me-2">Order #{order.id}</span>
                    <StatusBadge status={order.status} />
                    <span className="badge bg-warning-subtle text-warning-emphasis border border-warning-subtle ms-2">
                      {order.paymentStatus || 'UNPAID'}
                    </span>
                    {order.requiresRxApproval && (
                      <span className={`badge ms-2 ${order.prescriptionApproved ? 'bg-success' : 'bg-warning text-dark'}`}>
                        {order.prescriptionApproved ? 'Rx Approved' : 'Rx Review Pending'}
                      </span>
                    )}
                    {order.requiresSubstitutionApproval && (
                      <span className={`badge ms-2 ${order.substitutionApproved ? 'bg-success' : order.substitutionReviewed ? 'bg-danger' : 'bg-warning text-dark'}`}>
                        {order.substitutionApproved ? 'Substitution Approved' : order.substitutionReviewed ? 'Substitution Rejected' : 'Substitution Review Pending'}
                      </span>
                    )}
                    {order.requiresInteractionReview && (
                      <span className={`badge ms-2 ${order.interactionApproved ? 'bg-success' : order.interactionReviewed ? 'bg-danger' : 'bg-danger-subtle text-danger-emphasis'}`}>
                        {order.interactionApproved ? 'Interaction Reviewed' : order.interactionReviewed ? 'Interaction Rejected' : 'Interaction Review Pending'}
                      </span>
                    )}
                    <div className="small text-muted mt-1">{formatDateTime(order.createdAt)} · {order.paymentMethod} · Not Paid</div>
                  </div>
                  <div className="d-flex flex-wrap align-items-center gap-2">
                    <span className="fw-bold text-teal fs-5 me-1">{formatCurrency(order.totalAmount)}</span>
                    <button
                      type="button"
                      className="btn btn-teal btn-sm"
                      disabled={downloadingId === order.id}
                      onClick={() => handleDownloadPdf(order.id)}
                    >
                      <FiDownload size={14} className="me-1" />
                      {downloadingId === order.id ? 'PDF...' : 'PDF Bill'}
                    </button>
                    <button type="button" className="btn btn-outline-teal btn-sm" onClick={() => setBillOrder(order)}>
                      <FiFileText size={14} className="me-1" /> View Bill
                    </button>
                    {canCancel && (
                      <button type="button" className="btn btn-outline-danger btn-sm" onClick={() => handleCancel(order.id)}>
                        <FiXCircle size={14} className="me-1" /> Cancel
                      </button>
                    )}
                  </div>
                </div>

                <div className="table-responsive">
                  <table className="table table-sm align-middle mb-2 small">
                    <thead className="table-light">
                      <tr>
                        <th>Medicine</th>
                        <th>Salt</th>
                        <th className="text-center">Qty</th>
                        <th className="text-end">Unit Price (Saved)</th>
                        <th className="text-end">Subtotal</th>
                      </tr>
                    </thead>
                    <tbody>
                      {order.items?.map((item) => (
                        <tr key={item.id}>
                          <td className="fw-medium">
                            {item.medicineName}
                            {item.substitutedFromMedicineName && (
                              <div className="text-muted" style={{ fontSize: 11 }}>
                                Substituted from: {item.substitutedFromMedicineName}
                              </div>
                            )}
                          </td>
                          <td className="text-muted">{item.activeSalt}</td>
                          <td className="text-center">{item.quantity}</td>
                          <td className="text-end">{formatCurrency(item.unitPrice)}</td>
                          <td className="text-end fw-semibold">{formatCurrency(item.lineTotal)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                <div className="small text-muted">
                  <strong>Delivery:</strong> {order.address?.fullName}, {order.address?.street}, {order.address?.city}, {order.address?.state} - {order.address?.pincode} ({order.address?.phone})
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
