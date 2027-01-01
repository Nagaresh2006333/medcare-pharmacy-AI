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
  FiShield,
  FiTrash2,
  FiUsers,
  FiX,
} from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';
import { useToast } from '../context/ToastContext.jsx';
import { formatCurrency, formatDate, formatDateTime, daysUntil } from '../utils/format.js';
import { resolveMedicineImage, createMedicineFallbackSvg } from '../utils/image.js';
import StatusBadge from '../components/StatusBadge.jsx';
import LoadingSpinner from '../components/LoadingSpinner.jsx';

const ORDER_STATUSES = ['PLACED', 'CONFIRMED', 'PACKED', 'SHIPPED', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED'];
const INTERACTION_SEVERITIES = ['LOW', 'MODERATE', 'HIGH', 'CRITICAL'];

const EMPTY_INTERACTION = {
  ingredientA: '',
  ingredientB: '',
  severity: 'HIGH',
  warningText: '',
  source: '',
  active: true,
};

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

export default function AdminDashboardPage() {
  const { showToast } = useToast();
  const [tab, setTab] = useState('overview');
  const [loading, setLoading] = useState(true);

  const [kpi, setKpi] = useState(null);
  const [medicines, setMedicines] = useState([]);
  const [orders, setOrders] = useState([]);
  const [prescriptions, setPrescriptions] = useState([]);
  const [users, setUsers] = useState([]);
  const [interactions, setInteractions] = useState([]);
  const [pharmacies, setPharmacies] = useState([]);
  const [pharmacyForm, setPharmacyForm] = useState({
    name: '',
    licenseNumber: '',
    phone: '',
    address: '',
    city: '',
    state: '',
    pincode: '',
    pharmacistName: '',
    pharmacistEmail: '',
    pharmacistPassword: '',
  });
  const [savingPharmacy, setSavingPharmacy] = useState(false);

  const [editingMedId, setEditingMedId] = useState(null);
  const [medForm, setMedForm] = useState(EMPTY_MED);
  const [medImageFile, setMedImageFile] = useState(null);
  const [savingMed, setSavingMed] = useState(false);

  const [editingIntId, setEditingIntId] = useState(null);
  const [intForm, setIntForm] = useState(EMPTY_INTERACTION);
  const [savingInt, setSavingInt] = useState(false);

  const loadAll = () => {
    setLoading(true);
    Promise.all([
      api.get('/admin/dashboard'),
      api.get('/admin/medicines'),
      api.get('/admin/orders'),
      api.get('/admin/prescriptions'),
      api.get('/admin/users'),
      api.get('/admin/interactions'),
      api.get('/admin/pharmacies'),
    ])
      .then(([d, m, o, p, u, ix, ph]) => {
        setKpi(d.data);
        setMedicines(m.data || []);
        setOrders(o.data || []);
        setPrescriptions(p.data || []);
        setUsers(u.data || []);
        setInteractions(ix.data || []);
        setPharmacies(ph.data || []);
      })
      .catch((err) => showToast(extractErrorMessage(err, 'Failed to load admin console'), 'danger'))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadAll();
  }, []);

  const handleMedSubmit = async (e) => {
    e.preventDefault();
    setSavingMed(true);
    try {
      const composedSalt = medForm.strength?.trim()
        ? `${medForm.ingredient.trim()} ${medForm.strength.trim()}`
        : medForm.ingredient.trim();
      const payload = {
        ...medForm,
        ingredient: medForm.ingredient.trim(),
        strength: medForm.strength.trim(),
        activeSalt: composedSalt,
        prescriptionRequired: Boolean(medForm.prescriptionRequired),
        rxRequired: Boolean(medForm.prescriptionRequired),
        price: Number(medForm.price),
        stockQuantity: Number(medForm.stockQuantity),
      };
      const res = editingMedId
        ? await api.put(`/admin/medicines/${editingMedId}`, payload)
        : await api.post('/admin/medicines', payload);

      if (medImageFile) {
        const fd = new FormData();
        fd.append('image', medImageFile);
        await api.post(`/admin/medicines/${res.data.id}/image`, fd, {
          headers: { 'Content-Type': 'multipart/form-data' },
        });
      }

      showToast(editingMedId ? 'Medicine updated' : 'Medicine added to catalog', 'success');
      setMedForm(EMPTY_MED);
      setEditingMedId(null);
      setMedImageFile(null);
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not save medicine'), 'danger');
    } finally {
      setSavingMed(false);
    }
  };

  const handleQuickImageUpload = async (medId, file) => {
    if (!file) return;
    try {
      const fd = new FormData();
      fd.append('image', file);
      await api.post(`/admin/medicines/${medId}/image`, fd, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      showToast('Medicine image uploaded', 'success');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Image upload failed'), 'danger');
    }
  };

  const handleSoftDelete = async (med) => {
    if (!window.confirm(`Soft-delete ${med.name}? It will be hidden from the active catalog.`)) return;
    try {
      await api.delete(`/admin/medicines/${med.id}`);
      showToast(`${med.name} marked inactive`, 'info');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Delete failed'), 'danger');
    }
  };

  const handleOrderStatus = async (orderId, status) => {
    try {
      await api.put(`/admin/orders/${orderId}/status`, { status });
      showToast(`Order #${orderId} updated to ${status}`, 'success');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Status update failed'), 'danger');
    }
  };

  const handleViewPrescriptionFile = async (prescription) => {
    try {
      const res = await api.get(`/prescriptions/${prescription.id}/file`, {
        responseType: 'blob',
      });
      const blobUrl = URL.createObjectURL(res.data);
      window.open(blobUrl, '_blank', 'noopener,noreferrer');
      setTimeout(() => URL.revokeObjectURL(blobUrl), 60_000);
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not open prescription file securely'), 'danger');
    }
  };

  const handleReviewSubstitution = async (orderId, approved) => {
    const notes = window.prompt(
      approved ? 'Pharmacist approval note for substitution:' : 'Reason for rejecting substitution:',
      approved ? 'Approved exact-match generic substitute' : 'Substitution not clinically appropriate'
    );
    if (notes === null) return;
    try {
      await api.put(`/admin/orders/${orderId}/substitution-review`, { approved, notes });
      showToast(
        `Order #${orderId} substitution ${approved ? 'approved' : 'rejected (order cancelled & stock restored)'}`,
        approved ? 'success' : 'warning'
      );
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Substitution review failed'), 'danger');
    }
  };

  const handleReviewInteraction = async (orderId, approved) => {
    const notes = window.prompt(
      approved ? 'Pharmacist approval note after interaction review:' : 'Reason for rejecting order due to interaction:',
      approved ? 'Reviewed with customer / prescriber' : 'Clinically serious interaction — order held'
    );
    if (notes === null) return;
    try {
      await api.put(`/admin/orders/${orderId}/interaction-review`, { approved, notes });
      showToast(
        `Order #${orderId} interaction review ${approved ? 'approved' : 'rejected (order cancelled & stock restored)'}`,
        approved ? 'success' : 'warning'
      );
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Interaction review failed'), 'danger');
    }
  };

  const handleInteractionSubmit = async (e) => {
    e.preventDefault();
    setSavingInt(true);
    try {
      if (editingIntId) {
        await api.put(`/admin/interactions/${editingIntId}`, intForm);
        showToast('Verified interaction entry updated', 'success');
      } else {
        await api.post('/admin/interactions', intForm);
        showToast('Verified interaction entry added', 'success');
      }
      setIntForm(EMPTY_INTERACTION);
      setEditingIntId(null);
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not save interaction entry'), 'danger');
    } finally {
      setSavingInt(false);
    }
  };

  const handleDeleteInteraction = async (id) => {
    if (!window.confirm('Delete this verified interaction entry?')) return;
    try {
      await api.delete(`/admin/interactions/${id}`);
      showToast('Interaction entry deleted', 'info');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not delete interaction entry'), 'danger');
    }
  };

  const handleDownloadOrderBill = async (orderId) => {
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
    }
  };

  const handleCreatePharmacy = async (e) => {
    e.preventDefault();
    setSavingPharmacy(true);
    try {
      await api.post('/admin/pharmacies', { ...pharmacyForm, approved: true });
      showToast('Pharmacy and pharmacist account created', 'success');
      setPharmacyForm({
        name: '',
        licenseNumber: '',
        phone: '',
        address: '',
        city: '',
        state: '',
        pincode: '',
        pharmacistName: '',
        pharmacistEmail: '',
        pharmacistPassword: '',
      });
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not create pharmacy'), 'danger');
    } finally {
      setSavingPharmacy(false);
    }
  };

  const handleTogglePharmacyApproval = async (ph) => {
    const nextApproved = !(ph.approved && ph.active);
    try {
      await api.put(`/admin/pharmacies/${ph.id}/approval`, { approved: nextApproved, active: nextApproved });
      showToast(`${ph.name} ${nextApproved ? 'approved & activated' : 'suspended'}`, nextApproved ? 'success' : 'warning');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not update pharmacy status'), 'danger');
    }
  };

  const handleReviewRx = async (rxId, approved) => {
    const notes = window.prompt(
      approved ? 'Optional pharmacist approval note:' : 'Reason for rejection:',
      approved ? 'Verified valid prescription' : 'Image unclear or missing doctor signature'
    );
    if (notes === null) return;
    try {
      await api.put(`/admin/prescriptions/${rxId}/review`, {
        approved,
        pharmacistNotes: notes,
      });
      showToast(`Prescription #${rxId} ${approved ? 'approved' : 'rejected'} (linked orders updated)`, approved ? 'success' : 'warning');
      loadAll();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Review failed'), 'danger');
    }
  };

  if (loading && !kpi) return <LoadingSpinner label="Loading pharmacist admin console..." />;

  const kpiCards = [
    { label: 'Total Revenue', value: formatCurrency(kpi?.totalRevenue), icon: <FiPackage />, color: '#0f766e' },
    { label: 'Active Medicines', value: kpi?.totalMedicines ?? 0, icon: <FiBox />, color: '#0284c7' },
    { label: 'Total Orders', value: kpi?.totalOrders ?? 0, icon: <FiPackage />, color: '#4f46e5' },
    { label: 'Pending Rx Reviews', value: kpi?.pendingRxReviews ?? 0, icon: <FiFileText />, color: '#d97706' },
    { label: 'Low Stock (≤10)', value: kpi?.lowStockCount ?? 0, icon: <FiAlertTriangle />, color: '#dc2626' },
    { label: 'Expiring ≤60 Days', value: kpi?.expiringSoonCount ?? 0, icon: <FiClock />, color: '#b45309' },
  ];

  return (
    <div className="container-fluid px-0">
      <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
        <div>
          <h4 className="fw-bold mb-1">Admin &amp; Pharmacist Console</h4>
          <p className="text-muted small mb-0">Live inventory KPIs, expiry alerts, prescription review queue, and order management.</p>
        </div>
        <button type="button" className="btn btn-outline-teal btn-sm" onClick={loadAll}>Refresh Data</button>
      </div>

      <div className="row g-3 mb-4">
        {kpiCards.map((c) => (
          <div key={c.label} className="col-6 col-md-4 col-xl-2">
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
          { id: 'interactions', label: `Interactions (${interactions.length})`, icon: <FiShield size={14} /> },
          { id: 'pharmacies', label: `Pharmacies (${pharmacies.length})`, icon: <FiBox size={14} /> },
          { id: 'users', label: `Users (${users.length})`, icon: <FiUsers size={14} /> },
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
              <h6 className="fw-bold text-danger mb-3 d-flex align-items-center gap-2">
                <FiAlertTriangle /> Low-Stock &amp; Out-of-Stock Alerts (≤10 units)
              </h6>
              <div className="table-responsive">
                <table className="table table-sm align-middle small mb-0">
                  <thead className="table-light">
                    <tr><th>Medicine</th><th>Salt</th><th>Stock</th><th>Batch</th></tr>
                  </thead>
                  <tbody>
                    {(kpi?.lowStockAlerts || []).map((m) => (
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
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </div>

          <div className="col-lg-6">
            <div className="mc-card p-3 p-md-4 h-100">
              <h6 className="fw-bold text-warning mb-3 d-flex align-items-center gap-2">
                <FiClock /> Batches Expiring Within 60 Days
              </h6>
              <div className="table-responsive">
                <table className="table table-sm align-middle small mb-0">
                  <thead className="table-light">
                    <tr><th>Medicine</th><th>Batch</th><th>Expiry Date</th><th>Days Left</th></tr>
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
          <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
            <h6 className="fw-bold mb-0">All Medicines Across Partner Pharmacies (Read-Only Oversight)</h6>
            <span className="badge bg-info-subtle text-info-emphasis">Managed by Pharmacists</span>
          </div>
          <div className="alert alert-light border small text-muted py-2 mb-3">
            Adding, deleting, and altering medicines or stock is controlled exclusively by each pharmacy&apos;s <strong>Pharmacist (`ROLE_PHARMACIST`)</strong>.
          </div>

          <div className="table-responsive">
            <table className="table table-hover align-middle small">
              <thead className="table-light">
                <tr>
                  <th>Image</th>
                  <th>Name / Ingredient(s)</th>
                  <th>Pharmacy</th>
                  <th>Strength</th>
                  <th>Form</th>
                  <th>Price</th>
                  <th>Stock</th>
                  <th>Expiry</th>
                  <th>Status</th>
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
                        style={{ width: 48, height: 34, objectFit: 'cover' }}
                        onError={(e) => {
                          e.currentTarget.onerror = null;
                          e.currentTarget.src = createMedicineFallbackSvg(m.name, m.category);
                        }}
                      />
                    </td>
                    <td>
                      <div className="fw-semibold">{m.name} {(m.prescriptionRequired ?? m.rxRequired) && <span className="badge bg-danger ms-1">Rx</span>}</div>
                      <div className="text-muted" style={{ fontSize: 11 }}>{m.ingredient || m.activeSalt}</div>
                    </td>
                    <td className="text-nowrap">{m.pharmacyName || '—'}</td>
                    <td className="text-nowrap">{m.strength || '—'}</td>
                    <td className="text-nowrap">{m.dosageForm}</td>
                    <td className="fw-semibold">{formatCurrency(m.price)}</td>
                    <td>
                      <span className={`badge ${m.stockQuantity === 0 ? 'bg-danger' : m.stockQuantity <= 10 ? 'bg-warning text-dark' : 'bg-success-subtle text-success-emphasis'}`}>
                        {m.stockQuantity}
                      </span>
                    </td>
                    <td className="text-nowrap">{formatDate(m.expiryDate)}</td>
                    <td>{m.active ? <span className="badge bg-success">Active</span> : <span className="badge bg-secondary">Inactive</span>}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'orders' && (
        <div className="mc-card p-3 p-md-4">
          <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
            <h6 className="fw-bold mb-0">All Customer Orders (Read-Only Oversight)</h6>
            <span className="badge bg-info-subtle text-info-emphasis">Controlled by Pharmacists</span>
          </div>
          <div className="alert alert-light border small text-muted py-2 mb-3">
            Order status updates, substitution approvals, and interaction reviews are controlled exclusively by <strong>Pharmacists (`ROLE_PHARMACIST`)</strong>.
          </div>
          <div className="table-responsive">
            <table className="table table-hover align-middle small mb-0">
              <thead className="table-light">
                <tr>
                  <th>Order #</th>
                  <th>Customer</th>
                  <th>Date</th>
                  <th>Total</th>
                  <th>Reviews</th>
                  <th>Status</th>
                  <th>Bill</th>
                </tr>
              </thead>
              <tbody>
                {orders.map((o) => (
                  <tr key={o.id}>
                    <td className="fw-semibold">#{o.id}</td>
                    <td>
                      <div>{o.userName}</div>
                      <div className="text-muted" style={{ fontSize: 11 }}>{o.userEmail}</div>
                    </td>
                    <td>{formatDateTime(o.createdAt)}</td>
                    <td className="fw-semibold">
                      <div>{formatCurrency(o.totalAmount)}</div>
                      <span className="badge bg-warning-subtle text-warning-emphasis border border-warning-subtle" style={{ fontSize: 10 }}>
                        {o.paymentStatus || 'UNPAID'}
                      </span>
                    </td>
                    <td>
                      <div className="d-flex flex-column gap-1">
                        {o.requiresRxApproval && (
                          <span className={`badge ${o.prescriptionApproved ? 'bg-success' : 'bg-warning text-dark'}`}>
                            {o.prescriptionApproved ? 'Rx Approved' : 'Awaiting Rx Review'}
                          </span>
                        )}
                        {o.requiresSubstitutionApproval && (
                          <span className={`badge ${o.substitutionApproved ? 'bg-success' : o.substitutionReviewed ? 'bg-danger' : 'bg-warning text-dark'}`}>
                            {o.substitutionApproved ? 'Sub Approved' : o.substitutionReviewed ? 'Sub Rejected' : 'Awaiting Sub Approval'}
                          </span>
                        )}
                        {o.requiresInteractionReview && (
                          <span className={`badge ${o.interactionApproved ? 'bg-success' : o.interactionReviewed ? 'bg-danger' : 'bg-danger-subtle text-danger-emphasis'}`}>
                            {o.interactionApproved ? 'Interaction OK' : o.interactionReviewed ? 'Interaction Rejected' : 'Interaction Review'}
                          </span>
                        )}
                        {!o.requiresRxApproval && !o.requiresSubstitutionApproval && !o.requiresInteractionReview && 'N/A'}
                      </div>
                    </td>
                    <td><StatusBadge status={o.status} /></td>
                    <td>
                      <button
                        type="button"
                        className="btn btn-outline-teal btn-sm py-0 px-2 text-nowrap"
                        onClick={() => handleDownloadOrderBill(o.id)}
                        title="Download unpaid PDF bill"
                      >
                        <FiDownload size={12} className="me-1" /> PDF Bill
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'prescriptions' && (
        <div className="mc-card p-3 p-md-4">
          <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
            <h6 className="fw-bold mb-0">Prescriptions (Read-Only Oversight)</h6>
            <span className="badge bg-info-subtle text-info-emphasis">Reviewed by Pharmacists</span>
          </div>
          <div className="alert alert-light border small text-muted py-2 mb-3">
            Approving or rejecting prescriptions is controlled exclusively by <strong>Pharmacists (`ROLE_PHARMACIST`)</strong>.
          </div>
          {prescriptions.length === 0 ? (
            <div className="text-center py-4 text-muted small">No prescriptions uploaded yet.</div>
          ) : (
            <div className="table-responsive">
              <table className="table table-hover align-middle small mb-0">
                <thead className="table-light">
                  <tr>
                    <th>ID</th>
                    <th>Customer</th>
                    <th>File</th>
                    <th>AI Summary</th>
                    <th>Status</th>
                    <th>Notes</th>
                  </tr>
                </thead>
                <tbody>
                  {prescriptions.map((p) => (
                    <tr key={p.id}>
                      <td className="fw-semibold">#{p.id}</td>
                      <td>
                        <div>{p.userName}</div>
                        <div className="text-muted" style={{ fontSize: 11 }}>{p.userEmail}</div>
                      </td>
                      <td>
                        <button
                          type="button"
                          className="btn btn-link btn-sm p-0 text-teal fw-semibold text-decoration-none"
                          onClick={() => handleViewPrescriptionFile(p)}
                        >
                          {p.originalFileName}
                        </button>
                      </td>
                      <td style={{ maxWidth: 320 }} className="small text-muted">{p.aiExtractedSummary || '—'}</td>
                      <td>
                        {!p.reviewed ? (
                          <span className="badge bg-warning text-dark">Pending Review</span>
                        ) : p.approved ? (
                          <span className="badge bg-success">Approved</span>
                        ) : (
                          <span className="badge bg-danger">Rejected</span>
                        )}
                      </td>
                      <td className="small text-muted">{p.pharmacistNotes || '—'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {tab === 'interactions' && (
        <div className="mc-card p-3 p-md-4">
          <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
            <h6 className="fw-bold mb-0 d-flex align-items-center gap-2">
              <FiShield className="text-teal" /> Verified Ingredient-Pair Interactions Table
            </h6>
            <span className="badge bg-light text-dark border">HIGH &amp; CRITICAL → Pharmacist Review</span>
          </div>
          <p className="small text-muted mb-3">
            Enter only verified ingredient pairs with citations. Med-Care never invents or pre-populates interaction data. Orders with no table match are never labelled safe.
          </p>

          <form onSubmit={handleInteractionSubmit} className="border rounded-3 p-3 bg-light mb-4">
            <div className="row g-2">
              <div className="col-md-3">
                <label className="form-label small fw-semibold mb-1">Ingredient A</label>
                <input className="form-control form-control-sm" placeholder="e.g. Ingredient A" required value={intForm.ingredientA}
                  onChange={(e) => setIntForm({ ...intForm, ingredientA: e.target.value })} />
              </div>
              <div className="col-md-3">
                <label className="form-label small fw-semibold mb-1">Ingredient B</label>
                <input className="form-control form-control-sm" placeholder="e.g. Ingredient B" required value={intForm.ingredientB}
                  onChange={(e) => setIntForm({ ...intForm, ingredientB: e.target.value })} />
              </div>
              <div className="col-md-2">
                <label className="form-label small fw-semibold mb-1">Severity</label>
                <select className="form-select form-select-sm" value={intForm.severity}
                  onChange={(e) => setIntForm({ ...intForm, severity: e.target.value })}>
                  {INTERACTION_SEVERITIES.map((sev) => (
                    <option key={sev} value={sev}>{sev}</option>
                  ))}
                </select>
              </div>
              <div className="col-md-4">
                <label className="form-label small fw-semibold mb-1">Source / Citation</label>
                <input className="form-control form-control-sm" placeholder="e.g. Official label / Pharmacopoeia" required value={intForm.source}
                  onChange={(e) => setIntForm({ ...intForm, source: e.target.value })} />
              </div>
              <div className="col-md-9">
                <label className="form-label small fw-semibold mb-1">Warning Text</label>
                <input className="form-control form-control-sm" placeholder="Verified clinical warning message" required value={intForm.warningText}
                  onChange={(e) => setIntForm({ ...intForm, warningText: e.target.value })} />
              </div>
              <div className="col-md-3 d-flex align-items-end pb-1">
                <div className="form-check form-switch">
                  <input className="form-check-input" type="checkbox" id="intActiveChk" checked={Boolean(intForm.active)}
                    onChange={(e) => setIntForm({ ...intForm, active: e.target.checked })} />
                  <label className="form-check-label small fw-semibold" htmlFor="intActiveChk">Active Rule</label>
                </div>
              </div>
            </div>
            <div className="mt-3 d-flex gap-2">
              <button type="submit" className="btn btn-teal btn-sm" disabled={savingInt}>
                {savingInt ? 'Saving...' : editingIntId ? 'Update Interaction' : 'Add Verified Interaction'}
              </button>
              {editingIntId && (
                <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => { setEditingIntId(null); setIntForm(EMPTY_INTERACTION); }}>
                  Cancel
                </button>
              )}
            </div>
          </form>

          {interactions.length === 0 ? (
            <div className="alert alert-light border text-center small text-muted py-4 mb-0">
              No verified interaction entries yet. Add your verified ingredient pairs above — Med-Care intentionally ships with zero invented interaction data.
            </div>
          ) : (
            <div className="table-responsive">
              <table className="table table-hover align-middle small mb-0">
                <thead className="table-light">
                  <tr>
                    <th>Ingredient Pair</th>
                    <th>Severity</th>
                    <th>Warning Text</th>
                    <th>Source</th>
                    <th>Status</th>
                    <th className="text-end">Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {interactions.map((ix) => (
                    <tr key={ix.id} className={!ix.active ? 'opacity-50' : ''}>
                      <td className="fw-semibold text-nowrap">{ix.ingredientA} + {ix.ingredientB}</td>
                      <td>
                        <span className={`badge ${ix.severity === 'CRITICAL' || ix.severity === 'HIGH' ? 'bg-danger' : ix.severity === 'MODERATE' ? 'bg-warning text-dark' : 'bg-info text-dark'}`}>
                          {ix.severity}
                        </span>
                      </td>
                      <td style={{ maxWidth: 320 }}>{ix.warningText}</td>
                      <td className="text-muted">{ix.source}</td>
                      <td>{ix.active ? <span className="badge bg-success">Active</span> : <span className="badge bg-secondary">Inactive</span>}</td>
                      <td className="text-end text-nowrap">
                        <button
                          type="button"
                          className="btn btn-outline-teal btn-sm py-0 px-2 me-1"
                          onClick={() => {
                            setEditingIntId(ix.id);
                            setIntForm({
                              ingredientA: ix.ingredientA,
                              ingredientB: ix.ingredientB,
                              severity: ix.severity,
                              warningText: ix.warningText,
                              source: ix.source,
                              active: ix.active,
                            });
                          }}
                        >
                          <FiEdit2 size={12} />
                        </button>
                        <button type="button" className="btn btn-outline-danger btn-sm py-0 px-2" onClick={() => handleDeleteInteraction(ix.id)}>
                          <FiTrash2 size={12} />
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {tab === 'pharmacies' && (
        <div className="mc-card p-3 p-md-4">
          <h6 className="fw-bold mb-3">Partner Pharmacies &amp; Approval Queue</h6>
          <form onSubmit={handleCreatePharmacy} className="border rounded-3 p-3 bg-light mb-4">
            <div className="small fw-semibold text-teal mb-2">Create Pharmacy &amp; Pharmacist Login (Admin-Controlled)</div>
            <div className="row g-2">
              <div className="col-md-4">
                <input className="form-control form-control-sm" placeholder="Pharmacy Name *" required value={pharmacyForm.name}
                  onChange={(e) => setPharmacyForm({ ...pharmacyForm, name: e.target.value })} />
              </div>
              <div className="col-md-4">
                <input className="form-control form-control-sm" placeholder="License Number *" required value={pharmacyForm.licenseNumber}
                  onChange={(e) => setPharmacyForm({ ...pharmacyForm, licenseNumber: e.target.value })} />
              </div>
              <div className="col-md-4">
                <input className="form-control form-control-sm" placeholder="Phone" value={pharmacyForm.phone}
                  onChange={(e) => setPharmacyForm({ ...pharmacyForm, phone: e.target.value })} />
              </div>
              <div className="col-md-5">
                <input className="form-control form-control-sm" placeholder="Street Address" value={pharmacyForm.address}
                  onChange={(e) => setPharmacyForm({ ...pharmacyForm, address: e.target.value })} />
              </div>
              <div className="col-md-3">
                <input className="form-control form-control-sm" placeholder="City" value={pharmacyForm.city}
                  onChange={(e) => setPharmacyForm({ ...pharmacyForm, city: e.target.value })} />
              </div>
              <div className="col-md-2">
                <input className="form-control form-control-sm" placeholder="State" value={pharmacyForm.state}
                  onChange={(e) => setPharmacyForm({ ...pharmacyForm, state: e.target.value })} />
              </div>
              <div className="col-md-2">
                <input className="form-control form-control-sm" placeholder="Pincode" value={pharmacyForm.pincode}
                  onChange={(e) => setPharmacyForm({ ...pharmacyForm, pincode: e.target.value })} />
              </div>
              <div className="col-md-4">
                <input className="form-control form-control-sm" placeholder="Pharmacist Full Name *" required value={pharmacyForm.pharmacistName}
                  onChange={(e) => setPharmacyForm({ ...pharmacyForm, pharmacistName: e.target.value })} />
              </div>
              <div className="col-md-4">
                <input type="email" className="form-control form-control-sm" placeholder="Pharmacist Login Email *" required value={pharmacyForm.pharmacistEmail}
                  onChange={(e) => setPharmacyForm({ ...pharmacyForm, pharmacistEmail: e.target.value })} />
              </div>
              <div className="col-md-3">
                <input type="password" className="form-control form-control-sm" placeholder="Temp Password (8+ chars) *" required value={pharmacyForm.pharmacistPassword}
                  onChange={(e) => setPharmacyForm({ ...pharmacyForm, pharmacistPassword: e.target.value })} />
              </div>
              <div className="col-md-1 d-grid">
                <button type="submit" className="btn btn-teal btn-sm" disabled={savingPharmacy}>
                  {savingPharmacy ? '...' : 'Add'}
                </button>
              </div>
            </div>
          </form>

          <div className="table-responsive">
            <table className="table table-hover align-middle small mb-0">
              <thead className="table-light">
                <tr>
                  <th>Pharmacy</th><th>License #</th><th>Location</th><th>Medicines</th><th>Pharmacists</th><th>Status</th><th className="text-end">Action</th>
                </tr>
              </thead>
              <tbody>
                {pharmacies.map((ph) => {
                  const activeApproved = ph.approved && ph.active;
                  return (
                    <tr key={ph.id}>
                      <td className="fw-semibold">{ph.name}</td>
                      <td><code>{ph.licenseNumber}</code></td>
                      <td>{ph.city || '—'}, {ph.state || '—'}</td>
                      <td>{ph.medicineCount}</td>
                      <td>{ph.pharmacistCount}</td>
                      <td>
                        <span className={`badge ${activeApproved ? 'bg-success' : 'bg-warning text-dark'}`}>
                          {activeApproved ? 'Approved' : 'Suspended'}
                        </span>
                      </td>
                      <td className="text-end">
                        <button
                          type="button"
                          className={`btn btn-sm py-0 px-2 ${activeApproved ? 'btn-outline-danger' : 'btn-success'}`}
                          onClick={() => handleTogglePharmacyApproval(ph)}
                        >
                          {activeApproved ? 'Suspend' : 'Approve'}
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === 'users' && (
        <div className="mc-card p-3 p-md-4">
          <h6 className="fw-bold mb-3">Registered Users (No Password Hashes Exposed)</h6>
          <div className="table-responsive">
            <table className="table table-hover align-middle small mb-0">
              <thead className="table-light">
                <tr><th>ID</th><th>Name</th><th>Email</th><th>Role</th><th>Pharmacy</th><th>Joined</th></tr>
              </thead>
              <tbody>
                {users.map((u) => (
                  <tr key={u.id}>
                    <td>#{u.id}</td>
                    <td className="fw-semibold">{u.name}</td>
                    <td>{u.email}</td>
                    <td>
                      <span className={`badge ${u.role === 'ROLE_ADMIN' ? 'bg-primary' : u.role === 'ROLE_PHARMACIST' ? 'bg-info text-dark' : 'bg-teal-soft'}`}>
                        {u.role}
                      </span>
                    </td>
                    <td className="text-muted">{u.pharmacy?.name || '—'}</td>
                    <td>{formatDateTime(u.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
