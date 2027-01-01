import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { jwtDecode } from 'jwt-decode';
import api from '../api/client.js';

const AuthContext = createContext(null);

function isTokenValid(token) {
  if (!token) return false;
  try {
    const decoded = jwtDecode(token);
    if (!decoded.exp) return true;
    return decoded.exp * 1000 > Date.now();
  } catch {
    return false;
  }
}

export function AuthProvider({ children }) {
  const [token, setToken] = useState(() => {
    const saved = localStorage.getItem('medcare_token');
    return isTokenValid(saved) ? saved : null;
  });
  const [user, setUser] = useState(() => {
    const savedToken = localStorage.getItem('medcare_token');
    if (!isTokenValid(savedToken)) return null;
    try {
      const savedUser = localStorage.getItem('medcare_user');
      return savedUser ? JSON.parse(savedUser) : null;
    } catch {
      return null;
    }
  });
  const [loading, setLoading] = useState(Boolean(token && !user));

  const clearSession = useCallback(() => {
    localStorage.removeItem('medcare_token');
    localStorage.removeItem('medcare_user');
    setToken(null);
    setUser(null);
  }, []);

  const persistSession = useCallback((newToken, newUser) => {
    localStorage.setItem('medcare_token', newToken);
    localStorage.setItem('medcare_user', JSON.stringify(newUser));
    setToken(newToken);
    setUser(newUser);
  }, []);

  useEffect(() => {
    if (!token) {
      setLoading(false);
      return;
    }
    let active = true;
    api.get('/auth/me')
      .then((res) => {
        if (active) {
          setUser(res.data);
          localStorage.setItem('medcare_user', JSON.stringify(res.data));
        }
      })
      .catch(() => {
        if (active) clearSession();
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [token, clearSession]);

  const login = useCallback(async (email, password) => {
    const res = await api.post('/auth/login', { email, password });
    persistSession(res.data.token, res.data.user);
    return res.data.user;
  }, [persistSession]);

  const register = useCallback(async (name, email, password) => {
    const res = await api.post('/auth/register', { name, email, password });
    persistSession(res.data.token, res.data.user);
    return res.data.user;
  }, [persistSession]);

  const updateUser = useCallback((updatedUser) => {
    setUser(updatedUser);
    localStorage.setItem('medcare_user', JSON.stringify(updatedUser));
  }, []);

  const logout = useCallback(() => {
    clearSession();
  }, [clearSession]);

  const isAdmin = user?.role === 'ROLE_ADMIN';
  const isPharmacist = user?.role === 'ROLE_PHARMACIST';

  return (
    <AuthContext.Provider
      value={{
        token,
        user,
        loading,
        isAuthenticated: Boolean(token && user),
        isAdmin,
        isPharmacist,
        login,
        register,
        updateUser,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
