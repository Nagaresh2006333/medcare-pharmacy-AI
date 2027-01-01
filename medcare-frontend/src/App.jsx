import { Route, Routes } from 'react-router-dom';
import Navbar from './components/Navbar.jsx';
import Sidebar from './components/Sidebar.jsx';
import ProtectedRoute from './components/ProtectedRoute.jsx';
import PublicRoute from './components/PublicRoute.jsx';
import LoginPage from './pages/LoginPage.jsx';
import RegisterPage from './pages/RegisterPage.jsx';
import ForgotPasswordPage from './pages/ForgotPasswordPage.jsx';
import ResetPasswordPage from './pages/ResetPasswordPage.jsx';
import HomePage from './pages/HomePage.jsx';
import UserDashboardPage from './pages/UserDashboardPage.jsx';
import MedicinesPage from './pages/MedicinesPage.jsx';
import AiAssistantPage from './pages/AiAssistantPage.jsx';
import CartCheckoutPage from './pages/CartCheckoutPage.jsx';
import OrdersPage from './pages/OrdersPage.jsx';
import ProfilePage from './pages/ProfilePage.jsx';
import AdminDashboardPage from './pages/AdminDashboardPage.jsx';
import AdminInventoryAlertsPage from './pages/AdminInventoryAlertsPage.jsx';
import AdminAuditLogsPage from './pages/AdminAuditLogsPage.jsx';
import PharmacyDashboardPage from './pages/PharmacyDashboardPage.jsx';

function AppLayout({ children }) {
  return (
    <div className="d-flex flex-column min-vh-100">
      <Navbar />
      <div className="d-flex flex-column flex-lg-row flex-grow-1">
        <Sidebar />
        <div className="flex-grow-1 d-flex flex-column overflow-auto">
          <main className="flex-grow-1 p-3 p-lg-4">{children}</main>
          <footer className="mc-footer px-3 px-lg-4 py-3 no-print d-flex flex-wrap justify-content-between align-items-center gap-2">
            <span><strong>Med-Care Pharmacy AI</strong> · Smart, Safe Multi-Role Pharmacy Platform</span>
            <span>AI guidance is informational only — consult a licensed doctor or pharmacist for Rx medicines.</span>
          </footer>
        </div>
      </div>
    </div>
  );
}

function HomeRedirect() {
  return (
    <AppLayout>
      <HomePage />
    </AppLayout>
  );
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<HomeRedirect />} />
      <Route
        path="/login"
        element={
          <PublicRoute>
            <LoginPage />
          </PublicRoute>
        }
      />
      <Route
        path="/register"
        element={
          <PublicRoute>
            <RegisterPage />
          </PublicRoute>
        }
      />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />

      <Route
        path="/dashboard"
        element={
          <ProtectedRoute>
            <AppLayout>
              <UserDashboardPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/medicines"
        element={
          <AppLayout>
            <MedicinesPage />
          </AppLayout>
        }
      />
      <Route
        path="/ai-assistant"
        element={
          <ProtectedRoute>
            <AppLayout>
              <AiAssistantPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/cart"
        element={
          <ProtectedRoute>
            <AppLayout>
              <CartCheckoutPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/orders"
        element={
          <ProtectedRoute>
            <AppLayout>
              <OrdersPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/profile"
        element={
          <ProtectedRoute>
            <AppLayout>
              <ProfilePage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/pharmacy"
        element={
          <ProtectedRoute requirePharmacist>
            <AppLayout>
              <PharmacyDashboardPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/admin"
        element={
          <ProtectedRoute requireAdmin>
            <AppLayout>
              <AdminDashboardPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/admin/inventory-alerts"
        element={
          <ProtectedRoute requireAdmin>
            <AppLayout>
              <AdminInventoryAlertsPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />
      <Route
        path="/admin/audit-logs"
        element={
          <ProtectedRoute requireAdmin>
            <AppLayout>
              <AdminAuditLogsPage />
            </AppLayout>
          </ProtectedRoute>
        }
      />

      <Route path="*" element={<HomeRedirect />} />
    </Routes>
  );
}
