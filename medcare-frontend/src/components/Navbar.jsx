import { Link, useNavigate } from 'react-router-dom';
import { FiShoppingCart, FiLogOut, FiLogIn, FiUser, FiUserPlus, FiShield, FiActivity } from 'react-icons/fi';
import { useAuth } from '../context/AuthContext.jsx';
import { useCart } from '../context/CartContext.jsx';

export default function Navbar() {
  const { user, isAuthenticated, isAdmin, logout } = useAuth();
  const { cart } = useCart();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate('/');
  };

  return (
    <nav className="navbar navbar-expand-lg navbar-dark mc-navbar px-3 px-lg-4 py-2 no-print" style={{ minHeight: 64 }}>
      <div className="container-fluid px-0">
        <Link className="navbar-brand fw-bold d-flex align-items-center gap-2" to={isAdmin ? '/admin' : '/'}>
          <span className="mc-brand-icon">
            <FiActivity size={20} />
          </span>
          <span style={{ letterSpacing: '-0.02em' }}>
            Med-Care <span className="fw-normal opacity-90">Pharmacy AI</span>
          </span>
        </Link>

        <div className="d-flex align-items-center gap-2 gap-md-3 ms-auto">
          {isAuthenticated ? (
            <>
              {!isAdmin && (
                <Link to="/cart" className="btn btn-light btn-sm position-relative d-flex align-items-center gap-1 fw-semibold text-teal rounded-pill px-3">
                  <FiShoppingCart size={16} />
                  <span className="d-none d-sm-inline">Cart</span>
                  {cart.totalItems > 0 && (
                    <span className="badge rounded-pill bg-danger ms-1">{cart.totalItems}</span>
                  )}
                </Link>
              )}

              <div className="d-none d-md-flex align-items-center text-white small gap-2">
                {isAdmin ? <FiShield /> : <FiUser />}
                <span className="fw-medium">{user?.name}</span>
                {isAdmin && (
                  <span className="badge bg-white text-teal bg-opacity-90">Pharmacist / Admin</span>
                )}
              </div>

              <button
                type="button"
                onClick={handleLogout}
                className="btn btn-outline-light btn-sm d-flex align-items-center gap-1 rounded-pill px-3"
              >
                <FiLogOut size={15} />
                <span className="d-none d-sm-inline">Logout</span>
              </button>
            </>
          ) : (
            <>
              <Link to="/login" className="btn btn-light btn-sm d-flex align-items-center gap-1 fw-semibold text-teal rounded-pill px-3">
                <FiLogIn size={15} />
                <span>Sign In</span>
              </Link>
              <Link to="/register" className="btn btn-outline-light btn-sm d-flex align-items-center gap-1 rounded-pill px-3">
                <FiUserPlus size={15} />
                <span className="d-none d-sm-inline">Register</span>
              </Link>
            </>
          )}
        </div>
      </div>
    </nav>
  );
}
