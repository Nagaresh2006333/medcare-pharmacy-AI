import { useEffect, useState } from 'react';
import { FiSearch, FiFilter, FiChevronLeft, FiChevronRight, FiRotateCcw } from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';
import { useToast } from '../context/ToastContext.jsx';
import MedicineCard from '../components/MedicineCard.jsx';
import LoadingSpinner from '../components/LoadingSpinner.jsx';

export default function MedicinesPage() {
  const { showToast } = useToast();

  const [medicines, setMedicines] = useState([]);
  const [categories, setCategories] = useState([]);

  const [query, setQuery] = useState('');
  const [category, setCategory] = useState('');
  const [minPrice, setMinPrice] = useState('');
  const [maxPrice, setMaxPrice] = useState('');
  const [rxFilter, setRxFilter] = useState('all');
  const [inStockOnly, setInStockOnly] = useState(false);
  const [sortOption, setSortOption] = useState('name:asc');

  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(8);
  const [pageMeta, setPageMeta] = useState({
    page: 0,
    size: 8,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  });
  const [loading, setLoading] = useState(true);
  const [apiError, setApiError] = useState('');

  useEffect(() => {
    api.get('/medicines/categories')
      .then((res) => setCategories(Array.isArray(res.data) ? res.data : []))
      .catch(() => setCategories([]));
  }, []);

  // Reset to first page whenever any filter or sort changes
  useEffect(() => {
    setPage(0);
  }, [query, category, minPrice, maxPrice, rxFilter, inStockOnly, sortOption, pageSize]);

  useEffect(() => {
    let active = true;
    const [sortBy, sortDir] = sortOption.split(':');
    const params = { page, size: pageSize, sortBy, sortDir };

    if (query.trim()) params.q = query.trim();
    if (category) params.category = category;
    if (minPrice !== '' && !Number.isNaN(Number(minPrice))) params.minPrice = Number(minPrice);
    if (maxPrice !== '' && !Number.isNaN(Number(maxPrice))) params.maxPrice = Number(maxPrice);
    if (rxFilter === 'rx') params.rxRequired = true;
    if (rxFilter === 'otc') params.rxRequired = false;
    if (inStockOnly) params.inStockOnly = true;

    setLoading(true);
    const timer = setTimeout(() => {
      api.get('/medicines/page', { params })
        .then((res) => {
          if (!active) return;
          setMedicines(Array.isArray(res.data?.content) ? res.data.content : []);
          setApiError('');
          setPageMeta({
            page: res.data?.page ?? 0,
            size: res.data?.size ?? pageSize,
            totalElements: res.data?.totalElements ?? 0,
            totalPages: res.data?.totalPages ?? 0,
            first: Boolean(res.data?.first ?? true),
            last: Boolean(res.data?.last ?? true),
          });
        })
        .catch((err) => {
          if (active) {
            const msg = extractErrorMessage(err, 'Failed to load medicines');
            setApiError(msg);
            showToast(msg, 'danger');
            setMedicines([]);
          }
        })
        .finally(() => {
          if (active) setLoading(false);
        });
    }, 180);

    return () => {
      active = false;
      clearTimeout(timer);
    };
  }, [query, category, minPrice, maxPrice, rxFilter, inStockOnly, sortOption, page, pageSize, showToast]);

  const resetFilters = () => {
    setQuery('');
    setCategory('');
    setMinPrice('');
    setMaxPrice('');
    setRxFilter('all');
    setInStockOnly(false);
    setSortOption('name:asc');
    setPage(0);
  };

  const pageNumbers = Array.from({ length: pageMeta.totalPages }, (_, i) => i);

  return (
    <div className="container-fluid px-0">
      {apiError && (
        <div className="alert alert-warning py-2 px-3 small mb-3" role="alert">
          <strong>Backend Not Connected:</strong> {apiError}
        </div>
      )}
      <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
        <div>
          <h4 className="fw-bold mb-1">Medicines Catalog</h4>
          <p className="text-muted small mb-0">
            Search by name or ingredient, filter by category &amp; price range, and browse with server-side pagination.
          </p>
        </div>
        <span className="badge bg-teal-soft rounded-pill px-3 py-2">
          {pageMeta.totalElements} item(s)
        </span>
      </div>

      <div className="mc-card p-3 mb-3">
        <div className="row g-2 align-items-end">
          <div className="col-md-4">
            <label className="form-label small fw-semibold mb-1">Search Name / Ingredient</label>
            <div className="input-group input-group-sm">
              <span className="input-group-text bg-light"><FiSearch /></span>
              <input
                type="text"
                className="form-control"
                placeholder="e.g. Dolo, Paracetamol, Azithromycin..."
                value={query}
                onChange={(e) => setQuery(e.target.value)}
              />
            </div>
          </div>

          <div className="col-md-2">
            <label className="form-label small fw-semibold mb-1">Category</label>
            <div className="input-group input-group-sm">
              <span className="input-group-text bg-light"><FiFilter /></span>
              <select className="form-select" value={category} onChange={(e) => setCategory(e.target.value)}>
                <option value="">All</option>
                {categories.map((cat) => (
                  <option key={cat} value={cat}>{cat}</option>
                ))}
              </select>
            </div>
          </div>

          <div className="col-6 col-md-1">
            <label className="form-label small fw-semibold mb-1">Min ₹</label>
            <input
              type="number"
              min="0"
              className="form-control form-control-sm"
              placeholder="0"
              value={minPrice}
              onChange={(e) => setMinPrice(e.target.value)}
            />
          </div>

          <div className="col-6 col-md-1">
            <label className="form-label small fw-semibold mb-1">Max ₹</label>
            <input
              type="number"
              min="0"
              className="form-control form-control-sm"
              placeholder="500"
              value={maxPrice}
              onChange={(e) => setMaxPrice(e.target.value)}
            />
          </div>

          <div className="col-6 col-md-2">
            <label className="form-label small fw-semibold mb-1">Sort By</label>
            <select className="form-select form-select-sm" value={sortOption} onChange={(e) => setSortOption(e.target.value)}>
              <option value="name:asc">Name (A–Z)</option>
              <option value="name:desc">Name (Z–A)</option>
              <option value="price:asc">Price (Low–High)</option>
              <option value="price:desc">Price (High–Low)</option>
              <option value="stockQuantity:desc">Stock (High–Low)</option>
            </select>
          </div>

          <div className="col-6 col-md-2 d-flex align-items-center gap-2">
            <select className="form-select form-select-sm" value={rxFilter} onChange={(e) => setRxFilter(e.target.value)}>
              <option value="all">OTC &amp; Rx</option>
              <option value="otc">OTC</option>
              <option value="rx">Rx</option>
            </select>
            <button
              type="button"
              className="btn btn-outline-secondary btn-sm d-inline-flex align-items-center"
              title="Reset Filters"
              onClick={resetFilters}
            >
              <FiRotateCcw size={13} />
            </button>
          </div>
        </div>

        <div className="d-flex flex-wrap align-items-center justify-content-between gap-2 mt-2 pt-2 border-top">
          <div className="form-check form-switch mb-0">
            <input
              className="form-check-input"
              type="checkbox"
              id="inStockToggle"
              checked={inStockOnly}
              onChange={(e) => setInStockOnly(e.target.checked)}
            />
            <label className="form-check-label small fw-medium" htmlFor="inStockToggle">In-Stock Only</label>
          </div>

          <div className="d-flex align-items-center gap-2 small">
            <span className="text-muted">Per page:</span>
            <select
              className="form-select form-select-sm"
              style={{ width: 70 }}
              value={pageSize}
              onChange={(e) => setPageSize(Number(e.target.value))}
            >
              <option value={4}>4</option>
              <option value={8}>8</option>
              <option value={12}>12</option>
              <option value={20}>20</option>
            </select>
          </div>
        </div>
      </div>

      <div className="mc-chip-bar mb-3">
        <button
          type="button"
          className={`mc-chip ${category === '' ? 'active' : ''}`}
          onClick={() => setCategory('')}
        >
          All Categories
        </button>
        {categories.map((cat) => (
          <button
            key={cat}
            type="button"
            className={`mc-chip ${category === cat ? 'active' : ''}`}
            onClick={() => setCategory(category === cat ? '' : cat)}
          >
            {cat}
          </button>
        ))}
      </div>

      {loading ? (
        <LoadingSpinner label="Searching pharmacy catalog..." />
      ) : medicines.length === 0 ? (
        <div className="mc-card p-5 text-center text-muted">
          <div className="mb-2">No medicines matched your current filters.</div>
          <button type="button" className="btn btn-outline-teal btn-sm" onClick={resetFilters}>
            Reset All Filters
          </button>
        </div>
      ) : (
        <>
          <div className="row g-3">
            {medicines.map((med) => (
              <div key={med.id} className="col-12 col-sm-6 col-xl-4 col-xxl-3">
                <MedicineCard medicine={med} />
              </div>
            ))}
          </div>

          {/* Server-Side Pagination Controls */}
          {pageMeta.totalPages > 1 && (
            <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mt-4">
              <span className="small text-muted">
                Page <strong>{pageMeta.page + 1}</strong> of <strong>{pageMeta.totalPages}</strong> ·{' '}
                Showing {medicines.length} of {pageMeta.totalElements} medicine(s)
              </span>

              <nav aria-label="Medicine catalog pagination">
                <ul className="pagination pagination-sm mb-0">
                  <li className={`page-item ${pageMeta.first ? 'disabled' : ''}`}>
                    <button
                      type="button"
                      className="page-link d-inline-flex align-items-center gap-1"
                      onClick={() => setPage((p) => Math.max(0, p - 1))}
                      disabled={pageMeta.first}
                    >
                      <FiChevronLeft size={14} /> Prev
                    </button>
                  </li>
                  {pageNumbers.map((num) => (
                    <li key={num} className={`page-item ${num === pageMeta.page ? 'active' : ''}`}>
                      <button
                        type="button"
                        className="page-link"
                        style={num === pageMeta.page ? { backgroundColor: '#0f766e', borderColor: '#0f766e' } : undefined}
                        onClick={() => setPage(num)}
                      >
                        {num + 1}
                      </button>
                    </li>
                  ))}
                  <li className={`page-item ${pageMeta.last ? 'disabled' : ''}`}>
                    <button
                      type="button"
                      className="page-link d-inline-flex align-items-center gap-1"
                      onClick={() => setPage((p) => Math.min(pageMeta.totalPages - 1, p + 1))}
                      disabled={pageMeta.last}
                    >
                      Next <FiChevronRight size={14} />
                    </button>
                  </li>
                </ul>
              </nav>
            </div>
          )}
        </>
      )}
    </div>
  );
}
