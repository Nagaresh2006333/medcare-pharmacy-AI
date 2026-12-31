import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import api, { extractErrorMessage } from '../api/client.js';
import { useAuth } from './AuthContext.jsx';
import { useToast } from './ToastContext.jsx';

const CartContext = createContext(null);

const EMPTY_CART = { items: [], totalItems: 0, totalAmount: 0, requiresRxPrescription: false };

export function CartProvider({ children }) {
  const { isAuthenticated } = useAuth();
  const { showToast } = useToast();
  const [cart, setCart] = useState(EMPTY_CART);
  const [loading, setLoading] = useState(false);

  const refreshCart = useCallback(async () => {
    if (!isAuthenticated) {
      setCart(EMPTY_CART);
      return EMPTY_CART;
    }
    setLoading(true);
    try {
      const res = await api.get('/cart');
      setCart(res.data);
      return res.data;
    } catch {
      return EMPTY_CART;
    } finally {
      setLoading(false);
    }
  }, [isAuthenticated]);

  useEffect(() => {
    refreshCart();
  }, [refreshCart]);

  const addToCart = useCallback(async (medicineId, quantity = 1, medicineName = 'item', substitutedFromMedicineId = null) => {
    try {
      const payload = { medicineId, quantity };
      if (substitutedFromMedicineId) {
        payload.substitutedFromMedicineId = substitutedFromMedicineId;
      }
      const res = await api.post('/cart', payload);
      setCart(res.data);
      const label = substitutedFromMedicineId ? ` (substitute — requires pharmacist approval)` : '';
      showToast(`Added ${quantity} × ${medicineName} to cart${label}`, 'success');
      return true;
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not add item to cart'), 'danger');
      return false;
    }
  }, [showToast]);

  const updateQuantity = useCallback(async (itemId, quantity) => {
    try {
      const res = await api.put(`/cart/${itemId}`, { quantity });
      setCart(res.data);
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not update quantity'), 'danger');
    }
  }, [showToast]);

  const removeItem = useCallback(async (itemId) => {
    try {
      const res = await api.delete(`/cart/${itemId}`);
      setCart(res.data);
      showToast('Item removed from cart', 'info');
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not remove item'), 'danger');
    }
  }, [showToast]);

  const clearCartState = useCallback(() => setCart(EMPTY_CART), []);

  return (
    <CartContext.Provider
      value={{
        cart,
        loading,
        refreshCart,
        addToCart,
        updateQuantity,
        removeItem,
        clearCartState,
      }}
    >
      {children}
    </CartContext.Provider>
  );
}

export function useCart() {
  const ctx = useContext(CartContext);
  if (!ctx) throw new Error('useCart must be used within CartProvider');
  return ctx;
}
