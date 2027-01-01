import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { FiActivity, FiMail, FiLock, FiShield, FiUser } from 'react-icons/fi';
import { useAuth } from '../context/AuthContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { extractErrorMessage } from '../api/client.js';

export default function LoginPage() {
  const { login } = useAuth();
  const { showToast } = useToast();
  const navigate = useNavigate();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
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

  const fillDemo = (demoEmail, demoPassword) => {
    setEmail(demoEmail);
    setPassword(demoPassword);
    setError('');
  };

  return (
    <div className="mc-auth-bg d-flex align-items-center justify-content-center p-3">
      <div className="mc-card p-4 p-md-5 w-100" style={{ maxWidth: 460 }}>
        <div className="text-center mb-4">
          <div
            className="d-inline-flex align-items-center justify-content-center rounded-4 text-white mb-3"
            style={{ width: 56, height: 56, background: 'linear-gradient(135deg,#0f766e,#0284c7)' }}
          >
            <FiActivity size={28} />
          </div>
          <h3 className="fw-bold mb-1">Med-Care Pharmacy AI</h3>
          <p className="text-muted small mb-0">Sign in to manage prescriptions, medicines &amp; AI guidance</p>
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
            <label className="form-label small fw-semibold">Email address</label>
            <div className="input-group">
              <span className="input-group-text bg-light"><FiMail /></span>
              <input
                type="email"
                className="form-control"
                placeholder="you@example.com"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
              />
            </div>
          </div>

          <div className="mb-3">
            <div className="d-flex justify-content-between align-items-center mb-1">
              <label className="form-label small fw-semibold mb-0">Password</label>
              <Link to="/forgot-password" className="small text-teal fw-semibold text-decoration-none">
                Forgot password?
              </Link>
            </div>
            <div className="input-group">
              <span className="input-group-text bg-light"><FiLock /></span>
              <input
                type="password"
                className="form-control"
                placeholder="Enter your password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
              />
            </div>
          </div>

          <button type="submit" className="btn btn-teal w-100 py-2 mt-1" disabled={submitting}>
            {submitting ? 'Signing in...' : 'Sign In'}
          </button>
        </form>

        <div className="mt-4 pt-3 border-top">
          <div className="small text-muted text-center mb-2">Quick-fill demo accounts</div>
          <div className="d-flex flex-wrap gap-2">
            <button
              type="button"
              className="btn btn-outline-teal btn-sm flex-fill d-flex align-items-center justify-content-center gap-1"
              onClick={() => fillDemo('user@medcare.local', 'User@1234')}
            >
              <FiUser size={13} /> Customer
            </button>
            <button
              type="button"
              className="btn btn-outline-primary btn-sm flex-fill d-flex align-items-center justify-content-center gap-1"
              onClick={() => fillDemo('pharma1@medcare.local', 'Pharma@123')}
            >
              <FiActivity size={13} /> Pharmacy
            </button>
            <button
              type="button"
              className="btn btn-outline-secondary btn-sm flex-fill d-flex align-items-center justify-content-center gap-1"
              onClick={() => fillDemo('admin@medcare.local', 'Admin@123')}
            >
              <FiShield size={13} /> Admin
            </button>
          </div>
        </div>

        <p className="text-center small text-muted mt-4 mb-0">
          New to Med-Care? <Link to="/register" className="text-teal fw-semibold">Create an account</Link>
        </p>
      </div>
    </div>
  );
}
