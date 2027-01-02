import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  FiActivity,
  FiArrowRight,
  FiCheckCircle,
  FiEye,
  FiEyeOff,
  FiFileText,
  FiLock,
  FiMail,
  FiMessageSquare,
  FiRepeat,
  FiShield,
} from 'react-icons/fi';
import { useAuth } from '../context/AuthContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { extractErrorMessage } from '../api/client.js';

const HIGHLIGHTS = [
  {
    icon: <FiMessageSquare size={18} />,
    title: 'Inventory-Grounded Gemini AI',
    desc: 'Ask about medicine availability, active ingredients, and safer alternatives in real time.',
  },
  {
    icon: <FiFileText size={18} />,
    title: 'Licensed Pharmacist Rx Review',
    desc: 'Upload prescriptions securely — every Rx order is verified before dispatch.',
  },
  {
    icon: <FiRepeat size={18} />,
    title: 'Exact Generic Substitutes',
    desc: 'Compare lower-cost, in-stock, unexpired matches sharing the same composition.',
  },
  {
    icon: <FiShield size={18} />,
    title: 'Multi-Pharmacy Network',
    desc: 'Locked order pricing, downloadable bills, and duplicate-ingredient safety checks.',
  },
];

export default function LoginPage() {
  const { login } = useAuth();
  const { showToast } = useToast();
  const navigate = useNavigate();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [sessionNotice, setSessionNotice] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    const notice = sessionStorage.getItem('medcare_auth_notice');
    if (notice) {
      setSessionNotice(notice);
      sessionStorage.removeItem('medcare_auth_notice');
    }
  }, []);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    if (!email.trim() || !password) {
      setError('Please enter both email and password.');
      return;
    }
    setSubmitting(true);
    try {
      const user = await login(email.trim(), password);
      showToast(`Welcome back, ${user.name}!`, 'success');
      navigate(
        user.role === 'ROLE_ADMIN'
          ? '/admin'
          : user.role === 'ROLE_PHARMACIST'
            ? '/pharmacy'
            : '/dashboard'
      );
    } catch (err) {
      setError(extractErrorMessage(err, 'Invalid email or password'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="mc-auth-bg d-flex align-items-center justify-content-center p-3 p-md-4">
      <div className="container" style={{ maxWidth: 1020 }}>
        <div className="row g-0 mc-card overflow-hidden shadow-lg border-0">
          {/* Left brand & feature panel */}
          <div
            className="col-lg-6 d-none d-lg-flex flex-column justify-content-between text-white p-5 position-relative"
            style={{ background: 'linear-gradient(145deg, #0f766e 0%, #0d9488 45%, #0284c7 100%)' }}
          >
            <div>
              <Link to="/" className="text-white text-decoration-none d-inline-flex align-items-center gap-2 mb-4">
                <span className="mc-hero-pill rounded-3 d-inline-flex align-items-center justify-content-center" style={{ width: 42, height: 42 }}>
                  <FiActivity size={22} />
                </span>
                <span className="fs-5 fw-bold" style={{ letterSpacing: '-0.02em' }}>
                  Med-Care <span className="fw-normal opacity-90">Pharmacy AI</span>
                </span>
              </Link>

              <h2 className="fw-bold mb-2">Smart, Safe Pharmacy Care</h2>
              <p className="opacity-90 small mb-4" style={{ maxWidth: 400, lineHeight: 1.6 }}>
                Sign in to manage prescriptions, track orders, consult our inventory-grounded AI assistant,
                or operate your partner pharmacy portal.
              </p>

              <div className="d-flex flex-column gap-3">
                {HIGHLIGHTS.map((item) => (
                  <div key={item.title} className="d-flex align-items-start gap-3">
                    <div
                      className="mc-hero-pill rounded-3 d-flex align-items-center justify-content-center flex-shrink-0"
                      style={{ width: 38, height: 38 }}
                    >
                      {item.icon}
                    </div>
                    <div>
                      <div className="fw-semibold small">{item.title}</div>
                      <div className="opacity-75" style={{ fontSize: '0.8rem', lineHeight: 1.4 }}>
                        {item.desc}
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            </div>

            <div className="mt-4 pt-3 border-top border-white border-opacity-25">
              <div className="small opacity-90 mb-3" style={{ fontSize: '0.78rem' }}>
                <FiShield size={13} className="me-1" />
                AI guidance is informational only. Prescription medicines require verification by a licensed pharmacist.
              </div>
              <Link
                to="/medicines"
                className="btn btn-light btn-sm text-teal fw-semibold rounded-pill px-3 d-inline-flex align-items-center gap-1"
              >
                Browse Medicines Without Signing In <FiArrowRight size={14} />
              </Link>
            </div>
          </div>

          {/* Right sign-in form panel */}
          <div className="col-lg-6 bg-white p-4 p-md-5 d-flex flex-column justify-content-center">
            <div className="text-center text-lg-start mb-4">
              <div
                className="d-inline-flex d-lg-none align-items-center justify-content-center rounded-4 text-white mb-3"
                style={{ width: 52, height: 52, background: 'linear-gradient(135deg,#0f766e,#0284c7)' }}
              >
                <FiActivity size={26} />
              </div>
              <h3 className="fw-bold mb-1">Welcome Back</h3>
              <p className="text-muted small mb-0">
                Sign in with your Med-Care account email and password
              </p>
            </div>

            {sessionNotice && (
              <div className="alert alert-warning py-2 small" role="alert">
                {sessionNotice}
              </div>
            )}
            {error && (
              <div className="alert alert-danger py-2 small" role="alert">
                {error}
              </div>
            )}

            <form onSubmit={handleSubmit} noValidate>
              <div className="mb-3">
                <label className="form-label small fw-semibold" htmlFor="loginEmail">
                  Email address
                </label>
                <div className="input-group">
                  <span className="input-group-text bg-light"><FiMail /></span>
                  <input
                    id="loginEmail"
                    type="email"
                    className="form-control"
                    placeholder="you@example.com"
                    autoComplete="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    required
                  />
                </div>
              </div>

              <div className="mb-3">
                <div className="d-flex justify-content-between align-items-center mb-1">
                  <label className="form-label small fw-semibold mb-0" htmlFor="loginPassword">
                    Password
                  </label>
                  <Link to="/forgot-password" className="small text-teal fw-semibold text-decoration-none">
                    Forgot password?
                  </Link>
                </div>
                <div className="input-group">
                  <span className="input-group-text bg-light"><FiLock /></span>
                  <input
                    id="loginPassword"
                    type={showPassword ? 'text' : 'password'}
                    className="form-control"
                    placeholder="Enter your password"
                    autoComplete="current-password"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    required
                  />
                  <button
                    type="button"
                    className="btn btn-outline-secondary"
                    onClick={() => setShowPassword((prev) => !prev)}
                    aria-label={showPassword ? 'Hide password' : 'Show password'}
                  >
                    {showPassword ? <FiEyeOff size={15} /> : <FiEye size={15} />}
                  </button>
                </div>
              </div>

              <button type="submit" className="btn btn-teal w-100 py-2 mt-2 fw-semibold" disabled={submitting}>
                {submitting ? 'Signing in...' : 'Sign In'}
              </button>
            </form>

            {/* Trust badges */}
            <div className="mt-4 pt-3 border-top">
              <div className="d-flex flex-wrap justify-content-center justify-content-lg-start gap-3 text-muted" style={{ fontSize: '0.76rem' }}>
                <span className="d-inline-flex align-items-center gap-1">
                  <FiCheckCircle className="text-success" size={13} /> Secure JWT session
                </span>
                <span className="d-inline-flex align-items-center gap-1">
                  <FiCheckCircle className="text-success" size={13} /> Private Rx storage
                </span>
                <span className="d-inline-flex align-items-center gap-1">
                  <FiCheckCircle className="text-success" size={13} /> Audit-logged actions
                </span>
              </div>
            </div>

            <div className="mt-4 d-flex flex-wrap justify-content-between align-items-center gap-2 small">
              <span className="text-muted">
                New to Med-Care?{' '}
                <Link to="/register" className="text-teal fw-semibold">Create an account</Link>
              </span>
              <Link to="/medicines" className="text-secondary text-decoration-none d-inline-flex d-lg-none align-items-center gap-1">
                Browse store <FiArrowRight size={13} />
              </Link>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
