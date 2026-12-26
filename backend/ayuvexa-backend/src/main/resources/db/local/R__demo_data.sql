-- LOCAL DEVELOPMENT ONLY. Loaded by the "local" profile, never in production.
-- Repeatable: Flyway runs it again whenever this file changes, so every statement must be safe to repeat.

UPDATE plan_settings SET value = 'true' WHERE key = 'plan.confirmed';

INSERT INTO cities (code, name, state_code) VALUES
  ('CT101', 'Lucknow', 'ST130'),
  ('CT102', 'Gorakhpur', 'ST130'),
  ('CT103', 'Varanasi', 'ST130'),
  ('CT104', 'Patna', 'ST104'),
  ('CT105', 'Kolkata', 'ST132'),
  ('CT106', 'Siliguri', 'ST132'),
  ('CT107', 'Ranchi', 'ST112'),
  ('CT108', 'Bhopal', 'ST116'),
  ('CT109', 'Jaipur', 'ST125'),
  ('CT110', 'Delhi', 'ST106'),
  ('CT111', 'Dehradun', 'ST131'),
  ('CT112', 'Guwahati', 'ST103')
ON CONFLICT DO NOTHING;

INSERT INTO company_banks (code, bank_name, account_name, account_number, ifsc, branch, upi, active) VALUES
  ('DEMO1', 'State Bank of India', 'Ayuvexa Lifecare Pvt. Ltd.', '39876543210', 'SBIN0001234', 'Hazratganj, Lucknow', 'ayuvexa@sbi', true),
  ('DEMO2', 'HDFC Bank', 'Ayuvexa Lifecare Pvt. Ltd.', '50200012345678', 'HDFC0000456', 'Gomti Nagar, Lucknow', '', false)
ON CONFLICT DO NOTHING;

-- Demo catalogue from the frontend mocks.
INSERT INTO products (code, sku, name, category_code, mrp, dp, bv, size, description, rating, stock, best_seller, is_active) VALUES
  ('p101', 'DEMO-P101', 'Tulsi Immunity Syrup', 'health-care', 450, 300, 150, '200 ml', 'Ayurvedic blend of five tulsi varieties with mulethi and giloy to support natural immunity and respiratory wellness.', 4.7, 120, true, true),
  ('p102', 'DEMO-P102', 'Liver Care Enzyme Tonic', 'health-care', 650, 420, 220, '450 ml', 'Bhumi amla, kutki and punarnava based tonic that supports healthy liver function and digestion.', 4.6, 120, true, true),
  ('p103', 'DEMO-P103', 'Ashwagandha Vitality Capsules', 'health-care', 899, 560, 300, '60 caps', 'KSM-grade ashwagandha root extract for stamina, stress balance and restful sleep.', 4.8, 120, false, true),
  ('p104', 'DEMO-P104', 'Giloy Neem Juice', 'health-care', 380, 260, 120, '1 L', 'Cold-pressed giloy and neem juice for blood purification and seasonal wellness.', 4.5, 120, false, true),
  ('p105', 'DEMO-P105', 'Triphala Digestive Churna', 'health-care', 240, 165, 80, '100 g', 'Classical triphala formulation for gentle detox and regular digestion.', 4.5, 120, false, true),
  ('p201', 'DEMO-P201', 'Kumkumadi Glow Face Serum', 'skin-care', 1500, 900, 500, '30 ml', 'Saffron-infused kumkumadi tailam serum that brightens and evens skin tone.', 4.7, 120, true, true),
  ('p202', 'DEMO-P202', 'Aloe Neem Face Wash', 'skin-care', 299, 195, 90, '150 ml', 'Soap-free cleanser with aloe vera and neem for clear, refreshed skin.', 4.5, 120, false, true),
  ('p203', 'DEMO-P203', 'Haldi Chandan Cream', 'skin-care', 420, 280, 140, '50 g', 'Turmeric and sandalwood day cream that nourishes and protects.', 4.5, 120, false, true),
  ('p301', 'DEMO-P301', 'Bhringraj Hair Oil', 'hair-care', 399, 255, 130, '200 ml', 'Bhringraj, amla and brahmi oil to reduce hair fall and nourish the scalp.', 4.6, 120, true, true),
  ('p302', 'DEMO-P302', 'Reetha Shikakai Shampoo', 'hair-care', 349, 230, 110, '300 ml', 'Mild herbal shampoo with reetha and shikakai for soft, healthy hair.', 4.5, 120, false, true),
  ('p303', 'DEMO-P303', 'Onion Hibiscus Conditioner', 'hair-care', 330, 215, 100, '200 ml', 'Detangling conditioner that strengthens hair from root to tip.', 4.5, 120, false, true),
  ('p401', 'DEMO-P401', 'Dant Raksha Herbal Toothpaste', 'oral-care', 140, 98, 45, '150 g', 'Babool, laung and neem toothpaste for strong gums and fresh breath.', 4.4, 120, false, true),
  ('p402', 'DEMO-P402', 'Meswak Mouth Freshener Spray', 'oral-care', 180, 120, 55, '20 ml', 'Instant herbal breath freshener with peppermint and clove oil.', 4.5, 120, false, true),
  ('p501', 'DEMO-P501', 'Bio Grow Organic Fertilizer', 'agriculture-care', 1200, 780, 400, '5 kg', 'Organic soil enricher with beneficial microbes for higher crop yield.', 4.5, 120, false, true),
  ('p502', 'DEMO-P502', 'Neem Shield Bio Pesticide', 'agriculture-care', 560, 370, 180, '1 L', 'Cold-pressed neem oil emulsion for natural pest control.', 4.5, 120, false, true),
  ('p601', 'DEMO-P601', 'Herbal Floor Cleaner', 'home-care', 260, 175, 80, '1 L', 'Pine and neem floor cleaner that disinfects without harsh chemicals.', 4.5, 120, false, true),
  ('p602', 'DEMO-P602', 'Lemon Dishwash Gel', 'home-care', 199, 135, 60, '750 ml', 'Grease-cutting dishwash gel with real lemon extract.', 4.5, 120, true, true),
  ('p603', 'DEMO-P603', 'Natural Laundry Liquid', 'home-care', 349, 235, 110, '1 L', 'Soap-nut based laundry liquid, gentle on fabric and skin.', 4.5, 0, false, true)
ON CONFLICT DO NOTHING;

-- products.stock must equal the batches' available minus reserved quantity.
INSERT INTO product_batches (product_id, batch_no, received_qty, available_qty)
SELECT id, 'OPENING', stock, stock FROM products WHERE sku LIKE 'DEMO-%' AND stock > 0
ON CONFLICT DO NOTHING;

INSERT INTO stock_movements (batch_id, type, qty, note)
SELECT b.id, 'RECEIPT', b.received_qty, 'Demo opening stock'
FROM product_batches b JOIN products p ON p.id = b.product_id
WHERE p.sku LIKE 'DEMO-%' AND b.batch_no = 'OPENING'
  AND NOT EXISTS (SELECT 1 FROM stock_movements m WHERE m.batch_id = b.id);

-- Demo member AYU100245, password demo@123.
INSERT INTO members (code, name, email, mobile, dob, gender, address, city, state, pincode,
                     nominee_name, nominee_relation, position, status, joined_at, activated_at)
VALUES ('AYU100245', 'Arjun Mehta', 'arjun.mehta@example.com', '9876500245', '1992-08-17', 'Male',
        '24, Civil Lines', 'Lucknow', 'Uttar Pradesh', '226001', 'Sneha Mehta', 'Spouse',
        'LEFT', 'ACTIVE', now() - interval '283 days', now() - interval '280 days')
ON CONFLICT DO NOTHING;

INSERT INTO wallets (member_id, type)
SELECT m.id, t.type FROM members m CROSS JOIN (VALUES ('INCOME'), ('TOPUP'), ('SHOPPING')) AS t(type)
WHERE m.code = 'AYU100245'
ON CONFLICT DO NOTHING;

-- Opening balances, with the ledger entries that explain them.
WITH opening AS (
  INSERT INTO wallet_entries (code, wallet_id, type, amount, balance_after, source, ref, description, entry_date)
  SELECT CASE w.type WHEN 'INCOME' THEN 'TXN0' WHEN 'TOPUP' THEN 'TOP0' ELSE 'SHP0' END, w.id, 'CREDIT', o.amount, w.balance + o.amount,
         'opening', 'DEMO', 'Demo opening balance', now()
  FROM wallets w JOIN members m ON m.id = w.member_id
  JOIN (VALUES ('INCOME', 15000), ('TOPUP', 5000), ('SHOPPING', 500)) AS o(type, amount) ON o.type = w.type
  WHERE m.code = 'AYU100245'
  ON CONFLICT DO NOTHING
  RETURNING wallet_id, amount
)
UPDATE wallets w SET balance = w.balance + opening.amount FROM opening WHERE w.id = opening.wallet_id;

INSERT INTO users (username, member_id, display_name, email, password_hash, role, must_change_password, password_issued_at)
SELECT m.code, m.id, m.name, m.email, '$2a$12$RIdsvLp1miM79fH8xvIO6e1T1GJvTT4yvt7IXGk1FQH3gm4Bw2iqu', 'ROLE_USER', FALSE, now()
FROM members m WHERE m.code = 'AYU100245'
ON CONFLICT DO NOTHING;

-- Demo admin ADMIN / 12345.
INSERT INTO users (username, display_name, email, password_hash, role, must_change_password, password_issued_at)
VALUES ('ADMIN', 'Administrator', 'admin@ayuvexa.com', '$2a$12$ckHm7zcJ87zoLCjgs4hXFO1d2vru9DYkuxqgfVG4iywGfMip7Ltkm', 'ROLE_ADMIN', FALSE, now())
ON CONFLICT DO NOTHING;

-- New members must not collide with the demo member's code.
SELECT setval('member_code_seq', GREATEST((SELECT last_value FROM member_code_seq), 100245));
