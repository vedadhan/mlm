// Mock product catalogue. MRP/DP in ₹; BV is the business volume credited on purchase.
const product = (id, name, category, mrp, dp, bv, size, description, extra = {}) => ({
  id,
  name,
  category,
  mrp,
  dp,
  bv,
  size,
  description,
  rating: extra.rating ?? 4.5,
  stock: extra.stock ?? 120,
  bestSeller: extra.bestSeller ?? false,
  isActive: extra.isActive ?? true,
});

// prettier-ignore
export const PRODUCTS = [
  product('p101', 'Tulsi Immunity Syrup', 'health-care', 450, 300, 150, '200 ml', 'Ayurvedic blend of five tulsi varieties with mulethi and giloy to support natural immunity and respiratory wellness.', { bestSeller: true, rating: 4.7 }),
  product('p102', 'Liver Care Enzyme Tonic', 'health-care', 650, 420, 220, '450 ml', 'Bhumi amla, kutki and punarnava based tonic that supports healthy liver function and digestion.', { bestSeller: true, rating: 4.6 }),
  product('p103', 'Ashwagandha Vitality Capsules', 'health-care', 899, 560, 300, '60 caps', 'KSM-grade ashwagandha root extract for stamina, stress balance and restful sleep.', { rating: 4.8 }),
  product('p104', 'Giloy Neem Juice', 'health-care', 380, 260, 120, '1 L', 'Cold-pressed giloy and neem juice for blood purification and seasonal wellness.'),
  product('p105', 'Triphala Digestive Churna', 'health-care', 240, 165, 80, '100 g', 'Classical triphala formulation for gentle detox and regular digestion.'),
  product('p201', 'Kumkumadi Glow Face Serum', 'skin-care', 1500, 900, 500, '30 ml', 'Saffron-infused kumkumadi tailam serum that brightens and evens skin tone.', { bestSeller: true, rating: 4.7 }),
  product('p202', 'Aloe Neem Face Wash', 'skin-care', 299, 195, 90, '150 ml', 'Soap-free cleanser with aloe vera and neem for clear, refreshed skin.'),
  product('p203', 'Haldi Chandan Cream', 'skin-care', 420, 280, 140, '50 g', 'Turmeric and sandalwood day cream that nourishes and protects.'),
  product('p301', 'Bhringraj Hair Oil', 'hair-care', 399, 255, 130, '200 ml', 'Bhringraj, amla and brahmi oil to reduce hair fall and nourish the scalp.', { bestSeller: true, rating: 4.6 }),
  product('p302', 'Reetha Shikakai Shampoo', 'hair-care', 349, 230, 110, '300 ml', 'Mild herbal shampoo with reetha and shikakai for soft, healthy hair.'),
  product('p303', 'Onion Hibiscus Conditioner', 'hair-care', 330, 215, 100, '200 ml', 'Detangling conditioner that strengthens hair from root to tip.'),
  product('p401', 'Dant Raksha Herbal Toothpaste', 'oral-care', 140, 98, 45, '150 g', 'Babool, laung and neem toothpaste for strong gums and fresh breath.', { rating: 4.4 }),
  product('p402', 'Meswak Mouth Freshener Spray', 'oral-care', 180, 120, 55, '20 ml', 'Instant herbal breath freshener with peppermint and clove oil.'),
  product('p501', 'Bio Grow Organic Fertilizer', 'agriculture-care', 1200, 780, 400, '5 kg', 'Organic soil enricher with beneficial microbes for higher crop yield.', { rating: 4.5 }),
  product('p502', 'Neem Shield Bio Pesticide', 'agriculture-care', 560, 370, 180, '1 L', 'Cold-pressed neem oil emulsion for natural pest control.'),
  product('p601', 'Herbal Floor Cleaner', 'home-care', 260, 175, 80, '1 L', 'Pine and neem floor cleaner that disinfects without harsh chemicals.'),
  product('p602', 'Lemon Dishwash Gel', 'home-care', 199, 135, 60, '750 ml', 'Grease-cutting dishwash gel with real lemon extract.', { bestSeller: true }),
  product('p603', 'Natural Laundry Liquid', 'home-care', 349, 235, 110, '1 L', 'Soap-nut based laundry liquid, gentle on fabric and skin.', { stock: 0 }),
];

export const productById = (id) => PRODUCTS.find((item) => item.id === id) ?? null;

export const retailMargin = ({ mrp, dp }) => Math.round(((mrp - dp) / mrp) * 100);
