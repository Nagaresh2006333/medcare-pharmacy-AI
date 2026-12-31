import { useEffect, useState } from 'react';
import { FiUser, FiMapPin, FiTrash2, FiEdit2 } from 'react-icons/fi';
import api, { extractErrorMessage } from '../api/client.js';
import { useAuth } from '../context/AuthContext.jsx';
import { useToast } from '../context/ToastContext.jsx';

const EMPTY = { fullName: '', phone: '', street: '', city: '', state: '', pincode: '' };

export default function ProfilePage() {
  const { user, updateUser } = useAuth();
  const { showToast } = useToast();

  const [name, setName] = useState(user?.name || '');
  const [savingProfile, setSavingProfile] = useState(false);

  const [addresses, setAddresses] = useState([]);
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(EMPTY);

  const loadAddresses = () => {
    api.get('/address').then((res) => setAddresses(res.data || [])).catch(() => {});
  };

  useEffect(() => {
    loadAddresses();
  }, []);

  const handleProfileSubmit = async (e) => {
    e.preventDefault();
    setSavingProfile(true);
    try {
      const res = await api.put('/users/me', { name: name.trim() });
      updateUser(res.data);
      showToast('Profile updated', 'success');
    } catch (err) {
      showToast(extractErrorMessage(err, 'Could not update profile'), 'danger');
    } finally {
      setSavingProfile(false);
    }
  };

  const handleAddressSubmit = async (e) => {
    e.preventDefault();
    try {
      if (editingId) {
        await api.put(`/address/${editingId}`, form);
        showToast('Address updated', 'success');
      } else {
        await api.post('/address', form);
        showToast('Address added', 'success');
      }
      setForm(EMPTY);
      setEditingId(null);
      loadAddresses();
    } catch (err) {
      showToast(extractErrorMessage(err, 'Invalid address details'), 'danger');
    }
  };

  const handleEdit = (a) => {
    setEditingId(a.id);
    setForm({
      fullName: a.fullName,
      phone: a.phone,
      street: a.street,
      city: a.city,
      state: a.state,
      pincode: a.pincode,
    });
  };

  const handleDelete = async (id) => {
    if (!window.confirm('Delete this saved address?')) return;
    try {
      await api.delete(`/address/${id}`);
      loadAddresses();
      showToast('Address deleted', 'info');
    } catch (err) {
      showToast(extractErrorMessage(err, 'Address could not be deleted (it may be linked to an order)'), 'danger');
    }
  };

  return (
    <div className="container-fluid px-0">
      <h4 className="fw-bold mb-4">Profile &amp; Saved Addresses</h4>

      <div className="row g-4">
        <div className="col-lg-4">
          <div className="mc-card p-4">
            <h6 className="fw-bold d-flex align-items-center gap-2 mb-3">
              <FiUser className="text-teal" /> Account Details
            </h6>
            <form onSubmit={handleProfileSubmit}>
              <div className="mb-3">
                <label className="form-label small fw-semibold">Full Name</label>
                <input className="form-control" value={name} onChange={(e) => setName(e.target.value)} required />
              </div>
              <div className="mb-3">
                <label className="form-label small fw-semibold">Email</label>
                <input className="form-control bg-light" value={user?.email || ''} disabled />
              </div>
              <button type="submit" className="btn btn-teal w-100" disabled={savingProfile}>
                {savingProfile ? 'Saving...' : 'Update Profile'}
              </button>
            </form>
          </div>
        </div>

        <div className="col-lg-8">
          <div className="mc-card p-4 mb-4">
            <h6 className="fw-bold d-flex align-items-center gap-2 mb-3">
              <FiMapPin className="text-teal" /> {editingId ? 'Edit Address' : 'Add New Delivery Address'}
            </h6>
            <form onSubmit={handleAddressSubmit}>
              <div className="row g-2">
                <div className="col-md-6">
                  <input className="form-control form-control-sm" placeholder="Full Name" required value={form.fullName}
                    onChange={(e) => setForm({ ...form, fullName: e.target.value })} />
                </div>
                <div className="col-md-6">
                  <input className="form-control form-control-sm" placeholder="10-digit Phone" required pattern="\d{10}" value={form.phone}
                    onChange={(e) => setForm({ ...form, phone: e.target.value })} />
                </div>
                <div className="col-12">
                  <input className="form-control form-control-sm" placeholder="Street address (commas, periods, hyphens allowed)" required value={form.street}
                    onChange={(e) => setForm({ ...form, street: e.target.value })} />
                </div>
                <div className="col-md-4">
                  <input className="form-control form-control-sm" placeholder="City" required value={form.city}
                    onChange={(e) => setForm({ ...form, city: e.target.value })} />
                </div>
                <div className="col-md-4">
                  <input className="form-control form-control-sm" placeholder="State" required value={form.state}
                    onChange={(e) => setForm({ ...form, state: e.target.value })} />
                </div>
                <div className="col-md-4">
                  <input className="form-control form-control-sm" placeholder="6-digit Pincode" required pattern="\d{6}" value={form.pincode}
                    onChange={(e) => setForm({ ...form, pincode: e.target.value })} />
                </div>
              </div>
              <div className="mt-3 d-flex gap-2">
                <button type="submit" className="btn btn-teal btn-sm">{editingId ? 'Save Changes' : 'Add Address'}</button>
                {editingId && (
                  <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => { setEditingId(null); setForm(EMPTY); }}>
                    Cancel
                  </button>
                )}
              </div>
            </form>
          </div>

          <div className="mc-card p-4">
            <h6 className="fw-bold mb-3">Saved Addresses ({addresses.length})</h6>
            {addresses.length === 0 ? (
              <div className="small text-muted">No saved addresses yet.</div>
            ) : (
              <div className="row g-3">
                {addresses.map((a) => (
                  <div key={a.id} className="col-md-6">
                    <div className="border rounded-3 p-3 h-100 d-flex flex-column justify-content-between">
                      <div className="small">
                        <div className="fw-bold">{a.fullName}</div>
                        <div className="text-muted">{a.phone}</div>
                        <div className="mt-1">{a.street}</div>
                        <div>{a.city}, {a.state} - {a.pincode}</div>
                      </div>
                      <div className="d-flex gap-2 mt-3">
                        <button type="button" className="btn btn-outline-teal btn-sm" onClick={() => handleEdit(a)}>
                          <FiEdit2 size={12} className="me-1" /> Edit
                        </button>
                        <button type="button" className="btn btn-outline-danger btn-sm" onClick={() => handleDelete(a.id)}>
                          <FiTrash2 size={12} className="me-1" /> Delete
                        </button>
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
