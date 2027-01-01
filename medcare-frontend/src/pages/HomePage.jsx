import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  FiGrid,
  FiMessageSquare,
  FiShield,
  FiRepeat,
  FiSearch,
  FiArrowRight,
  FiCheckCircle,
  FiFileText,
  FiX,
} from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';
import MedicineCard from '../components/MedicineCard.jsx';
import LoadingSpinner from '../components/LoadingSpinner.jsx';
import { useAuth } from '../context/AuthContext.jsx';

export default function HomePage() {
  const { isAuthenticated } = useAuth();
  const [medicines, setMedicines] = useState([]);
  const [categories, setCategories] = useState([]);
  const [selectedCat, setSelectedCat] = useState('');
  const [query, setQuery] = useState('');
  const [aiStatus, setAiStatus] = useState(null);
  const [loading, setLoading] = useState(true);
  const [apiError, setApiError] = useState('');

  useEffect(() => {
    api.get('/ai/status')
      .then((res) => {
        if (res.data && typeof res.data === 'object') setAiStatus(res.data);
      })
      .catch(() => null);
    api.get('/medicines/categories')
      .then((res) => setCategories(Array.isArray(res.data) ? res.data : []))
      .catch(() => setCategories([]));
  }, []);

  useEffect(() => {
    let active = true;
    const params = {};
    if (query.trim()) params.q = query.trim();
    if (selectedCat) params.category = selectedCat;
    setLoading(true);
    const t = setTimeout(() => {
      api.get('/medicines', { params })
        .then((res) => {
          if (!active) return;
          setMedicines(Array.isArray(res.data) ? res.data : []);
          setApiError('');
        })
        .catch((err) => {
          if (!active) return;
          setMedicines([]);
          setApiError(extractErrorMessage(err, 'Unable to load medicines from backend API.'));
        })
        .finally(() => {
          if (active) setLoading(false);
        });
    }, 180);
    return () => {
      active = false;
      clearTimeout(t);
    };
  }, [query, selectedCat]);

  const showingFiltered = Boolean(query.trim() || selectedCat);

  return (
    <div className="container-fluid px-0">
      {apiError && (
        <div className="alert alert-warning py-2 px-3 small d-flex align-items-center justify-content-between mb-3" role="alert">
          <span><strong>Backend Not Connected:</strong> {apiError}</span>
        </div>
      )}
      {/* Hero Banner */}
      <div className="mc-hero p-4 p-md-5 text-white mb-4 mc-fade-in">
        <div className="mc-hero-orb" style={{ width: 280, height: 280, top: -90, right: -60 }} />
        <div className="mc-hero-orb" style={{ width: 200, height: 200, bottom: -80, left: '30%' }} />

        <div className="row align-items-center g-4 position-relative">
          <div className="col-lg-8">
            <div className="d-inline-flex align-items-center gap-2 mc-hero-pill rounded-pill px-3 py-1 small fw-semibold mb-3">
              <FiShield size={14} />
              Licensed Digital Pharmacy · {aiStatus?.mode === 'GEMINI_LIVE' ? 'Gemini AI Live' : 'Live Inventory Mode'}
            </div>
            <h1 className="fw-bold mb-2 display-6">Your Smart, Safe Online Pharmacy</h1>
            <p className="mb-4 opacity-90 fs-6" style={{ maxWidth: 600 }}>
              Search genuine OTC &amp; prescription medicines, instantly compare lower-cost same-salt generics,
              scan prescriptions, and verify cart safety before checkout.
            </p>

            <div className="mc-hero-search d-flex align-items-center gap-2" style={{ maxWidth: 590 }}>
              <span className="ps-2 text-teal d-flex"><FiSearch size={19} /></span>
              <input
                type="text"
                className="form-control border-0 shadow-none bg-transparent"
                placeholder="Search Dolo 650, Paracetamol, Azithromycin, Vitamins..."
                value={query}
                onChange={(e) => setQuery(e.target.value)}
              />
              {query && (
                <button
                  type="button"
                  className="btn btn-sm btn-link text-muted p-1"
                  onClick={() => setQuery('')}
                  aria-label="Clear search"
                >
                  <FiX />
                </button>
              )}
              <Link to="/medicines" className="btn btn-teal btn-sm px-3 py-2 text-nowrap">
                Explore All
              </Link>
            </div>
          </div>

          <div className="col-lg-4">
            <div className="row g-2">
              <div className="col-6">
                <div className="mc-glass-stat text-center">
                  <div className="fs-4 fw-bold">20+</div>
                  <div className="small opacity-85">Live SKUs</div>
                </div>
              </div>
              <div className="col-6">
                <div className="mc-glass-stat text-center">
                  <div className="fs-4 fw-bold">9</div>
                  <div className="small opacity-85">Categories</div>
                </div>
              </div>
              <div className="col-12 d-flex flex-column gap-2 mt-2">
                <Link
                  to={isAuthenticated ? '/ai-assistant' : '/login'}
                  className="btn btn-light text-teal fw-semibold py-2 d-flex align-items-center justify-content-center gap-2 rounded-3 shadow-sm text-nowrap"
                >
                  <FiMessageSquare />
                  {isAuthenticated ? 'AI Assistant & Rx' : 'Try AI Assistant & Cart'}
                </Link>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Trust Features Strip */}
      <div className="row g-3 mb-4">
        {[
          { icon: <FiCheckCircle size={20} />, title: 'Genuine Medicines', desc: 'Batch-tracked inventory with 60-day expiry alerts.', color: '#059669' },
          { icon: <FiRepeat size={20} />, title: 'Same-Salt Savings', desc: 'Compare affordable generic substitutes instantly.', color: '#0f766e' },
          { icon: <FiFileText size={20} />, title: 'Pharmacist Rx Check', desc: 'Upload prescriptions for safe pharmacist review.', color: '#0284c7' },
          { icon: <FiShield size={20} />, title: 'AI Safety Guard', desc: 'Detects duplicate salts & risky NSAID combos.', color: '#7c3aed' },
        ].map((f) => (
          <div key={f.title} className="col-6 col-xl-3">
            <div className="mc-card p-3 h-100 d-flex align-items-start gap-3">
              <div
                className="rounded-3 p-2 flex-shrink-0 d-flex"
                style={{ background: `${f.color}18`, color: f.color }}
              >
                {f.icon}
              </div>
              <div>
                <h6 className="fw-bold mb-1 small">{f.title}</h6>
                <p className="text-muted mb-0" style={{ fontSize: '0.78rem', lineHeight: 1.4 }}>{f.desc}</p>
              </div>
            </div>
          </div>
        ))}
      </div>

      {/* Category Filter Pills */}
      <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
        <h5 className="fw-bold mb-0">
          {showingFiltered
            ? selectedCat
              ? `${selectedCat}${query.trim() ? ` · "${query.trim()}"` : ''}`
              : `Search Results for "${query.trim()}"`
            : 'Featured Medicines'}
        </h5>
        <Link to="/medicines" className="btn btn-outline-teal btn-sm d-inline-flex align-items-center gap-1">
          Full Catalog <FiArrowRight />
        </Link>
      </div>

      <div className="mc-chip-bar mb-3">
        <button
          type="button"
          className={`mc-chip ${selectedCat === '' ? 'active' : ''}`}
          onClick={() => setSelectedCat('')}
        >
          All Categories
        </button>
        {categories.map((cat) => (
          <button
            key={cat}
            type="button"
            className={`mc-chip ${selectedCat === cat ? 'active' : ''}`}
            onClick={() => setSelectedCat(selectedCat === cat ? '' : cat)}
          >
            {cat}
          </button>
        ))}
      </div>

      {/* Live Medicines Grid */}
      {loading ? (
        <LoadingSpinner label="Loading live medicine catalog..." />
      ) : medicines.length === 0 ? (
        <div className="mc-card p-5 text-center text-muted">
          No medicines matched your filter. Try clearing your search or choosing another category.
        </div>
      ) : (
        <div className="row g-3 mb-4">
          {(showingFiltered ? medicines : medicines.slice(0, 8)).map((med) => (
            <div key={med.id} className="col-12 col-sm-6 col-xl-4 col-xxl-3">
              <MedicineCard medicine={med} />
            </div>
          ))}
        </div>
      )}

      {/* AI Assistant Callout */}
      <div className="mc-ai-callout p-4 d-flex flex-wrap align-items-center justify-content-between gap-3">
        <div className="d-flex align-items-start gap-3">
          <div className="rounded-4 bg-white text-teal p-3 shadow-sm d-flex">
            <FiMessageSquare size={26} />
          </div>
          <div>
            <h5 className="fw-bold mb-1">Need help checking stock or scanning a prescription?</h5>
            <p className="small text-muted mb-0">
              Try the Med-Care AI Assistant for live inventory answers, same-salt alternatives, and safe duplicate-salt checks.
            </p>
          </div>
        </div>
        <Link to={isAuthenticated ? '/ai-assistant' : '/login'} className="btn btn-teal px-4 py-2 d-inline-flex align-items-center gap-2">
          <FiGrid size={16} />
          {isAuthenticated ? 'Launch AI Assistant' : 'Sign In to Try AI'}
        </Link>
      </div>
    </div>
  );
}
