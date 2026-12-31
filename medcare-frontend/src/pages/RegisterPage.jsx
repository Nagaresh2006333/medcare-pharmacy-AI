import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { FiActivity, FiUser, FiMail, FiLock } from 'react-icons/fi';
import { useAuth } from '../context/AuthContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { extractErrorMessage } from '../api/client.js';

export default function RegisterPage() {
  const { register } = useAuth();
  const { showToast } = useToast();
  const navigate = useNavigate();

  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState({});
  const [serverError, setServerError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const validate = () => {
    const next = {};
    if (name.trim().length < 2) next.name = 'Name must be at least 2 characters.';
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) next.email = 'Enter a valid email address.';
    if (password.length < 8) {
      next.password = 'Password must be at least 8 characters.';
    } else if (!/(?=.*[A-Za-z])(?=.*\d)/.test(password)) {
      next.password = 'Password must include letters and numbers (special characters allowed).';
    }
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setServerError('');
    if (!validate()) return;
    setSubmitting(true);
    try {
      const user = await register(name.trim(), email.trim(), password);
      showToast(`Account created! Welcome, ${user.name}.`, 'success');
      navigate('/dashboard');
    } catch (err) {
      setServerError(extractErrorMessage(err, 'Registration failed'));
    } finally {
      setSubmitting(false);
    }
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
          <h3 className="fw-bold mb-1">Create Account</h3>
          <p className="text-muted small mb-0">Join Med-Care Pharmacy AI for smarter, safer care</p>
        </div>

        {serverError && <div className="alert alert-danger py-2 small">{serverError}</div>}

        <form onSubmit={handleSubmit} noValidate>
          <div className="mb-3">
            <label className="form-label small fw-semibold">Full Name</label>
            <div className="input-group">
              <span className="input-group-text bg-light"><FiUser /></span>
              <input
                type="text"
                className={`form-control ${errors.name ? 'is-invalid' : ''}`}
                placeholder="Aarav Patel"
                value={name}
                onChange={(e) => setName(e.target.value)}
              />
              {errors.name && <div className="invalid-feedback">{errors.name}</div>}
            </div>
          </div>

          <div className="mb-3">
            <label className="form-label small fw-semibold">Email address</label>
            <div className="input-group">
              <span className="input-group-text bg-light"><FiMail /></span>
              <input
                type="email"
                className={`form-control ${errors.email ? 'is-invalid' : ''}`}
                placeholder="you@example.com"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
              />
              {errors.email && <div className="invalid-feedback">{errors.email}</div>}
            </div>
          </div>

          <div className="mb-3">
            <label className="form-label small fw-semibold">Password</label>
            <div className="input-group">
              <span className="input-group-text bg-light"><FiLock /></span>
              <input
                type="password"
                className={`form-control ${errors.password ? 'is-invalid' : ''}`}
                placeholder="Min 8 chars, letters + numbers"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
              {errors.password && <div className="invalid-feedback">{errors.password}</div>}
            </div>
            <div className="form-text small">Special characters like <code>@ # $ ! %</code> are fully supported.</div>
          </div>

          <button type="submit" className="btn btn-teal w-100 py-2 mt-1" disabled={submitting}>
            {submitting ? 'Creating account...' : 'Create Account'}
          </button>
        </form>

        <p className="text-center small text-muted mt-4 mb-0">
          Already have an account? <Link to="/login" className="text-teal fw-semibold">Sign in</Link>
        </p>
      </div>
    </div>
  );
}
