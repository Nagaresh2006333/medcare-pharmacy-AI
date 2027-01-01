import { useEffect, useRef, useState } from 'react';
import { FiSend, FiUploadCloud, FiShoppingCart, FiInfo, FiFileText, FiRefreshCw } from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';
import { API_BASE_URL } from '../config/apiBase.js';
import { useAuth } from '../context/AuthContext.jsx';
import { useCart } from '../context/CartContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import MedicineCard from '../components/MedicineCard.jsx';
import { formatCurrency } from '../utils/format.js';

export default function AiAssistantPage() {
  const { token } = useAuth();
  const { addToCart } = useCart();
  const { showToast } = useToast();

  const [aiStatus, setAiStatus] = useState(null);
  const [sessionId, setSessionId] = useState(() => `sess-${Date.now()}`);
  const [input, setInput] = useState('');
  const [messages, setMessages] = useState([
    {
      role: 'assistant',
      text: 'Hello! I am Med-Care Pharmacy AI. Ask me about medicine availability, active salts, Rx requirements, or cheaper same-salt substitutes in our live inventory.',
      products: [],
    },
  ]);
  const [streaming, setStreaming] = useState(false);
  const chatEndRef = useRef(null);
  const eventSourceRef = useRef(null);

  // Prescription Scanner state
  const [selectedFile, setSelectedFile] = useState(null);
  const [previewUrl, setPreviewUrl] = useState(null);
  const [dragging, setDragging] = useState(false);
  const [scanning, setScanning] = useState(false);
  const [scanResult, setScanResult] = useState(null);
  const fileInputRef = useRef(null);

  useEffect(() => {
    api.get('/ai/status').then((res) => setAiStatus(res.data)).catch(() => null);
    return () => {
      if (eventSourceRef.current) eventSourceRef.current.close();
    };
  }, []);

  useEffect(() => {
    chatEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, streaming]);

  const handleSend = (e) => {
    e.preventDefault();
    const text = input.trim();
    if (!text || streaming) return;

    setInput('');
    setMessages((prev) => [
      ...prev,
      { role: 'user', text },
      { role: 'assistant', text: '', products: [] },
    ]);
    setStreaming(true);

    if (eventSourceRef.current) eventSourceRef.current.close();

    const params = new URLSearchParams({
      sessionId,
      message: text,
      token: token || '',
    });
    const es = new EventSource(`${API_BASE_URL}/ai/chat/stream?${params.toString()}`);
    eventSourceRef.current = es;

    es.addEventListener('meta', (event) => {
      try {
        const meta = JSON.parse(event.data);
        if (meta.mode) {
          setAiStatus((prev) => ({ ...(prev || {}), mode: meta.mode, model: meta.model }));
        }
      } catch {
        // ignore parse errors
      }
    });

    es.addEventListener('chunk', (event) => {
      try {
        const payload = JSON.parse(event.data);
        setMessages((prev) => {
          const updated = [...prev];
          const last = updated[updated.length - 1];
          updated[updated.length - 1] = { ...last, text: (last.text || '') + (payload.text || '') };
          return updated;
        });
      } catch {
        // ignore
      }
    });

    es.addEventListener('products', (event) => {
      try {
        const products = JSON.parse(event.data);
        setMessages((prev) => {
          const updated = [...prev];
          const last = updated[updated.length - 1];
          updated[updated.length - 1] = { ...last, products: Array.isArray(products) ? products : [] };
          return updated;
        });
      } catch {
        // ignore
      }
    });

    es.addEventListener('done', () => {
      es.close();
      setStreaming(false);
    });

    es.onerror = () => {
      es.close();
      setStreaming(false);
      setMessages((prev) => {
        const updated = [...prev];
        const last = updated[updated.length - 1];
        if (!last.text) {
          updated[updated.length - 1] = {
            ...last,
            text: 'Unable to reach the streaming assistant right now. Please try again shortly.',
          };
        }
        return updated;
      });
    };
  };

  const resetChat = () => {
    if (eventSourceRef.current) eventSourceRef.current.close();
    setStreaming(false);
    setSessionId(`sess-${Date.now()}`);
    setMessages([
      {
        role: 'assistant',
        text: 'Started a fresh session. How can I help you check our live inventory today?',
        products: [],
      },
    ]);
  };

  const handleFileSelect = (file) => {
    if (!file) return;
    setSelectedFile(file);
    setScanResult(null);
    if (file.type.startsWith('image/')) {
      setPreviewUrl(URL.createObjectURL(file));
    } else {
      setPreviewUrl(null);
    }
  };

  const handleScan = async () => {
    if (!selectedFile) return;
    setScanning(true);
    try {
      const formData = new FormData();
      formData.append('image', selectedFile);
      const res = await api.post('/prescriptions/scan', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      setScanResult(res.data);
      showToast('Prescription uploaded & scanned successfully', 'success');
    } catch (err) {
      showToast(extractErrorMessage(err, 'Failed to scan prescription'), 'danger');
    } finally {
      setScanning(false);
    }
  };

  const addAllMatched = async () => {
    if (!scanResult?.matchedCatalogItems?.length) return;
    let added = 0;
    for (const med of scanResult.matchedCatalogItems) {
      if (med.stockQuantity > 0) {
        const ok = await addToCart(med.id, 1, med.name);
        if (ok) added += 1;
      }
    }
    if (added === 0) {
      showToast('No in-stock matched medicines available to add.', 'warning');
    }
  };

  return (
    <div className="container-fluid px-0">
      <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
        <div>
          <h4 className="fw-bold mb-1">AI Assistant &amp; Prescription Scanner</h4>
          <p className="text-muted small mb-0">
            Streaming live-inventory assistant with same-salt substitutes and multimodal prescription scanning.
          </p>
        </div>
        <div className="d-flex align-items-center gap-2">
          {aiStatus && (
            <span className={`badge rounded-pill px-3 py-2 ${aiStatus.mode === 'GEMINI_LIVE' ? 'bg-success' : 'bg-secondary'}`}>
              {aiStatus.mode} {aiStatus.model ? `· ${aiStatus.model}` : ''}
            </span>
          )}
          <button type="button" className="btn btn-outline-secondary btn-sm d-flex align-items-center gap-1" onClick={resetChat}>
            <FiRefreshCw size={13} /> New Chat
          </button>
        </div>
      </div>

      <div className="alert alert-light border small d-flex align-items-start gap-2 mb-4">
        <FiInfo className="text-teal mt-1 flex-shrink-0" />
        <span>
          <strong>Medical Guardrail:</strong> Med-Care AI does not diagnose diseases or prescribe Rx medications.
          All inventory counts and prices come directly from the live database. Always consult a licensed doctor or pharmacist.
        </span>
      </div>

      <div className="row g-4">
        {/* Left: Streaming Chat Assistant */}
        <div className="col-lg-7">
          <div className="mc-card p-3 p-md-4 h-100 d-flex flex-column">
            <h6 className="fw-bold mb-3">Inventory-Grounded Pharmacy Chat (SSE)</h6>

            <div className="mc-chat-window mb-3 flex-grow-1">
              {messages.map((m, idx) => (
                <div key={idx} className={`mb-3 d-flex flex-column ${m.role === 'user' ? 'align-items-end' : 'align-items-start'}`}>
                  <div className={m.role === 'user' ? 'mc-bubble-user small' : 'mc-bubble-ai small'}>
                    {m.text || (streaming && idx === messages.length - 1 ? 'Thinking...' : '')}
                  </div>
                  {m.products?.length > 0 && (
                    <div className="row g-2 mt-2 w-100">
                      {m.products.map((prod) => (
                        <div key={prod.id} className="col-12 col-sm-6">
                          <MedicineCard medicine={prod} compact />
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              ))}
              <div ref={chatEndRef} />
            </div>

            <div className="d-flex flex-wrap gap-1 mb-2">
              {[
                'Is Dolo 650 in stock? Suggest substitutes',
                'Show OTC medicines for acidity',
                'Options for fever and headache',
              ].map((prompt) => (
                <button
                  key={prompt}
                  type="button"
                  className="btn btn-light border btn-sm rounded-pill"
                  style={{ fontSize: 11 }}
                  onClick={() => setInput(prompt)}
                >
                  {prompt}
                </button>
              ))}
            </div>

            <form onSubmit={handleSend} className="d-flex gap-2">
              <input
                type="text"
                className="form-control"
                placeholder="Ask about stock, salts, Rx items, or substitutes..."
                value={input}
                onChange={(e) => setInput(e.target.value)}
                disabled={streaming}
              />
              <button type="submit" className="btn btn-teal d-flex align-items-center gap-1 px-3" disabled={streaming || !input.trim()}>
                <FiSend size={15} />
                {streaming ? 'Streaming...' : 'Send'}
              </button>
            </form>
          </div>
        </div>

        {/* Right: Multimodal Prescription Scanner */}
        <div className="col-lg-5">
          <div className="mc-card p-3 p-md-4 h-100">
            <h6 className="fw-bold mb-1">Multimodal Prescription Scanner</h6>
            <p className="text-muted small mb-3">
              Upload a prescription image (PNG/JPG/WebP) or PDF to extract items, match catalog stock, and queue it for pharmacist approval.
            </p>

            <div
              className={`mc-dropzone mb-3 ${dragging ? 'dragging' : ''}`}
              onClick={() => fileInputRef.current?.click()}
              onDragOver={(e) => {
                e.preventDefault();
                setDragging(true);
              }}
              onDragLeave={() => setDragging(false)}
              onDrop={(e) => {
                e.preventDefault();
                setDragging(false);
                handleFileSelect(e.dataTransfer.files?.[0]);
              }}
            >
              <FiUploadCloud size={32} className="text-teal mb-2" />
              <div className="fw-semibold small">
                {selectedFile ? selectedFile.name : 'Drag & drop prescription here, or click to browse'}
              </div>
              <div className="text-muted" style={{ fontSize: 11 }}>PNG, JPG, WebP, or PDF (max 10 MB)</div>
              <input
                ref={fileInputRef}
                type="file"
                accept=".png,.jpg,.jpeg,.webp,.pdf"
                className="d-none"
                onChange={(e) => handleFileSelect(e.target.files?.[0])}
              />
            </div>

            {previewUrl && (
              <div className="mb-3 text-center">
                <img src={previewUrl} alt="Prescription preview" className="img-fluid rounded-3 border" style={{ maxHeight: 180 }} />
              </div>
            )}

            <button
              type="button"
              className="btn btn-teal w-100 mb-3"
              disabled={!selectedFile || scanning}
              onClick={handleScan}
            >
              {scanning ? 'Scanning & Saving...' : 'Scan & Upload for Pharmacist Review'}
            </button>

            {scanResult && (
              <div className="border-top pt-3 small">
                <div className="d-flex justify-content-between align-items-center mb-2">
                  <span className="fw-bold d-flex align-items-center gap-1">
                    <FiFileText className="text-teal" /> Prescription #{scanResult.prescription?.id}
                  </span>
                  <span className="badge bg-info-subtle text-info-emphasis">{scanResult.mode}</span>
                </div>

                <div className="mb-2">
                  <strong>Doctor:</strong>{' '}
                  {scanResult.doctorName === 'UNCLEAR' ? (
                    <span className="badge bg-warning text-dark">UNCLEAR</span>
                  ) : (
                    scanResult.doctorName
                  )}
                </div>

                {scanResult.hasUnclearValues && (
                  <div className="alert alert-danger py-2 px-3 small mb-2">
                    <strong>Manual Review Needed:</strong> One or more values (name, strength, or quantity) were marked <strong>UNCLEAR</strong> instead of guessing. Your order will stay pending until a pharmacist verifies the photo.
                  </div>
                )}

                <div className="alert alert-warning py-2 px-3 small mb-2">
                  <strong>Review Note:</strong> {scanResult.notes}
                </div>

                {scanResult.extractedMedicines?.length > 0 && (
                  <div className="mb-2">
                    <div className="fw-semibold mb-1">Extracted Items:</div>
                    <div className="table-responsive">
                      <table className="table table-sm table-bordered small mb-0">
                        <thead className="table-light">
                          <tr>
                            <th>Medicine</th>
                            <th>Strength</th>
                            <th>Quantity</th>
                            <th>Status</th>
                          </tr>
                        </thead>
                        <tbody>
                          {scanResult.extractedMedicines.map((em, i) => (
                            <tr key={i}>
                              <td className="fw-medium">
                                {em.name === 'UNCLEAR' ? <span className="badge bg-warning text-dark">UNCLEAR</span> : em.name}
                              </td>
                              <td>
                                {em.strength === 'UNCLEAR' || !em.strength ? <span className="badge bg-warning text-dark">UNCLEAR</span> : em.strength}
                              </td>
                              <td>
                                {em.quantity === 'UNCLEAR' || !em.quantity ? <span className="badge bg-warning text-dark">UNCLEAR</span> : em.quantity}
                              </td>
                              <td>
                                {em.unclear ? (
                                  <span className="badge bg-warning text-dark">Check</span>
                                ) : (
                                  <span className="badge bg-success">Clear</span>
                                )}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </div>
                )}

                {scanResult.matchedCatalogItems?.length > 0 && (
                  <div className="mt-3">
                    <div className="d-flex justify-content-between align-items-center mb-2">
                      <span className="fw-semibold">Matched in Catalog ({scanResult.matchedCatalogItems.length})</span>
                      <button type="button" className="btn btn-outline-teal btn-sm py-0 px-2" onClick={addAllMatched}>
                        <FiShoppingCart size={12} className="me-1" /> Add All In-Stock
                      </button>
                    </div>
                    {scanResult.matchedCatalogItems.map((item) => (
                      <div key={item.id} className="d-flex justify-content-between align-items-center border rounded-3 p-2 mb-2 bg-light">
                        <div>
                          <div className="fw-semibold">{item.name}</div>
                          <div className="text-muted" style={{ fontSize: 11 }}>
                            {formatCurrency(item.price)} · {item.stockQuantity > 0 ? `${item.stockQuantity} in stock` : 'Out of stock'}
                          </div>
                        </div>
                        <button
                          type="button"
                          className="btn btn-teal btn-sm py-0 px-2"
                          disabled={item.stockQuantity <= 0}
                          onClick={() => addToCart(item.id, 1, item.name)}
                        >
                          Add
                        </button>
                      </div>
                    ))}
                  </div>
                )}

                <div className="text-muted mt-2" style={{ fontSize: 11 }}>
                  This prescription is now available to attach during Checkout for pharmacist approval.
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
