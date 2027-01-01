import { resolveBackendUrl } from '../config/apiBase.js';

const CATEGORY_COLORS = {
  'Pain & Fever': ['#0f766e', '#ccfbf1'],
  'Antibiotics': ['#0369a1', '#e0f2fe'],
  'Digestive Care': ['#15803d', '#dcfce7'],
  'Allergy & Cold': ['#7c3aed', '#ede9fe'],
  'Cough': ['#0e7490', '#cffafe'],
  'Vitamins': ['#d97706', '#fef3c7'],
  'Cardiac Care': ['#be123c', '#ffe4e6'],
  'Diabetes Care': ['#4338ca', '#e0e7ff'],
  'First Aid': ['#dc2626', '#fee2e2'],
};

export function createMedicineFallbackSvg(name = 'Medicine', category = 'General') {
  const [fg, bg] = CATEGORY_COLORS[category] || ['#0f766e', '#ccfbf1'];
  const initials = String(name)
    .split(/\s+/)
    .slice(0, 2)
    .map((w) => w[0] || '')
    .join('')
    .toUpperCase();
  const safeCat = String(category).replace(/[<>&"']/g, '');
  const safeInit = String(initials || 'RX').replace(/[<>&"']/g, '');

  const svg = `
    <svg xmlns="http://www.w3.org/2000/svg" width="400" height="220" viewBox="0 0 400 220">
      <rect width="400" height="220" rx="14" fill="${bg}" />
      <circle cx="200" cy="96" r="46" fill="#ffffff" fill-opacity="0.88" />
      <path d="M188 96h24M200 84v24" stroke="${fg}" stroke-width="6" stroke-linecap="round" />
      <text x="200" y="168" font-family="Inter,Arial,sans-serif" font-size="18" font-weight="700" fill="${fg}" text-anchor="middle">${safeInit} · ${safeCat}</text>
    </svg>
  `.trim();

  return `data:image/svg+xml;charset=UTF-8,${encodeURIComponent(svg)}`;
}

export function resolveMedicineImage(medicine) {
  if (!medicine) return createMedicineFallbackSvg();
  const url = medicine.imageUrl;
  if (url && typeof url === 'string' && url.trim() !== '') {
    if (url.startsWith('http://') || url.startsWith('https://') || url.startsWith('data:')) {
      return url;
    }
    if (url.startsWith('/')) {
      return resolveBackendUrl(url);
    }
    return resolveBackendUrl(`/uploads/${url}`);
  }
  return createMedicineFallbackSvg(medicine.name, medicine.category);
}
