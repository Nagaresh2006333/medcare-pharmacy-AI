import { useState } from 'react';
import { Link } from 'react-router-dom';
import { FiActivity, FiMail, FiArrowLeft } from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';

export default function ForgotPasswordPage() {
  const [email, setEmail] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setMessage('');
    if (!email.trim()) {
      setError('Please enter your email address.');
      return;
    }
    setSubmitting(true);
    try {
      const res = await api.post('/auth/forgot-password', { email: email.trim() });
      setMessage(
        res.data?.message ||
          'If an account with that email exists, a password reset link has been sent. The link expires in 15 minutes.'
      );
    } catch (err) {
      setError(extractErrorMessage(err, 'Unable to process request right now. Please try again.'));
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
          <h3 className="fw-bold mb-1">Reset Your Password</h3>
          <p className="text-muted small mb-0">
            Enter your account email and we&apos;ll send a single-use reset link valid for 15 minutes.
          </p>
        </div>

        {message && (
          <div className="alert alert-success py-2 small" role="status">
            {message}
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

          <button type="submit" className="btn btn-teal w-100 py-2" disabled={submitting}>
            {submitting ? 'Sending link...' : 'Send Reset Link'}
          </button>
        </form>

        <p className="text-center small text-muted mt-4 mb-0">
          <Link to="/login" className="text-teal fw-semibold d-inline-flex align-items-center gap-1">
            <FiArrowLeft size={14} /> Back to Sign In
          </Link>
        </p>
      </div>
    </div>
  );
}
