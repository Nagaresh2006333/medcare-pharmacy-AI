import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { FiTrash2, FiPlus, FiMinus, FiUpload, FiCheckCircle, FiShoppingBag, FiAlertTriangle } from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';
import { useCart } from '../context/CartContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { formatCurrency } from '../utils/format.js';
import SafetyBanner from '../components/SafetyBanner.jsx';

const EMPTY_ADDR = { fullName: '', phone: '', street: '', city: '', state: '', pincode: '' };

export default function CartCheckoutPage() {
  const { cart, refreshCart, updateQuantity, removeItem, clearCartState } = useCart();
  const { showToast } = useToast();
  const navigate = useNavigate();

  const [safety, setSafety] = useState(null);
  const [orderOverlap, setOrderOverlap] = useState(null);
  const [interactionCheck, setInteractionCheck] = useState(null);
  const [showOverlapModal, setShowOverlapModal] = useState(false);
  const [addresses, setAddresses] = useState([]);
  const [selectedAddressId, setSelectedAddressId] = useState('');
  const [showNewAddr, setShowNewAddr] = useState(false);
  const [addrForm, setAddrForm] = useState(EMPTY_ADDR);

  const [prescriptions, setPrescriptions] = useState([]);
  const [selectedRxId, setSelectedRxId] = useState('');
  const [uploadingRx, setUploadingRx] = useState(false);

  const [paymentMethod, setPaymentMethod] = useState('COD');
  const [placing, setPlacing] = useState(false);

  useEffect(() => {
    refreshCart();
    api.get('/address').then((res) => {
      const list = res.data || [];
      setAddresses(list);
      if (list.length > 0) setSelectedAddressId(String(list[0].id));
    }).catch(() => {});
    api.get('/prescriptions').then((res) => {
      const list = res.data || [];
      setPrescriptions(list);
      if (list.length > 0) setSelectedRxId(String(list[0].id));
    }).catch(() => {});
  }, [refreshCart]);

  useEffect(() => {
    if (!cart.items?.length) {
      setSafety(null);
      setOrderOverlap(null);
      setInteractionCheck(null);
      return;
    }
    const ids = cart.items.map((i) => i.medicine.id);
    api.post('/ai/safety-check', { medicineIds: ids })
      .then((res) => setSafety(res.data))
      .catch(() => setSafety(null));
    api.get('/orders/check-ingredient-overlap')
      .then((res) => setOrderOverlap(res.data))
      .catch(() => setOrderOverlap(null));
    api.get('/orders/check-interactions')
      .then((res) => setInteractionCheck(res.data))
      .catch(() => setInteractionCheck(null));
  }, [cart.items]);

  const handleSaveAddress = async (e) => {
    e.preventDefault();
    try {
      const res = await api.post('/address', addrForm);
      const next = [res.data, ...addresses];
      setAddresses(next);
      setSelectedAddressId(String(res.data.id));
      setAddrForm(EMPTY_ADDR);
      setShowNewAddr(false);
      showToast('Delivery address saved', 'success');
    } catch (err) {
      showToast(extractErrorMessage(err, 'Invalid address details'), 'danger');
    }
  };

  const handleUploadRx = async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploadingRx(true);
    try {
      const formData = new FormData();
      formData.append('file', file);
      const res = await api.post('/prescriptions', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      setPrescriptions((prev) => [res.data, ...prev]);
      setSelectedRxId(String(res.data.id));
      showToast('Prescription uploaded & attached', 'success');
    } catch (err) {
      showToast(extractErrorMessage(err, 'Prescription upload failed'), 'danger');
    } finally {
      setUploadingRx(false);
      e.target.value = '';
    }
  };

  const executeOrderPlacement = async () => {
    setShowOverlapModal(false);
    setPlacing(true);
    try {
      const res = await api.post('/orders', {
        addressId: Number(selectedAddressId),
        prescriptionId: selectedRxId ? Number(selectedRxId) : null,
        paymentMethod,
      });
      clearCartState();
      showToast(`Order #${res.data.id} placed successfully!`, 'success');
      navigate('/orders');
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not place order'), 'danger');
    } finally {
      setPlacing(false);
    }
  };

  const handlePlaceOrder = async () => {
    if (!selectedAddressId) {
      showToast('Please select or add a delivery address', 'warning');
      return;
    }
    if (cart.requiresRxPrescription && !selectedRxId) {
      showToast('Rx item in cart requires a valid prescription upload', 'warning');
      return;
    }
    if (orderOverlap?.hasOverlap) {
      setShowOverlapModal(true);
      return;
    }
    await executeOrderPlacement();
  };

  if (!cart.items?.length) {
    return (
      <div className="mc-card p-5 text-center">
        <FiShoppingBag size={42} className="text-muted mb-2" />
        <h5 className="fw-bold mb-1">Your cart is empty</h5>
        <p className="text-muted small mb-3">Add medicines from the catalog or AI Assistant to continue.</p>
        <Link to="/medicines" className="btn btn-teal">Browse Medicines</Link>
      </div>
    );
  }

  return (
    <div className="container-fluid px-0">
      <h4 className="fw-bold mb-3">Cart &amp; Checkout</h4>

      <SafetyBanner safety={safety} />

      {interactionCheck && (
        <div
          className={`alert ${
            interactionCheck.requiresPharmacistReview
              ? 'alert-danger border-danger'
              : interactionCheck.hasMatches
                ? 'alert-warning border-warning'
                : 'alert-secondary border'
          } rounded-3 shadow-sm mb-3`}
          role="alert"
        >
          <div className="d-flex align-items-center justify-content-between flex-wrap gap-2 mb-1">
            <div className="fw-bold d-flex align-items-center gap-2">
              <FiAlertTriangle size={17} />
              <span>Verified Ingredient Interaction Check</span>
            </div>
            <span className="badge bg-dark text-white small">
              {interactionCheck.totalRulesChecked} DB rule(s) checked
            </span>
          </div>
          <p className="small mb-0">{interactionCheck.notice}</p>
          {interactionCheck.matches?.length > 0 && (
            <ul className="small mt-2 mb-0 ps-3">
              {interactionCheck.matches.map((m) => (
                <li key={m.interactionId} className="mb-1">
                  <span className={`badge me-1 ${m.serious ? 'bg-danger' : 'bg-warning text-dark'}`}>{m.severity}</span>
                  <strong>{m.ingredientA} + {m.ingredientB}:</strong> {m.warningText}{' '}
                  <span className="text-muted">(Source: {m.source} · Items: {m.matchedMedicines.join(', ')})</span>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}

      {orderOverlap?.hasOverlap && (
        <div className="alert alert-warning border border-warning rounded-3 shadow-sm mb-3" role="alert">
          <div className="d-flex align-items-center justify-content-between flex-wrap gap-2 mb-2">
            <div className="d-flex align-items-center gap-2 fw-bold">
              <FiAlertTriangle size={18} />
              <span>Duplicate Ingredient Warning (Pending / Confirmed Orders)</span>
            </div>
            <span className="badge bg-dark text-white small">Deterministic Rule Check</span>
          </div>
          <p className="small mb-2">
            One or more medicines in your cart share active ingredient(s) with your other pending or confirmed orders. Please review before confirming:
          </p>
          <ul className="small mb-0 ps-3">
            {orderOverlap.warnings.map((w, idx) => (
              <li key={idx} className="mb-1">
                <strong>{w.ingredient}</strong>: {w.message}
              </li>
            ))}
          </ul>
        </div>
      )}

      {showOverlapModal && (
        <div
          className="position-fixed top-0 start-0 w-100 h-100 d-flex align-items-center justify-content-center p-3"
          style={{ background: 'rgba(15, 23, 42, 0.55)', zIndex: 1080 }}
        >
          <div className="mc-card p-4 shadow-lg" style={{ maxWidth: 540, width: '100%' }}>
            <div className="d-flex align-items-center gap-2 text-warning fw-bold fs-5 mb-2">
              <FiAlertTriangle size={22} />
              <span>Confirm Order with Shared Ingredient?</span>
            </div>
            <p className="small text-muted mb-2">
              Your cart shares ingredient(s) with existing pending or confirmed orders:
            </p>
            <ul className="small ps-3 mb-3">
              {orderOverlap?.warnings?.map((w, idx) => (
                <li key={idx} className="mb-1">
                  <strong>{w.ingredient}</strong> — cart [{w.cartMedicines.join(', ')}] overlaps with Order #{w.existingOrderId} ({w.existingOrderStatus}) [{w.existingOrderMedicines.join(', ')}]
                </li>
              ))}
            </ul>
            <div className="d-flex justify-content-end gap-2">
              <button type="button" className="btn btn-outline-secondary btn-sm px-3" onClick={() => setShowOverlapModal(false)}>
                Review Cart
              </button>
              <button type="button" className="btn btn-teal btn-sm px-3" onClick={executeOrderPlacement} disabled={placing}>
                {placing ? 'Confirming...' : 'I Understand, Confirm Order'}
              </button>
            </div>
          </div>
        </div>
      )}

      <div className="row g-4">
        <div className="col-lg-8">
          <div className="mc-card p-3 p-md-4 mb-4">
            <h6 className="fw-bold mb-3">Cart Items ({cart.totalItems})</h6>
            {cart.items.map((item) => (
              <div key={item.id} className="d-flex flex-wrap align-items-center justify-content-between gap-3 py-3 border-bottom">
                <div className="flex-grow-1">
                  <div className="d-flex align-items-center gap-2 flex-wrap">
                    <span className="fw-bold">{item.medicine.name}</span>
                    {item.medicine.rxRequired && <span className="badge bg-danger">Rx</span>}
                    {item.substitutedFromMedicineName && (
                      <span className="badge bg-warning text-dark">
                        Substitute for {item.substitutedFromMedicineName} · Pharmacist Approval Required
                      </span>
                    )}
                  </div>
                  <div className="small text-muted">{item.medicine.activeSalt}</div>
                  <div className="small text-teal fw-medium">{formatCurrency(item.medicine.price)} each</div>
                </div>

                <div className="d-flex align-items-center gap-2">
                  <button
                    type="button"
                    className="btn btn-outline-secondary btn-sm"
                    disabled={item.quantity <= 1}
                    onClick={() => updateQuantity(item.id, item.quantity - 1)}
                  >
                    <FiMinus size={12} />
                  </button>
                  <span className="fw-semibold px-2">{item.quantity}</span>
                  <button
                    type="button"
                    className="btn btn-outline-secondary btn-sm"
                    disabled={item.quantity >= item.medicine.stockQuantity}
                    onClick={() => updateQuantity(item.id, item.quantity + 1)}
                  >
                    <FiPlus size={12} />
                  </button>
                </div>

                <div className="fw-bold text-end" style={{ minWidth: 90 }}>
                  {formatCurrency(item.lineTotal)}
                </div>

                <button type="button" className="btn btn-outline-danger btn-sm" onClick={() => removeItem(item.id)} aria-label="Remove">
                  <FiTrash2 size={14} />
                </button>
              </div>
            ))}
          </div>

          <div className="mc-card p-3 p-md-4 mb-4">
            <div className="d-flex justify-content-between align-items-center mb-3">
              <h6 className="fw-bold mb-0">Delivery Address</h6>
              <button type="button" className="btn btn-outline-teal btn-sm" onClick={() => setShowNewAddr((s) => !s)}>
                {showNewAddr ? 'Cancel' : '+ Add Address'}
              </button>
            </div>

            {showNewAddr && (
              <form onSubmit={handleSaveAddress} className="border rounded-3 p-3 bg-light mb-3">
                <div className="row g-2">
                  <div className="col-md-6">
                    <input className="form-control form-control-sm" placeholder="Full Name" required value={addrForm.fullName}
                      onChange={(e) => setAddrForm({ ...addrForm, fullName: e.target.value })} />
                  </div>
                  <div className="col-md-6">
                    <input className="form-control form-control-sm" placeholder="10-digit Phone" required pattern="\d{10}" value={addrForm.phone}
                      onChange={(e) => setAddrForm({ ...addrForm, phone: e.target.value })} />
                  </div>
                  <div className="col-12">
                    <input className="form-control form-control-sm" placeholder="Street, Flat, Landmark (., - allowed)" required value={addrForm.street}
                      onChange={(e) => setAddrForm({ ...addrForm, street: e.target.value })} />
                  </div>
                  <div className="col-md-4">
                    <input className="form-control form-control-sm" placeholder="City" required value={addrForm.city}
                      onChange={(e) => setAddrForm({ ...addrForm, city: e.target.value })} />
                  </div>
                  <div className="col-md-4">
                    <input className="form-control form-control-sm" placeholder="State" required value={addrForm.state}
                      onChange={(e) => setAddrForm({ ...addrForm, state: e.target.value })} />
                  </div>
                  <div className="col-md-4">
                    <input className="form-control form-control-sm" placeholder="6-digit Pincode" required pattern="\d{6}" value={addrForm.pincode}
                      onChange={(e) => setAddrForm({ ...addrForm, pincode: e.target.value })} />
                  </div>
                </div>
                <button type="submit" className="btn btn-teal btn-sm mt-2">Save Address</button>
              </form>
            )}

            {addresses.length === 0 ? (
              <div className="small text-muted">No saved addresses yet. Click "+ Add Address" above.</div>
            ) : (
              <div className="row g-2">
                {addresses.map((a) => (
                  <div key={a.id} className="col-md-6">
                    <label
                      className={`d-block border rounded-3 p-3 cursor-pointer h-100 ${
                        selectedAddressId === String(a.id) ? 'border-success bg-success-subtle bg-opacity-25' : ''
                      }`}
                    >
                      <div className="d-flex align-items-start gap-2">
                        <input
                          type="radio"
                          name="deliveryAddr"
                          checked={selectedAddressId === String(a.id)}
                          onChange={() => setSelectedAddressId(String(a.id))}
                        />
                        <div className="small">
                          <div className="fw-bold">{a.fullName} · {a.phone}</div>
                          <div>{a.street}</div>
                          <div className="text-muted">{a.city}, {a.state} - {a.pincode}</div>
                        </div>
                      </div>
                    </label>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>

        <div className="col-lg-4">
          <div className="mc-card p-3 p-md-4 mb-3">
            <h6 className="fw-bold mb-2">
              Prescription Attachment{' '}
              {cart.requiresRxPrescription ? <span className="badge bg-danger ms-1">Required</span> : <span className="badge bg-light text-muted border ms-1">Optional</span>}
            </h6>
            <p className="small text-muted mb-2">
              {cart.requiresRxPrescription
                ? 'One or more medicines require a valid doctor prescription before dispatch.'
                : 'No Rx items in your cart, or attach a prescription for pharmacist verification.'}
            </p>

            {prescriptions.length > 0 && (
              <select className="form-select form-select-sm mb-2" value={selectedRxId} onChange={(e) => setSelectedRxId(e.target.value)}>
                <option value="">-- Select uploaded prescription --</option>
                {prescriptions.map((p) => (
                  <option key={p.id} value={p.id}>
                    #{p.id} · {p.originalFileName} ({p.reviewed ? (p.approved ? 'Approved' : 'Rejected') : 'Pending'})
                  </option>
                ))}
              </select>
            )}

            <label className="btn btn-outline-teal btn-sm w-100 d-flex align-items-center justify-content-center gap-1">
              <FiUpload size={14} />
              {uploadingRx ? 'Uploading...' : 'Upload New Prescription'}
              <input type="file" accept=".png,.jpg,.jpeg,.webp,.pdf" className="d-none" onChange={handleUploadRx} disabled={uploadingRx} />
            </label>
          </div>

          <div className="mc-card p-3 p-md-4">
            <h6 className="fw-bold mb-3">Order Summary</h6>
            <div className="d-flex justify-content-between small mb-2">
              <span className="text-muted">Subtotal ({cart.totalItems} items)</span>
              <span>{formatCurrency(cart.totalAmount)}</span>
            </div>
            <div className="d-flex justify-content-between small mb-2">
              <span className="text-muted">Delivery Fee</span>
              <span className="text-success fw-semibold">FREE</span>
            </div>
            <hr />
            <div className="d-flex justify-content-between fw-bold fs-5 mb-3">
              <span>Total</span>
              <span className="text-teal">{formatCurrency(cart.totalAmount)}</span>
            </div>

            <div className="mb-3">
              <label className="form-label small fw-semibold">Payment Method</label>
              <select className="form-select form-select-sm" value={paymentMethod} onChange={(e) => setPaymentMethod(e.target.value)}>
                <option value="COD">Cash on Delivery (COD)</option>
                <option value="UPI_SIM">Simulated UPI Payment</option>
                <option value="CARD_SIM">Simulated Card Payment</option>
              </select>
            </div>

            <button
              type="button"
              className="btn btn-teal w-100 py-2 d-flex align-items-center justify-content-center gap-2"
              disabled={placing}
              onClick={handlePlaceOrder}
            >
              <FiCheckCircle size={17} />
              {placing ? 'Placing Order...' : 'Confirm & Place Order'}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
