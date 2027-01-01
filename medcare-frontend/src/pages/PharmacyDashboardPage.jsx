import { useEffect, useState } from 'react';
import {
  FiAlertTriangle,
  FiBox,
  FiCheck,
  FiClock,
  FiDownload,
  FiEdit2,
  FiFileText,
  FiImage,
  FiPackage,
  FiPlus,
  FiTrash2,
  FiX,
} from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';
import { useToast } from '../context/ToastContext.jsx';
import { formatCurrency, formatDate, formatDateTime, daysUntil } from '../utils/format.js';
import { resolveMedicineImage, createMedicineFallbackSvg } from '../utils/image.js';
import StatusBadge from '../components/StatusBadge.jsx';
import LoadingSpinner from '../components/LoadingSpinner.jsx';

const ORDER_STATUSES = ['PLACED', 'CONFIRMED', 'PACKED', 'SHIPPED', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED'];

const EMPTY_MED = {
  name: '',
  ingredient: '',
  strength: '',
  activeSalt: '',
  manufacturer: '',
  category: 'Pain & Fever',
  dosageForm: 'Tablet',
  description: '',
  price: '',
  stockQuantity: '',
  prescriptionRequired: false,
  batchNumber: '',
  expiryDate: '',
  active: true,
};

export default function PharmacyDashboardPage() {
  const { showToast } = useToast();
  const [tab, setTab] = useState('overview');
  const [loading, setLoading] = useState(true);
  const [kpi, setKpi] = useState(null);
  const [medicines, setMedicines] = useState([]);
  const [orders, setOrders] = useState([]);
  const [prescriptions, setPrescriptions] = useState([]);
  const [medForm, setMedForm] = useState(EMPTY_MED);
  const [editingMedId, setEditingMedId] = useState(null);

  const loadAll = async () => {
    setLoading(true);
    try {
      const [dashRes, medsRes, ordRes, rxRes] = await Promise.all([
        api.get('/pharmacy/dashboard'),
        api.get('/pharmacy/medicines'),
        api.get('/pharmacy/orders'),
        api.get('/pharmacy/prescriptions'),
      ]);
      setKpi(dashRes.data);
      setMedicines(medsRes.data || []);
      setOrders(ordRes.data || []);
      setPrescriptions(rxRes.data || []);
    } catch (err) {
      showToast(extractErrorMessage(err, 'Failed to load pharmacy portal'), 'danger');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadAll();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const handleMedSubmit = async (e) => {
    e.preventDefault();
    const ingredientText = (medForm.ingredient || '').trim();
    const strengthText = (medForm.strength || '').trim();
    const computedActiveSalt = (medForm.activeSalt || '').trim()
      || (strengthText ? `${ingredientText} ${strengthText}` : ingredientText);

    const payload = {
      ...medForm,
      ingredient: ingredientText,
      strength: strengthText,
      activeSalt: computedActiveSalt,
      price: Number(medForm.price),
      stockQuantity: Number(medForm.stockQuantity),
      prescriptionRequired: Boolean(medForm.prescriptionRequired),
      rxRequired: Boolean(medForm.prescriptionRequired),
    };
    try {
      if (editingMedId) {
        await api.put(`/pharmacy/medicines/${editingMedId}`, payload);
        showToast('Medicine updated', 'success');
      } else {
        await api.post('/pharmacy/medicines', payload);
        showToast('Medicine added to your pharmacy', 'success');
      }
      setMedForm(EMPTY_MED);
      setEditingMedId(null);
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not save medicine'), 'danger');
    }
  };

  const handleQuickImageUpload = async (medId, file) => {
    if (!file) return;
    const fd = new FormData();
    fd.append('image', file);
    try {
      await api.post(`/pharmacy/medicines/${medId}/image`, fd, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      showToast('Image updated', 'success');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Image upload failed'), 'danger');
    }
  };

  const handleAlterStock = async (med, delta = null) => {
    let payload;
    if (delta !== null) {
      payload = { delta, reason: delta > 0 ? 'Quick restock' : 'Quick stock reduction' };
    } else {
      const entered = window.prompt(`Set new stock quantity for ${med.name} (current: ${med.stockQuantity}):`, String(med.stockQuantity));
      if (entered === null) return;
      const parsed = Number(entered);
      if (!Number.isInteger(parsed) || parsed < 0) {
        showToast('Enter a valid non-negative whole number', 'warning');
        return;
      }
      const reason = window.prompt('Optional reason for stock change (logged in Audit Log):', 'Manual stock adjustment') ?? '';
      payload = { stockQuantity: parsed, reason };
    }
    try {
      const res = await api.patch(`/pharmacy/medicines/${med.id}/stock`, payload);
      setMedicines((prev) => prev.map((m) => (m.id === med.id ? res.data : m)));
      showToast(`${med.name} stock updated to ${res.data.stockQuantity}`, 'success');
      api.get('/pharmacy/dashboard').then((d) => setKpi(d.data)).catch(() => {});
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not alter stock'), 'danger');
    }
  };

  const handleSoftDelete = async (med) => {
    if (!window.confirm(`Deactivate ${med.name}?`)) return;
    try {
      await api.delete(`/pharmacy/medicines/${med.id}`);
      showToast(`${med.name} deactivated`, 'info');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not deactivate medicine'), 'danger');
    }
  };

  const handleOrderStatus = async (orderId, status) => {
    try {
      await api.put(`/pharmacy/orders/${orderId}/status`, { status });
      showToast(`Order #${orderId} updated to ${status}`, 'success');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Status update blocked'), 'danger');
    }
  };

  const handleReviewSubstitution = async (orderId, approved) => {
    const notes = window.prompt(
      approved ? 'Pharmacist note for approving substitution:' : 'Reason for rejecting substitution:',
      approved ? 'Verified equivalent ingredient, strength & dosage form' : 'Substitution not suitable'
    );
    if (notes === null) return;
    try {
      await api.put(`/pharmacy/orders/${orderId}/substitution-review`, { approved, notes });
      showToast(`Order #${orderId} substitution ${approved ? 'approved' : 'rejected'}`, approved ? 'success' : 'warning');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Substitution review failed'), 'danger');
    }
  };

  const handleReviewInteraction = async (orderId, approved) => {
    const notes = window.prompt(
      approved ? 'Pharmacist note for approving order after interaction review:' : 'Reason for rejecting order:',
      approved ? 'Reviewed verified interaction; safe to proceed under patient counseling' : 'Unsafe interaction flagged'
    );
    if (notes === null) return;
    try {
      await api.put(`/pharmacy/orders/${orderId}/interaction-review`, { approved, notes });
      showToast(`Order #${orderId} interaction ${approved ? 'approved' : 'rejected'}`, approved ? 'success' : 'warning');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Interaction review failed'), 'danger');
    }
  };

  const handleDownloadOrderBill = async (orderId) => {
    try {
      const res = await api.get(`/pharmacy/orders/${orderId}/bill`, { responseType: 'blob' });
      const url = window.URL.createObjectURL(new Blob([res.data], { type: 'application/pdf' }));
      const link = document.createElement('a');
      link.href = url;
      link.setAttribute('download', `medcare-bill-order-${orderId}.pdf`);
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not download PDF bill'), 'danger');
    }
  };

  const handleOpenRxFile = async (rxId, fileName) => {
    try {
      const res = await api.get(`/pharmacy/prescriptions/${rxId}/file`, { responseType: 'blob' });
      const url = window.URL.createObjectURL(res.data);
      window.open(url, '_blank', 'noopener,noreferrer');
      setTimeout(() => window.URL.revokeObjectURL(url), 60000);
    } catch (err) {
      showToast(extractErrorMessage(err, `Could not open ${fileName}`), 'danger');
    }
  };

  const handleReviewRx = async (rxId, approved) => {
    const notes = window.prompt(
      approved ? 'Optional pharmacist approval note:' : 'Reason for rejection:',
      approved ? 'Verified valid prescription' : 'Image unclear or missing signature'
    );
    if (notes === null) return;
    try {
      await api.put(`/pharmacy/prescriptions/${rxId}/review`, { approved, pharmacistNotes: notes });
      showToast(`Prescription #${rxId} ${approved ? 'approved' : 'rejected'}`, approved ? 'success' : 'warning');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Prescription review failed'), 'danger');
    }
  };

  if (loading && !kpi) return <LoadingSpinner label="Loading your pharmacy console..." />;

  const pharmacy = kpi?.pharmacy;
  const isApprovedActive = pharmacy?.approved && pharmacy?.active;

  return (
    <div className="container-fluid px-0">
      <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
        <div>
          <h4 className="fw-bold mb-1 d-flex align-items-center gap-2 flex-wrap">
            {pharmacy?.name || 'Pharmacy Console'}
            <span className={`badge fs-6 fw-normal ${isApprovedActive ? 'bg-success' : 'bg-warning text-dark'}`}>
              {isApprovedActive ? 'Approved & Active' : 'Pending / Suspended'}
            </span>
          </h4>
          <p className="text-muted small mb-0">
            License: <strong>{pharmacy?.licenseNumber || '—'}</strong> · {pharmacy?.city || '—'}, {pharmacy?.state || '—'} · Scoped strictly to your pharmacy&apos;s medicines, orders &amp; prescriptions.
          </p>
        </div>
        <button type="button" className="btn btn-outline-teal btn-sm" onClick={loadAll}>Refresh</button>
      </div>

      {!isApprovedActive && (
        <div className="alert alert-warning small">
          Your pharmacy is currently pending admin approval or suspended. You can view records, but creating/updating medicines, orders, or prescriptions is disabled.
        </div>
      )}

      <div className="row g-3 mb-4">
        {[
          { label: 'Your Medicines', value: kpi?.totalMedicines ?? 0, icon: <FiBox />, color: '#0284c7' },
          { label: 'Pharmacy Orders', value: kpi?.totalOrders ?? 0, icon: <FiPackage />, color: '#4f46e5' },
          { label: 'Pending Rx Reviews', value: kpi?.pendingRxReviews ?? 0, icon: <FiFileText />, color: '#d97706' },
          { label: 'Low Stock (≤10)', value: kpi?.lowStockCount ?? 0, icon: <FiAlertTriangle />, color: '#dc2626' },
          { label: 'Expiring ≤60 Days', value: kpi?.expiringSoonCount ?? 0, icon: <FiClock />, color: '#b45309' },
        ].map((c) => (
          <div key={c.label} className="col-6 col-md-4 col-xl">
            <div className="mc-card p-3 h-100">
              <div className="d-flex justify-content-between align-items-center mb-1">
                <span className="small text-muted fw-medium">{c.label}</span>
                <span style={{ color: c.color }}>{c.icon}</span>
              </div>
              <div className="fs-4 fw-bold">{c.value}</div>
            </div>
          </div>
        ))}
      </div>

      <ul className="nav nav-pills mb-3 gap-1">
        {[
          { id: 'overview', label: 'Alerts & Overview', icon: <FiAlertTriangle size={14} /> },
          { id: 'medicines', label: `Medicines (${medicines.length})`, icon: <FiBox size={14} /> },
          { id: 'orders', label: `Orders (${orders.length})`, icon: <FiPackage size={14} /> },
          { id: 'prescriptions', label: `Rx Queue (${kpi?.pendingRxReviews ?? 0})`, icon: <FiFileText size={14} /> },
        ].map((t) => (
          <li key={t.id} className="nav-item">
            <button
              type="button"
              className={`nav-link btn-sm d-flex align-items-center gap-1 ${tab === t.id ? 'active bg-teal' : 'text-dark bg-white border'}`}
              style={tab === t.id ? { backgroundColor: '#0f766e' } : undefined}
              onClick={() => setTab(t.id)}
            >
              {t.icon} {t.label}
            </button>
          </li>
        ))}
      </ul>

      {tab === 'overview' && (
        <div className="row g-4">
          <div className="col-lg-6">
            <div className="mc-card p-3 p-md-4 h-100">
              <h6 className="fw-bold text-danger mb-3">Low-Stock &amp; Out-of-Stock (≤10)</h6>
              <div className="table-responsive">
                <table className="table table-sm align-middle small mb-0">
                  <thead className="table-light">
                    <tr><th>Medicine</th><th>Salt</th><th>Stock</th><th>Batch</th></tr>
                  </thead>
                  <tbody>
                    {(kpi?.lowStockAlerts || []).length === 0 ? (
                      <tr><td colSpan={4} className="text-muted text-center py-3">All stocked items are healthy.</td></tr>
                    ) : (
                      kpi.lowStockAlerts.map((m) => (
                        <tr key={m.id}>
                          <td className="fw-semibold">{m.name}</td>
                          <td className="text-muted">{m.activeSalt}</td>
                          <td>
                            <span className={`badge ${m.stockQuantity === 0 ? 'bg-danger' : 'bg-warning text-dark'}`}>
                              {m.stockQuantity === 0 ? 'OUT' : `${m.stockQuantity} left`}
                            </span>
                          </td>
                          <td>{m.batchNumber}</td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
          <div className="col-lg-6">
            <div className="mc-card p-3 p-md-4 h-100">
              <h6 className="fw-bold text-warning mb-3">Expiring Within 60 Days</h6>
              <div className="table-responsive">
                <table className="table table-sm align-middle small mb-0">
                  <thead className="table-light">
                    <tr><th>Medicine</th><th>Batch</th><th>Expiry</th><th>Days Left</th></tr>
                  </thead>
                  <tbody>
                    {(kpi?.expiringSoonAlerts || []).length === 0 ? (
                      <tr><td colSpan={4} className="text-muted text-center py-3">No batches expiring soon.</td></tr>
                    ) : (
                      kpi.expiringSoonAlerts.map((m) => (
                        <tr key={m.id}>
                          <td className="fw-semibold">{m.name}</td>
                          <td>{m.batchNumber}</td>
                          <td>{formatDate(m.expiryDate)}</td>
                          <td><span className="badge bg-warning text-dark">{daysUntil(m.expiryDate)} days</span></td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        </div>
      )}

      {tab === 'medicines' && (
        <div className="mc-card p-3 p-md-4">
          <h6 className="fw-bold mb-3 d-flex align-items-center gap-2">
            <FiPlus /> {editingMedId ? `Edit Medicine #${editingMedId}` : 'Add Medicine to Your Pharmacy'}
          </h6>
          <form onSubmit={handleMedSubmit} className="border rounded-3 p-3 bg-light mb-4">
            <div className="row g-2">
              <div className="col-md-3">
                <label className="form-label small fw-semibold mb-1">Brand Name</label>
                <input className="form-control form-control-sm" required value={medForm.name}
                  onChange={(e) => setMedForm({ ...medForm, name: e.target.value })} />
              </div>
              <div className="col-md-3">
                <label className="form-label small fw-semibold mb-1">Ingredient(s)</label>
                <input className="form-control form-control-sm" required value={medForm.ingredient}
                  onChange={(e) => setMedForm({ ...medForm, ingredient: e.target.value })} />
              </div>
              <div className="col-md-2">
                <label className="form-label small fw-semibold mb-1">Strength</label>
                <input className="form-control form-control-sm" value={medForm.strength}
                  onChange={(e) => setMedForm({ ...medForm, strength: e.target.value })} />
              </div>
              <div className="col-md-2">
                <label className="form-label small fw-semibold mb-1">Dosage Form</label>
                <select className="form-select form-select-sm" value={medForm.dosageForm}
                  onChange={(e) => setMedForm({ ...medForm, dosageForm: e.target.value })}>
                  {['Tablet', 'Capsule', 'Syrup', 'Chewable Tablet', 'Ointment', 'Drops', 'Injection', 'Inhaler'].map((df) => (
                    <option key={df} value={df}>{df}</option>
                  ))}
                </select>
              </div>
              <div className="col-md-2">
                <label className="form-label small fw-semibold mb-1">Expiry Date</label>
                <input type="date" className="form-control form-control-sm" required value={medForm.expiryDate}
                  onChange={(e) => setMedForm({ ...medForm, expiryDate: e.target.value })} />
              </div>
              <div className="col-md-3">
                <label className="form-label small fw-semibold mb-1">Manufacturer</label>
                <input className="form-control form-control-sm" required value={medForm.manufacturer}
                  onChange={(e) => setMedForm({ ...medForm, manufacturer: e.target.value })} />
              </div>
              <div className="col-md-3">
                <label className="form-label small fw-semibold mb-1">Category</label>
                <select className="form-select form-select-sm" value={medForm.category}
                  onChange={(e) => setMedForm({ ...medForm, category: e.target.value })}>
                  {['Pain & Fever', 'Antibiotics', 'Digestive Care', 'Allergy & Cold', 'Cough', 'Vitamins', 'Cardiac Care', 'Diabetes Care', 'First Aid'].map((c) => (
                    <option key={c} value={c}>{c}</option>
                  ))}
                </select>
              </div>
              <div className="col-md-2">
                <label className="form-label small fw-semibold mb-1">Price (₹)</label>
                <input type="number" step="0.01" min="0.01" className="form-control form-control-sm" required value={medForm.price}
                  onChange={(e) => setMedForm({ ...medForm, price: e.target.value })} />
              </div>
              <div className="col-md-2">
                <label className="form-label small fw-semibold mb-1">Stock</label>
                <input type="number" min="0" className="form-control form-control-sm" required value={medForm.stockQuantity}
                  onChange={(e) => setMedForm({ ...medForm, stockQuantity: e.target.value })} />
              </div>
              <div className="col-md-2">
                <label className="form-label small fw-semibold mb-1">Batch #</label>
                <input className="form-control form-control-sm" required value={medForm.batchNumber}
                  onChange={(e) => setMedForm({ ...medForm, batchNumber: e.target.value })} />
              </div>
              <div className="col-md-8">
                <input className="form-control form-control-sm" placeholder="Short description (optional)" value={medForm.description}
                  onChange={(e) => setMedForm({ ...medForm, description: e.target.value })} />
              </div>
              <div className="col-md-2 d-flex align-items-center">
                <div className="form-check">
                  <input className="form-check-input" type="checkbox" id="pharmaRxCheck" checked={medForm.prescriptionRequired}
                    onChange={(e) => setMedForm({ ...medForm, prescriptionRequired: e.target.checked })} />
                  <label className="form-check-label small" htmlFor="pharmaRxCheck">Rx Required</label>
                </div>
              </div>
              <div className="col-md-2 d-flex gap-1 justify-content-end">
                <button type="submit" className="btn btn-teal btn-sm" disabled={!isApprovedActive}>
                  {editingMedId ? 'Save' : 'Add'}
                </button>
                {editingMedId && (
                  <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => { setEditingMedId(null); setMedForm(EMPTY_MED); }}>
                    Cancel
                  </button>
                )}
              </div>
            </div>
          </form>

          <div className="table-responsive">
            <table className="table table-hover align-middle small mb-0">
              <thead className="table-light">
                <tr>
                  <th>Img</th><th>Medicine</th><th>Strength</th><th>Form</th><th>Price</th><th>Stock</th><th>Expiry</th><th>Status</th><th className="text-end">Actions</th>
                </tr>
              </thead>
              <tbody>
                {medicines.map((m) => (
                  <tr key={m.id} className={!m.active ? 'opacity-50' : ''}>
                    <td>
                      <img
                        src={resolveMedicineImage(m)}
                        alt={m.name}
                        className="rounded border"
                        style={{ width: 44, height: 32, objectFit: 'cover' }}
                        onError={(e) => { e.currentTarget.onerror = null; e.currentTarget.src = createMedicineFallbackSvg(m.name, m.category); }}
                      />
                    </td>
                    <td>
                      <div className="fw-semibold">{m.name} {m.rxRequired && <span className="badge bg-danger ms-1">Rx</span>}</div>
                      <div className="text-muted" style={{ fontSize: 11 }}>{m.ingredient || m.activeSalt}</div>
                    </td>
                    <td>{m.strength || '—'}</td>
                    <td>{m.dosageForm}</td>
                    <td className="fw-semibold">{formatCurrency(m.price)}</td>
                    <td>
                      <div className="d-flex align-items-center gap-1">
                        <button
                          type="button"
                          className="btn btn-outline-secondary btn-sm py-0 px-1"
                          disabled={!isApprovedActive || m.stockQuantity <= 0}
                          title="Decrease stock by 1"
                          onClick={() => handleAlterStock(m, -1)}
                        >
                          -
                        </button>
                        <button
                          type="button"
                          className={`badge border-0 ${m.stockQuantity === 0 ? 'bg-danger' : m.stockQuantity <= 10 ? 'bg-warning text-dark' : 'bg-success-subtle text-success-emphasis'}`}
                          style={{ cursor: isApprovedActive ? 'pointer' : 'default' }}
                          disabled={!isApprovedActive}
                          title="Click to set exact stock"
                          onClick={() => handleAlterStock(m, null)}
                        >
                          {m.stockQuantity}
                        </button>
                        <button
                          type="button"
                          className="btn btn-outline-secondary btn-sm py-0 px-1"
                          disabled={!isApprovedActive}
                          title="Increase stock by 1"
                          onClick={() => handleAlterStock(m, 1)}
                        >
                          +
                        </button>
                      </div>
                    </td>
                    <td className="text-nowrap">{formatDate(m.expiryDate)}</td>
                    <td>{m.active ? <span className="badge bg-success">Active</span> : <span className="badge bg-secondary">Inactive</span>}</td>
                    <td className="text-end text-nowrap">
                      <label className="btn btn-outline-secondary btn-sm py-0 px-2 me-1 mb-0" title="Upload Image">
                        <FiImage size={12} />
                        <input type="file" accept="image/*" className="d-none" onChange={(e) => handleQuickImageUpload(m.id, e.target.files?.[0])} />
                      </label>
                      <button
                        type="button"
                        className="btn btn-outline-teal btn-sm py-0 px-2 me-1"
                        onClick={() => {
                          setEditingMedId(m.id);
                          setMedForm({
                            name: m.name,
                            ingredient: m.ingredient || m.activeSalt || '',
                            strength: m.strength || '',
                            activeSalt: m.activeSalt || '',
                            manufacturer: m.manufacturer,
                            category: m.category,
                            dosageForm: m.dosageForm,
                            description: m.description || '',
                            price: m.price,
                            stockQuantity: m.stockQuantity,
                            prescriptionRequired: Boolean(m.prescriptionRequired ?? m.rxRequired),
                            batchNumber: m.batchNumber,
                            expiryDate: m.expiryDate,
                            active: m.active,
                          });
                        }}
                      >
                        <FiEdit2 size={12} />
                      </button>
                      {m.active && (
                        <button type="button" className="btn btn-outline-danger btn-sm py-0 px-2" onClick={() => handleSoftDelete(m)}>
                          <FiTrash2 size={12} />
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'orders' && (
        <div className="mc-card p-3 p-md-4">
          <h6 className="fw-bold mb-3">Orders Containing Your Pharmacy&apos;s Medicines</h6>
          <div className="table-responsive">
            <table className="table table-hover align-middle small mb-0">
              <thead className="table-light">
                <tr><th>Order #</th><th>Customer</th><th>Date</th><th>Total</th><th>Reviews</th><th>Status</th><th>Bill</th><th>Update</th></tr>
              </thead>
              <tbody>
                {orders.length === 0 ? (
                  <tr><td colSpan={8} className="text-center text-muted py-4">No orders yet for your pharmacy.</td></tr>
                ) : (
                  orders.map((o) => (
                    <tr key={o.id}>
                      <td className="fw-semibold">#{o.id}</td>
                      <td>
                        <div>{o.userName}</div>
                        <div className="text-muted" style={{ fontSize: 11 }}>{o.userEmail}</div>
                      </td>
                      <td>{formatDateTime(o.createdAt)}</td>
                      <td>
                        <div className="fw-semibold">{formatCurrency(o.totalAmount)}</div>
                        <span className="badge bg-warning-subtle text-warning-emphasis" style={{ fontSize: 10 }}>
                          {o.paymentStatus || 'UNPAID'}
                        </span>
                      </td>
                      <td>
                        <div className="d-flex flex-column gap-1">
                          {o.requiresRxApproval && (
                            <span className={`badge ${o.prescriptionApproved ? 'bg-success' : 'bg-warning text-dark'}`}>
                              {o.prescriptionApproved ? 'Rx Approved' : 'Awaiting Rx'}
                            </span>
                          )}
                          {o.requiresSubstitutionApproval && (
                            <div className="d-flex align-items-center gap-1 flex-wrap">
                              <span className={`badge ${o.substitutionApproved ? 'bg-success' : o.substitutionReviewed ? 'bg-danger' : 'bg-warning text-dark'}`}>
                                {o.substitutionApproved ? 'Sub OK' : o.substitutionReviewed ? 'Sub Rejected' : 'Sub Review'}
                              </span>
                              {!o.substitutionReviewed && o.status === 'PLACED' && (
                                <>
                                  <button type="button" className="btn btn-success btn-sm py-0 px-1" style={{ fontSize: 10 }} onClick={() => handleReviewSubstitution(o.id, true)}>Approve</button>
                                  <button type="button" className="btn btn-danger btn-sm py-0 px-1" style={{ fontSize: 10 }} onClick={() => handleReviewSubstitution(o.id, false)}>Reject</button>
                                </>
                              )}
                            </div>
                          )}
                          {o.requiresInteractionReview && (
                            <div className="d-flex align-items-center gap-1 flex-wrap">
                              <span className={`badge ${o.interactionApproved ? 'bg-success' : o.interactionReviewed ? 'bg-danger' : 'bg-danger-subtle text-danger-emphasis'}`}>
                                {o.interactionApproved ? 'Interaction OK' : o.interactionReviewed ? 'Rejected' : 'Interaction'}
                              </span>
                              {!o.interactionReviewed && o.status === 'PLACED' && (
                                <>
                                  <button type="button" className="btn btn-success btn-sm py-0 px-1" style={{ fontSize: 10 }} onClick={() => handleReviewInteraction(o.id, true)}>Approve</button>
                                  <button type="button" className="btn btn-danger btn-sm py-0 px-1" style={{ fontSize: 10 }} onClick={() => handleReviewInteraction(o.id, false)}>Reject</button>
                                </>
                              )}
                            </div>
                          )}
                          {!o.requiresRxApproval && !o.requiresSubstitutionApproval && !o.requiresInteractionReview && 'N/A'}
                        </div>
                      </td>
                      <td><StatusBadge status={o.status} /></td>
                      <td>
                        <button type="button" className="btn btn-outline-teal btn-sm py-0 px-2 text-nowrap" onClick={() => handleDownloadOrderBill(o.id)}>
                          <FiDownload size={12} className="me-1" /> PDF
                        </button>
                      </td>
                      <td>
                        <select
                          className="form-select form-select-sm"
                          style={{ minWidth: 145 }}
                          value={o.status}
                          disabled={!isApprovedActive || o.status === 'CANCELLED' || o.status === 'DELIVERED'}
                          onChange={(e) => handleOrderStatus(o.id, e.target.value)}
                        >
                          {ORDER_STATUSES.map((st) => (
                            <option key={st} value={st}>{st}</option>
                          ))}
                        </select>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'prescriptions' && (
        <div className="mc-card p-3 p-md-4">
          <h6 className="fw-bold mb-3">Prescription Review Queue (Your Pharmacy Orders)</h6>
          <div className="table-responsive">
            <table className="table table-hover align-middle small mb-0">
              <thead className="table-light">
                <tr><th>ID</th><th>Customer</th><th>File</th><th>Uploaded</th><th>Status</th><th>Notes</th><th className="text-end">Action</th></tr>
              </thead>
              <tbody>
                {prescriptions.length === 0 ? (
                  <tr><td colSpan={7} className="text-center text-muted py-4">No prescriptions linked to your pharmacy orders.</td></tr>
                ) : (
                  prescriptions.map((rx) => (
                    <tr key={rx.id}>
                      <td className="fw-semibold">#{rx.id}</td>
                      <td>
                        <div>{rx.userName}</div>
                        <div className="text-muted" style={{ fontSize: 11 }}>{rx.userEmail}</div>
                      </td>
                      <td>
                        <button type="button" className="btn btn-link btn-sm p-0 text-teal" onClick={() => handleOpenRxFile(rx.id, rx.originalFileName)}>
                          {rx.originalFileName}
                        </button>
                      </td>
                      <td>{formatDateTime(rx.uploadedAt)}</td>
                      <td>
                        <span className={`badge ${!rx.reviewed ? 'bg-warning text-dark' : rx.approved ? 'bg-success' : 'bg-danger'}`}>
                          {!rx.reviewed ? 'Pending' : rx.approved ? 'Approved' : 'Rejected'}
                        </span>
                      </td>
                      <td>{rx.pharmacistNotes || '—'}</td>
                      <td className="text-end text-nowrap">
                        <button type="button" className="btn btn-success btn-sm py-0 px-2 me-1" disabled={!isApprovedActive} onClick={() => handleReviewRx(rx.id, true)}>
                          <FiCheck size={12} /> Approve
                        </button>
                        <button type="button" className="btn btn-danger btn-sm py-0 px-2" disabled={!isApprovedActive} onClick={() => handleReviewRx(rx.id, false)}>
                          <FiX size={12} /> Reject
                        </button>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
