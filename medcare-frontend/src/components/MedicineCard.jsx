import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  FiShoppingCart,
  FiRepeat,
  FiChevronDown,
  FiChevronUp,
  FiMinus,
  FiPlus,
} from 'react-icons/fi';
import api from '../api/client.js';
import { formatCurrency, daysUntil } from '../utils/format.js';
import { createMedicineFallbackSvg, resolveMedicineImage } from '../utils/image.js';
import { useAuth } from '../context/AuthContext.jsx';
import { useCart } from '../context/CartContext.jsx';
import { useToast } from '../context/ToastContext.jsx';

export default function MedicineCard({ medicine, compact = false }) {
  const { isAuthenticated } = useAuth();
  const { addToCart } = useCart();
  const { showToast } = useToast();
  const navigate = useNavigate();

  const [qty, setQty] = useState(1);
  const [adding, setAdding] = useState(false);
  const [showSubs, setShowSubs] = useState(false);
  const [subs, setSubs] = useState(null);
  const [subsLoading, setSubsLoading] = useState(false);

  const inStock = medicine.stockQuantity > 0;
  const lowStock = inStock && medicine.stockQuantity <= 10;
  const expiryDays = daysUntil(medicine.expiryDate);
  const expiringSoon = expiryDays !== null && expiryDays <= 60;

  const handleAdd = async (targetMed = medicine, quantity = qty, substitutedFromId = null) => {
    if (!isAuthenticated) {
      showToast('Please sign in to add items to your cart', 'info');
      navigate('/login');
      return;
    }
    setAdding(true);
    await addToCart(targetMed.id, quantity, targetMed.name, substitutedFromId);
    setAdding(false);
  };

  const toggleSubstitutes = async () => {
    if (!showSubs && subs === null) {
      setSubsLoading(true);
      try {
        const res = await api.get(`/medicines/${medicine.id}/substitutes`);
        setSubs(res.data.substitutes || []);
      } catch {
        setSubs([]);
      } finally {
        setSubsLoading(false);
      }
    }
    setShowSubs((prev) => !prev);
  };

  return (
    <div className="mc-card mc-card-hover mc-fade-in p-3 h-100 d-flex flex-column">
      {!compact && (
        <div className="mc-med-img-wrap">
          <img
            src={resolveMedicineImage(medicine)}
            alt={medicine.name}
            className="mc-med-img"
            loading="lazy"
            onError={(e) => {
              e.currentTarget.onerror = null;
              e.currentTarget.src = createMedicineFallbackSvg(medicine.name, medicine.category);
            }}
          />
          <span
            className={`badge mc-badge-overlay position-absolute top-0 start-0 m-2 ${
              medicine.rxRequired ? 'bg-danger' : 'bg-success'
            }`}
          >
            {medicine.rxRequired ? 'Rx Required' : 'OTC'}
          </span>
          {expiringSoon && (
            <span className="badge mc-badge-overlay bg-warning text-dark position-absolute top-0 end-0 m-2">
              Exp {expiryDays}d
            </span>
          )}
        </div>
      )}

      <div className="d-flex justify-content-between align-items-start gap-2 mb-1">
        <h6 className="fw-bold mb-0 lh-sm">{medicine.name}</h6>
        <span className="fw-bold text-teal text-nowrap fs-6">{formatCurrency(medicine.price)}</span>
      </div>

      <div className="small text-muted mb-2" style={{ fontSize: '0.8rem' }}>
        {medicine.ingredient || medicine.activeSalt}
        {medicine.strength && medicine.strength !== 'Standard' && medicine.ingredient && (
          <span className="text-secondary"> · {medicine.strength}</span>
        )}
      </div>

      <div className="d-flex flex-wrap gap-1 mb-2">
        <span className="badge bg-light text-dark border fw-medium" style={{ fontSize: '0.7rem' }}>
          {medicine.category}
        </span>
        <span className="badge bg-light text-secondary border fw-medium" style={{ fontSize: '0.7rem' }}>
          {medicine.dosageForm}
        </span>
        {medicine.pharmacyName && (
          <span className="badge bg-teal-soft fw-medium" style={{ fontSize: '0.68rem' }}>
            {medicine.pharmacyName}
          </span>
        )}
        {compact && (
          <span className={`badge ${medicine.rxRequired ? 'bg-danger' : 'bg-success'}`} style={{ fontSize: '0.7rem' }}>
            {medicine.rxRequired ? 'Rx' : 'OTC'}
          </span>
        )}
      </div>

      {!compact && medicine.description && (
        <p className="small text-secondary mb-2 flex-grow-1" style={{ fontSize: '0.8rem', lineHeight: 1.45 }}>
          {medicine.description}
        </p>
      )}

      <div className="mb-3">
        {!inStock ? (
          <span className="mc-stock-pill bg-danger-subtle text-danger-emphasis">
            <span className="mc-stock-dot bg-danger" /> Out of Stock
          </span>
        ) : lowStock ? (
          <span className="mc-stock-pill bg-warning-subtle text-warning-emphasis">
            <span className="mc-stock-dot bg-warning" /> Low Stock · {medicine.stockQuantity} left
          </span>
        ) : (
          <span className="mc-stock-pill bg-success-subtle text-success-emphasis">
            <span className="mc-stock-dot bg-success" /> In Stock · {medicine.stockQuantity} units
          </span>
        )}
      </div>

      <div className="d-flex align-items-center gap-2 mt-auto">
        {inStock && (
          <div className="mc-qty-stepper" aria-label="Quantity stepper">
            <button
              type="button"
              disabled={qty <= 1}
              onClick={() => setQty((q) => Math.max(1, q - 1))}
              aria-label="Decrease quantity"
            >
              <FiMinus size={12} />
            </button>
            <span>{qty}</span>
            <button
              type="button"
              disabled={qty >= medicine.stockQuantity}
              onClick={() => setQty((q) => Math.min(medicine.stockQuantity, q + 1))}
              aria-label="Increase quantity"
            >
              <FiPlus size={12} />
            </button>
          </div>
        )}
        <button
          type="button"
          className="btn btn-teal btn-sm flex-grow-1 py-2 d-flex align-items-center justify-content-center gap-1 text-nowrap"
          disabled={!inStock || adding}
          onClick={() => handleAdd(medicine, qty)}
        >
          <FiShoppingCart size={14} />
          {inStock ? (adding ? 'Adding...' : 'Add to Cart') : 'Unavailable'}
        </button>
      </div>

      {!compact && (
        <div className="mt-2 pt-2 border-top">
          <button
            type="button"
            className="btn btn-link btn-sm p-0 text-teal text-decoration-none d-flex align-items-center gap-1 fw-semibold w-100 justify-content-between"
            onClick={toggleSubstitutes}
          >
            <span className="d-inline-flex align-items-center gap-1 text-nowrap">
              <FiRepeat size={13} />
              View Substitutes
            </span>
            {showSubs ? <FiChevronUp size={15} /> : <FiChevronDown size={15} />}
          </button>

          {showSubs && (
            <div className="mt-2 p-2 rounded-3 small border" style={{ background: '#f8fafc' }}>
              {subsLoading ? (
                <span className="text-muted">Checking exact DB matches...</span>
              ) : subs && subs.length > 0 ? (
                <>
                  <div className="text-muted mb-2 pb-1 border-bottom" style={{ fontSize: '0.68rem' }}>
                    Cheaper · In Stock · Unexpired · Exact match — <strong>Pharmacist approval required</strong>
                  </div>
                  {subs.map((s) => {
                    const savings = Number(medicine.price) - Number(s.price);
                    return (
                      <div
                        key={s.id}
                        className="d-flex align-items-center justify-content-between gap-2 py-2 border-bottom"
                      >
                        <div>
                          <div className="fw-semibold d-flex align-items-center gap-1 flex-wrap">
                            <span>{s.name}</span>
                            {savings > 0 && (
                              <span className="badge bg-success-subtle text-success-emphasis" style={{ fontSize: '0.65rem' }}>
                                Save {formatCurrency(savings)}
                              </span>
                            )}
                          </div>
                          <div className="text-muted" style={{ fontSize: '0.72rem' }}>
                            {formatCurrency(s.price)} · {s.stockQuantity} in stock · Exp {s.expiryDate}
                          </div>
                        </div>
                        <button
                          type="button"
                          className="btn btn-outline-teal btn-sm py-1 px-2 text-nowrap"
                          onClick={() => handleAdd(s, 1, medicine.id)}
                        >
                          + Substitute
                        </button>
                      </div>
                    );
                  })}
                </>
              ) : (
                <span className="text-muted">No cheaper, in-stock, unexpired exact matches (same ingredients, strength &amp; form).</span>
              )}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
