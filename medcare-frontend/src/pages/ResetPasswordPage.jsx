import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { FiActivity, FiLock, FiArrowLeft, FiCheckCircle } from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';
import { useToast } from '../context/ToastContext.jsx';

export default function ResetPasswordPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { showToast } = useToast();

  const token = searchParams.get('token') || '';
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [done, setDone] = useState(false);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!token) {
      setError('Missing or invalid password reset token. Please request a new link.');
      return;
    }
    if (newPassword.length < 8 || !/^(?=.*[A-Za-z])(?=.*\d).+$/.test(newPassword)) {
      setError('Password must be at least 8 characters and contain both letters and numbers.');
      return;
    }
    if (newPassword !== confirmPassword) {
      setError('Passwords do not match.');
      return;
    }

    setSubmitting(true);
    try {
      const res = await api.post('/auth/reset-password', { token, newPassword });
      setDone(true);
      showToast(res.data?.message || 'Password updated successfully!', 'success');
      setTimeout(() => navigate('/login'), 1800);
    } catch (err) {
      setError(extractErrorMessage(err, 'This password reset link is invalid or has expired.'));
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
          <h3 className="fw-bold mb-1">Set a New Password</h3>
          <p className="text-muted small mb-0">
            Choose a strong password (min 8 characters, letters &amp; numbers).
          </p>
        </div>

        {!token && !done && (
          <div className="alert alert-danger py-2 small" role="alert">
            This password reset link is missing a token.{' '}
            <Link to="/forgot-password" className="fw-semibold text-decoration-underline">
              Request a new link
            </Link>.
          </div>
        )}

        {error && (
          <div className="alert alert-danger py-2 small" role="alert">
            {error}{' '}
            {error.toLowerCase().includes('expired') && (
              <Link to="/forgot-password" className="fw-semibold text-decoration-underline ms-1">
                Request a new link
              </Link>
            )}
          </div>
        )}

        {done ? (
          <div className="text-center py-3">
            <FiCheckCircle size={40} className="text-success mb-2" />
            <h6 className="fw-bold">Password reset complete</h6>
            <p className="small text-muted">Redirecting you to sign in...</p>
            <Link to="/login" className="btn btn-teal btn-sm">Go to Sign In</Link>
          </div>
        ) : (
          <form onSubmit={handleSubmit} noValidate>
            <div className="mb-3">
              <label className="form-label small fw-semibold">New password</label>
              <div className="input-group">
                <span className="input-group-text bg-light"><FiLock /></span>
                <input
                  type="password"
                  className="form-control"
                  placeholder="Min 8 chars, letters & numbers"
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                  disabled={!token}
                  required
                />
              </div>
            </div>

            <div className="mb-3">
              <label className="form-label small fw-semibold">Confirm new password</label>
              <div className="input-group">
                <span className="input-group-text bg-light"><FiLock /></span>
                <input
                  type="password"
                  className="form-control"
                  placeholder="Re-enter new password"
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  disabled={!token}
                  required
                />
              </div>
            </div>

            <button type="submit" className="btn btn-teal w-100 py-2" disabled={submitting || !token}>
              {submitting ? 'Updating password...' : 'Reset Password'}
            </button>
          </form>
        )}

        <p className="text-center small text-muted mt-4 mb-0">
          <Link to="/login" className="text-teal fw-semibold d-inline-flex align-items-center gap-1">
            <FiArrowLeft size={14} /> Back to Sign In
          </Link>
        </p>
      </div>
    </div>
  );
}
