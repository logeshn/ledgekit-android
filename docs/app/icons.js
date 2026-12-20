/**
 * Consistent Lucide-style inline SVG icon set (uniform 1.9px stroke, rounded caps/joins)
 * and semantic pastel-tinted category icon badges for LedgeKit Web.
 */

const SVG_BASE = 'xmlns="http://www.w3.org/2000/svg" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"';

const PATHS = {
  home: '<path d="M3 10.5 12 3l9 7.5"/><path d="M5 9.5V20a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V9.5"/><path d="M9 21v-6h6v6"/>',
  activity: '<rect x="3" y="4" width="18" height="18" rx="3"/><path d="M16 2v4M8 2v4M3 10h18"/><path d="M8 14h4M8 18h8"/>',
  budgets: '<path d="M21.21 15.89A10 10 0 1 1 8 2.83"/><path d="M22 12A10 10 0 0 0 12 2v10z"/>',
  insights: '<path d="M3 3v18h18"/><rect x="7" y="12" width="3" height="6" rx="1"/><rect x="12.5" y="8" width="3" height="10" rx="1"/><rect x="18" y="5" width="3" height="13" rx="1"/>',
  ordervault: '<path d="M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4z"/><path d="M3 6h18"/><path d="M16 10a4 4 0 0 1-8 0"/>',
  recurring: '<path d="M17 2l4 4-4 4"/><path d="M3 11v-1a4 4 0 0 1 4-4h14"/><path d="M7 22l-4-4 4-4"/><path d="M21 13v1a4 4 0 0 1-4 4H3"/>',
  split: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
  networth: '<path d="M3 21h18"/><path d="M5 21V7l7-4 7 4v14"/><path d="M9 21v-4h6v4"/><path d="M9 10h.01M15 10h.01M9 14h.01M15 14h.01"/>',
  tools: '<path d="M12 20V10"/><path d="M18 20V4"/><path d="M6 20v-4"/>',
  fuel: '<path d="M3 22V6a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v16"/><path d="M15 10h2a2 2 0 0 1 2 2v5a2 2 0 0 0 2 2v0a2 2 0 0 0 2-2V9.83a2 2 0 0 0-.59-1.42L19 5"/><path d="M7 8h4v4H7z"/><path d="M2 22h14"/>',
  scale: '<rect x="3" y="4" width="18" height="16" rx="3"/><path d="M12 8v4l2.5 1.5"/><circle cx="12" cy="12" r="5"/>',
  sync: '<path d="M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/><path d="M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16"/><path d="M16 16h5v5"/>',
  cloud: '<path d="M17.5 19H9a7 7 0 1 1 6.71-9h1.79a4.5 4.5 0 1 1 0 9Z"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"/>',
  moon: '<path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"/>',
  menu: '<path d="M4 6h16M4 12h16M4 18h16"/>',
  close: '<path d="M18 6 6 18M6 6l12 12"/>',
  wallet: '<path d="M19 7V4a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v4h-3a2 2 0 0 0 0 4h3a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1"/><path d="M3 5v14a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-4"/>',
  tag: '<path d="M12 2H2v10l9.29 9.29c.94.94 2.48.94 3.42 0l6.58-6.58c.94-.94.94-2.48 0-3.42L12 2Z"/><path d="M7 7h.01"/>',
  utensils: '<path d="M3 2v7c0 1.1.9 2 2 2h4a2 2 0 0 0 2-2V2"/><path d="M7 2v20"/><path d="M21 15V2v0a5 5 0 0 0-5 5v6c0 1.1.9 2 2 2h3Zm0 0v7"/>',
  coffee: '<path d="M17 8h1a4 4 0 1 1 0 8h-1"/><path d="M3 8h14v9a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4Z"/><path d="M6 2v2M10 2v2M14 2v2"/>',
  cart: '<circle cx="8" cy="21" r="1"/><circle cx="19" cy="21" r="1"/><path d="M2.05 2.05h2l2.66 12.42a2 2 0 0 0 2 1.58h9.78a2 2 0 0 0 1.95-1.57l1.65-7.43H5.12"/>',
  train: '<rect x="4" y="3" width="16" height="16" rx="3"/><path d="M4 11h16M12 3v8M8 19l-2 3M18 22l-2-3M8 15h.01M16 15h.01"/>',
  plane: '<path d="M17.8 19.2 16 11l3.5-3.5C21 6 21.5 4 21 3c-1-.5-3 0-4.5 1.5L13 8 4.8 6.2c-.5-.1-.9.1-1.1.5l-.3.5c-.2.5-.1 1 .3 1.3L9 12l-2 3H4l-1 1 3 2 2 3 1-1v-3l3-2 3.5 5.3c.3.4.8.5 1.3.3l.5-.2c.4-.3.6-.7.5-1.2z"/>',
  receipt: '<path d="M4 2v20l2-1 2 1 2-1 2 1 2-1 2 1 2-1 2 1V2l-2 1-2-1-2 1-2-1-2 1-2-1-2 1Z"/><path d="M8 7h8M8 11h8M8 15h5"/>',
  gift: '<rect x="3" y="8" width="18" height="4" rx="1"/><path d="M12 8v13"/><path d="M19 12v7a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-7"/><path d="M7.5 8a2.5 2.5 0 0 1 0-5A4.8 8 0 0 1 12 8a4.8 8 0 0 1 4.5-5 2.5 2.5 0 0 1 0 5"/>',
  sparkles: '<path d="m12 3-1.9 5.8a2 2 0 0 1-1.3 1.3L3 12l5.8 1.9a2 2 0 0 1 1.3 1.3L12 21l1.9-5.8a2 2 0 0 1 1.3-1.3L21 12l-5.8-1.9a2 2 0 0 1-1.3-1.3Z"/>',
  briefcase: '<rect x="2" y="7" width="20" height="14" rx="2"/><path d="M16 7V5a2 2 0 0 0-2-2h-4a2 2 0 0 0-2 2v2"/>',
  heart: '<path d="M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z"/>',
  film: '<rect x="2" y="4" width="20" height="16" rx="2"/><path d="M7 4v16M17 4v16M2 9h5M2 15h5M17 9h5M17 15h5"/>',
  smartphone: '<rect x="5" y="2" width="14" height="20" rx="2"/><path d="M12 18h.01"/>',
  shirt: '<path d="M20.38 3.46 16 2a4 4 0 0 1-8 0L3.62 3.46a2 2 0 0 0-1.34 2.23l.58 3.47a1 1 0 0 0 .99.84H6v10c0 1.1.9 2 2 2h8a2 2 0 0 0 2-2V10h2.15a1 1 0 0 0 .99-.84l.58-3.47a2 2 0 0 0-1.34-2.23z"/>',
  watch: '<circle cx="12" cy="12" r="6"/><path d="M12 10v2l1.5 1.5"/><path d="m16.13 7.66-.81-4.05a2 2 0 0 0-2-1.61h-2.68a2 2 0 0 0-2 1.61l-.78 4.05"/><path d="m7.88 16.36.8 4a2 2 0 0 0 2 1.61h2.72a2 2 0 0 0 2-1.61l.81-4.05"/>',
  book: '<path d="M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H20v20H6.5a2.5 2.5 0 0 1 0-5H20"/>',
  coins: '<circle cx="8" cy="8" r="6"/><path d="M18.09 10.37A6 6 0 1 1 10.34 18"/><path d="M7 6h1v4"/>',
  store: '<path d="m2 7 4.41-4.41A2 2 0 0 1 7.83 2h8.34a2 2 0 0 1 1.42.59L22 7"/><path d="M4 12v8a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-8"/><path d="M15 22v-4a2 2 0 0 0-2-2h-2a2 2 0 0 0-2 2v4"/><path d="M2 7h20"/>',
  chevronDown: '<path d="m6 9 6 6 6-6"/>',
  chevronRight: '<path d="m9 18 6-6-6-6"/>',
  arrowUpRight: '<path d="M7 17 17 7M7 7h10v10"/>',
  arrowDownLeft: '<path d="M17 7 7 17M17 17H7V7"/>',
  download: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m7 10 5 5 5-5"/><path d="M12 15V3"/>',
  upload: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m17 8-5-5-5 5"/><path d="M12 3v12"/>',
  shield: '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/>',
  sliders: '<path d="M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M2 14h4M10 8h4M18 16h4"/>',
  folder: '<path d="M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z"/>',
  trash: '<path d="M3 6h18"/><path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6"/><path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/>',
  edit: '<path d="M17 3a2.85 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5Z"/>',
  clipboard: '<rect width="8" height="4" x="8" y="2" rx="1" ry="1"/><path d="M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2"/>',
  file: '<path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z"/><path d="M14 2v4a2 2 0 0 0 2 2h4"/>',
  lock: '<rect width="18" height="11" x="3" y="11" rx="2" ry="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>',
  check: '<path d="M20 6 9 17l-5-5"/>'
};

export function icon(name, size = 18, cls = '') {
  const path = PATHS[name] || PATHS.tag;
  return `<svg ${SVG_BASE} width="${size}" height="${size}" viewBox="0 0 24 24" class="lk-icon ${cls}">${path}</svg>`;
}

const CAT_RULES = [
  { keys: ['rent', 'house', 'home', 'housing', 'stay', 'room', 'flat'], icon: 'home', bg: '#FEF3C7', fg: '#B45309' },
  { keys: ['train', 'irctc', 'metro', 'bus', 'cab', 'auto', 'transport'], icon: 'train', bg: '#E0F2FE', fg: '#0369A1' },
  { keys: ['fuel', 'petrol', 'diesel', 'bike', 'service', 'mileage'], icon: 'fuel', bg: '#FFEDD5', fg: '#C2410C' },
  { keys: ['travel', 'flight', 'trip', 'hotel', 'vacation'], icon: 'plane', bg: '#E0E7FF', fg: '#4338CA' },
  { keys: ['coffee', 'tea', 'juice', 'drink', 'chai', 'cafe', 'chocolate'], icon: 'coffee', bg: '#FEF3C7', fg: '#92400E' },
  { keys: ['food', 'dinner', 'lunch', 'breakfast', 'snack', 'street', 'sweet', 'dining', 'zomato', 'swiggy', 'biryani'], icon: 'utensils', bg: '#FEE2E2', fg: '#B91C1C' },
  { keys: ['grocer', 'zepto', 'blinkit', 'milk', 'veg', 'fruit', 'supermarket', 'basket'], icon: 'cart', bg: '#DCFCE7', fg: '#15803D' },
  { keys: ['bill', 'utilit', 'electric', 'water', 'gas', 'broadband', 'wifi', 'recharge', 'cloud', 'storage', 'subscription'], icon: 'receipt', bg: '#F3E8FF', fg: '#7E22CE' },
  { keys: ['gift', 'donation', 'charity', 'festival'], icon: 'gift', bg: '#FCE7F3', fg: '#BE185D' },
  { keys: ['beauty', 'salon', 'groom', 'hair', 'skin', 'personal'], icon: 'sparkles', bg: '#FCE7F3', fg: '#9D174D' },
  { keys: ['work', 'office', 'business', 'kulfi', 'wholesale', 'shop', 'stock'], icon: 'briefcase', bg: '#E0E7FF', fg: '#3730A3' },
  { keys: ['health', 'medic', 'doctor', 'hospital', 'pharmacy', 'gym', 'fitness'], icon: 'heart', bg: '#FEE2E2', fg: '#DC2626' },
  { keys: ['movie', 'entertain', 'game', 'ott', 'netflix', 'spotify'], icon: 'film', bg: '#EDE9FE', fg: '#6D28D9' },
  { keys: ['electronic', 'phone', 'laptop', 'gadget', 'tech', 'mobile'], icon: 'smartphone', bg: '#DBEAFE', fg: '#1D4ED8' },
  { keys: ['dress', 'cloth', 'shoe', 'fashion', 'apparel'], icon: 'shirt', bg: '#FCE7F3', fg: '#BE185D' },
  { keys: ['accessor', 'watch', 'bag', 'jewel'], icon: 'watch', bg: '#F1F5F9', fg: '#334155' },
  { keys: ['shopping', 'amazon', 'flipkart', 'store'], icon: 'ordervault', bg: '#DBEAFE', fg: '#2563EB' },
  { keys: ['educat', 'book', 'course', 'tuition', 'exam'], icon: 'book', bg: '#E0F2FE', fg: '#0284C7' },
  { keys: ['salary', 'income', 'cashback', 'refund', 'dividend', 'interest', 'bonus', 'sale'], icon: 'coins', bg: '#DCFCE7', fg: '#15803D' },
  { keys: ['lent', 'borrow', 'debt', 'loan', 'emi'], icon: 'wallet', bg: '#FEF3C7', fg: '#B45309' }
];

export function resolveCategoryStyle(cat, parentCat = null) {
  const hay = `${cat?.name || ''} ${cat?.iconKey || ''} ${parentCat?.name || ''}`.toLowerCase();
  for (const r of CAT_RULES) {
    if (r.keys.some((k) => hay.includes(k))) return r;
  }
  return { icon: 'tag', bg: '#EFF4FF', fg: '#2F66E8' };
}

export function categoryBadge(cat, parentCat = null, size = 38) {
  const st = resolveCategoryStyle(cat, parentCat);
  const icSize = Math.round(size * 0.48);
  return `<span class="cat-badge" style="width:${size}px;height:${size}px;background:${st.bg};color:${st.fg};">${icon(st.icon, icSize)}</span>`;
}

export function categoryInlineIcon(cat, parentCat = null, size = 14) {
  const st = resolveCategoryStyle(cat, parentCat);
  return `<span class="cat-inline-ic" style="color:${st.fg};">${icon(st.icon, size)}</span>`;
}

export function googleDriveLogo(size = 18) {
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 87.3 78" class="lk-brand-svg" aria-hidden="true">
    <path d="m6.6 66.85 3.85 6.65c.8 1.4 1.95 2.5 3.3 3.3l13.75-23.8h-27.5c0 1.55.4 3.1 1.2 4.5z" fill="#0066da"/>
    <path d="m43.65 25-13.75-23.8c-1.35.8-2.5 1.9-3.3 3.3l-25.4 44a9.06 9.06 0 0 0 -1.2 4.5h27.5z" fill="#00ac47"/>
    <path d="m73.55 76.8c1.35-.8 2.5-1.9 3.3-3.3l1.6-2.75 7.65-13.25c.8-1.4 1.2-2.95 1.2-4.5h-27.502l5.852 11.5z" fill="#ea4335"/>
    <path d="m43.65 25 13.75-23.8c-1.35-.8-2.9-1.2-4.5-1.2h-18.5c-1.6 0-3.15.45-4.5 1.2z" fill="#00832d"/>
    <path d="m59.8 53h-32.3l-13.75 23.8c1.35.8 2.9 1.2 4.5 1.2h50.8c1.6 0 3.15-.45 4.5-1.2z" fill="#2684fc"/>
    <path d="m73.4 26.5-12.7-22c-.8-1.4-1.95-2.5-3.3-3.3l-13.75 23.8 16.15 28h27.45c0-1.55-.4-3.1-1.2-4.5z" fill="#ffba00"/>
  </svg>`;
}

export function googleGLogo(size = 18) {
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 48 48" class="lk-brand-svg" aria-hidden="true">
    <path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"/>
    <path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z"/>
    <path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z"/>
    <path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z"/>
  </svg>`;
}

const PLATFORM_BRANDS = [
  { match: 'zomato', label: 'Z', bg: '#E23744', fg: '#FFFFFF', name: 'Zomato' },
  { match: 'swiggy', label: 'S', bg: '#FC8019', fg: '#FFFFFF', name: 'Swiggy' },
  { match: 'zepto', label: 'Z', bg: '#4B1285', fg: '#FF4F79', name: 'Zepto' },
  { match: 'amazon', label: 'a', bg: '#232F3E', fg: '#FF9900', name: 'Amazon' },
  { match: 'pluxee', label: 'px', bg: '#121C4E', fg: '#00EB5E', name: 'Pluxee' },
  { match: 'flipkart', label: 'F', bg: '#2874F0', fg: '#FFE500', name: 'Flipkart' },
  { match: 'blinkit', label: 'b', bg: '#F8CB46', fg: '#181818', name: 'Blinkit' },
  { match: 'bigbasket', label: 'bb', bg: '#84C225', fg: '#FFFFFF', name: 'BigBasket' },
  { match: 'cred', label: 'C', bg: '#111111', fg: '#FFFFFF', name: 'CRED' },
  { match: 'uber', label: 'U', bg: '#111111', fg: '#FFFFFF', name: 'Uber' },
  { match: 'irctc', label: 'IR', bg: '#00529B', fg: '#FFFFFF', name: 'IRCTC' }
];

export function platformLogoBadge(platform, size = 34) {
  const hay = String(platform || '').toLowerCase();
  const brand = PLATFORM_BRANDS.find((b) => hay.includes(b.match));
  if (!brand) {
    const ch = (String(platform || 'O').trim()[0] || 'O').toUpperCase();
    return `<span class="plat-badge" style="width:${size}px;height:${size}px;background:var(--surface-primary-tint);color:var(--primary);font-size:${Math.round(size * 0.42)}px;" title="${ch}">${ch}</span>`;
  }
  const fs = brand.label.length > 1 ? Math.round(size * 0.36) : Math.round(size * 0.48);
  return `<span class="plat-badge" style="width:${size}px;height:${size}px;background:${brand.bg};color:${brand.fg};font-size:${fs}px;" title="${brand.name}">${brand.label}</span>`;
}
