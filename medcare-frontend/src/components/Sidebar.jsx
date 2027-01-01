import { NavLink } from 'react-router-dom';
import {
  FiHome,
  FiGrid,
  FiMessageSquare,
  FiShoppingCart,
  FiPackage,
  FiUser,
  FiShield,
  FiAlertTriangle,
  FiClipboard,
  FiLogIn,
  FiUserPlus,
} from 'react-icons/fi';
import { useAuth } from '../context/AuthContext.jsx';
import { useCart } from '../context/CartContext.jsx';

export default function Sidebar() {
  const { isAuthenticated, isAdmin, isPharmacist } = useAuth();
  const { cart } = useCart();

  const links = !isAuthenticated
    ? [
        { to: '/', label: 'Home & Store', icon: <FiHome /> },
        { to: '/medicines', label: 'Medicines Catalog', icon: <FiGrid /> },
        { to: '/login', label: 'Sign In', icon: <FiLogIn /> },
        { to: '/register', label: 'Create Account', icon: <FiUserPlus /> },
      ]
    : isAdmin
      ? [
          { to: '/admin', label: 'Admin Console', icon: <FiShield /> },
          { to: '/admin/inventory-alerts', label: 'Stock & Expiry Alerts', icon: <FiAlertTriangle /> },
          { to: '/admin/audit-logs', label: 'Audit Log', icon: <FiClipboard /> },
          { to: '/medicines', label: 'Medicines Catalog', icon: <FiGrid /> },
          { to: '/ai-assistant', label: 'AI Assistant & Rx', icon: <FiMessageSquare /> },
          { to: '/profile', label: 'Profile & Addresses', icon: <FiUser /> },
        ]
      : isPharmacist
        ? [
            { to: '/pharmacy', label: 'Pharmacy Console', icon: <FiShield /> },
            { to: '/medicines', label: 'Medicines Catalog', icon: <FiGrid /> },
            { to: '/ai-assistant', label: 'AI Assistant & Rx', icon: <FiMessageSquare /> },
            { to: '/profile', label: 'Profile & Addresses', icon: <FiUser /> },
          ]
        : [
          { to: '/', label: 'Home & Store', icon: <FiHome /> },
          { to: '/dashboard', label: 'Dashboard', icon: <FiPackage /> },
          { to: '/medicines', label: 'Medicines Catalog', icon: <FiGrid /> },
          { to: '/ai-assistant', label: 'AI Assistant & Rx', icon: <FiMessageSquare /> },
          { to: '/cart', label: 'Cart & Checkout', icon: <FiShoppingCart />, badge: cart.totalItems },
          { to: '/orders', label: 'My Orders', icon: <FiPackage /> },
          { to: '/profile', label: 'Profile & Addresses', icon: <FiUser /> },
        ];

  return (
    <aside className="mc-sidebar p-3 flex-shrink-0 no-print">
      <div className="small text-uppercase text-muted fw-semibold px-2 mb-2">
        {!isAuthenticated ? 'Browse Pharmacy' : isAdmin ? 'Platform Admin' : isPharmacist ? 'Pharmacy Portal' : 'Customer Menu'}
      </div>
      <nav className="nav flex-column flex-lg-column flex-row flex-wrap gap-1 gap-lg-0">
        {links.map((item) => (
          <NavLink
            key={item.to}
            to={item.to}
            end={item.to === '/'}
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
          >
            <span className="fs-6 d-flex">{item.icon}</span>
            <span className="flex-grow-1">{item.label}</span>
            {item.badge > 0 && (
              <span className="badge rounded-pill bg-danger">{item.badge}</span>
            )}
          </NavLink>
        ))}
      </nav>
    </aside>
  );
}
