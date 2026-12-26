-- Data every environment needs. Demo products, banks and members are in db/local.

-- Ranks from the company business plan (section 5.6).
INSERT INTO ranks (level, name, qualify_dp, self_bv, promo_bv, growth_bonus, maint_bv, maint_bonus, gift, gift_icon) VALUES
  (1, 'AYU-Spark', 2500, 500, 7000, 1000, 1500, 1000, 'Coffee Mug', 'Coffee'),
  (2, 'AYU-Crystel', 5000, 1000, 15000, 2500, 4500, 2500, 'T-Shirt', 'Shirt'),
  (3, 'AYU-Pearl', 10000, 1500, 50000, 5000, 12500, 5000, 'Company Bag', 'Backpack'),
  (4, 'AYU-Gold', NULL, 2500, 90000, 10000, 25000, 10000, 'Suit Length', 'Shirt'),
  (5, 'AYU-Elite', NULL, 3000, 180000, 20000, 50000, 20000, 'Mixer Grinder', 'CookingPot'),
  (6, 'AYU-Imperial', NULL, 4000, 450000, 40000, 100000, 40000, 'Water Heater', 'Flame'),
  (7, 'AYU-Master', NULL, 4000, 900000, 100000, 250000, 100000, 'Water Purifier', 'Droplets'),
  (8, 'AYU-Legend', NULL, 4000, 2000000, 200000, 550000, 200000, 'Refrigerator', 'Refrigerator'),
  (9, 'AYU-Emperor', NULL, 4500, 5000000, 400000, 1250000, 400000, 'Air Conditioner', 'AirVent'),
  (10, 'AYU-Grand Master', NULL, 5000, 10000000, 800000, 2700000, 800000, 'Trip 2N/3D (Gangtok)', 'Mountain'),
  (11, 'AYU-Amrit', NULL, 5000, 30000000, 1500000, 8000000, 1500000, 'Trip 2N/3D (Goa)', 'Palmtree'),
  (12, 'AYU-Shakti', NULL, 5000, 60000000, 3000000, 19000000, 3000000, 'Trip 2N/3D (Nepal)', 'MountainSnow'),
  (13, 'AYU-Tejas', NULL, 5000, 100000000, 5000000, 38500000, 5000000, 'Trip 2N/3D (Thailand)', 'Plane'),
  (14, 'AYU-Ojas', NULL, 5000, 200000000, 10000000, 76000000, 10000000, 'Trip 3N/4D (New York) with couple', 'Plane'),
  (15, 'AYU-Agni', NULL, 5000, 400000000, 20000000, 155000000, 20000000, 'Trip 4N/5D (Dubai) with couple', 'Plane');

INSERT INTO categories (code, name, icon, tone, sort_order) VALUES
  ('health-care', 'Health Care', 'HeartPulse', '#e7a93b', 1),
  ('skin-care', 'Skin Care', 'Sparkles', '#d98c7a', 2),
  ('hair-care', 'Hair Care', 'Wind', '#7a9bd9', 3),
  ('oral-care', 'Oral Care', 'Smile', '#5fb3b3', 4),
  ('agriculture-care', 'Agriculture Care', 'Sprout', '#6aa84f', 5),
  ('home-care', 'Home Care', 'House', '#8e7cc3', 6);

-- Placeholders until the company confirms its joining kits.
INSERT INTO activation_packages (code, name, amount, bv) VALUES
  ('starter', 'Starter Wellness Kit', 2500, 500),
  ('family', 'Family Care Kit', 5000, 1000),
  ('premium', 'Premium Lifecare Kit', 10000, 1500);

-- Defaults from section 5.12. An empty value means "no limit".
-- plan.confirmed stays false until the client confirms the percentages and caps.
INSERT INTO plan_settings (key, value) VALUES
  ('plan.confirmed', 'false'),
  ('matching.percent', '100'),
  ('matching.frequency', 'WEEKLY'),
  ('matching.daily_cap', ''),
  ('matching.weekly_cap', '5000'),
  ('matching.company_cap_pct', ''),
  ('direct.percent', '5'),
  ('direct.on_activation', 'true'),
  ('income.tds_rate', '0.02'),
  ('income.tds_rate_no_pan', '0.02'),
  ('income.admin_rate', '0.05'),
  ('withdrawal.min', '500'),
  ('withdrawal.charge_rate', '0.05'),
  ('withdrawal.kyc_policy', 'ALL'),
  ('activation.min_order_dp', '0'),
  ('order.payment_timeout_minutes', '15'),
  ('fund_request.min', '100');

INSERT INTO countries (code, name, dial_code) VALUES ('IN', 'India', '+91');

INSERT INTO states (code, name, country_code) VALUES
  ('ST101', 'Andhra Pradesh', 'IN'),
  ('ST102', 'Arunachal Pradesh', 'IN'),
  ('ST103', 'Assam', 'IN'),
  ('ST104', 'Bihar', 'IN'),
  ('ST105', 'Chhattisgarh', 'IN'),
  ('ST106', 'Delhi', 'IN'),
  ('ST107', 'Goa', 'IN'),
  ('ST108', 'Gujarat', 'IN'),
  ('ST109', 'Haryana', 'IN'),
  ('ST110', 'Himachal Pradesh', 'IN'),
  ('ST111', 'Jammu and Kashmir', 'IN'),
  ('ST112', 'Jharkhand', 'IN'),
  ('ST113', 'Karnataka', 'IN'),
  ('ST114', 'Kerala', 'IN'),
  ('ST115', 'Ladakh', 'IN'),
  ('ST116', 'Madhya Pradesh', 'IN'),
  ('ST117', 'Maharashtra', 'IN'),
  ('ST118', 'Manipur', 'IN'),
  ('ST119', 'Meghalaya', 'IN'),
  ('ST120', 'Mizoram', 'IN'),
  ('ST121', 'Nagaland', 'IN'),
  ('ST122', 'Odisha', 'IN'),
  ('ST123', 'Puducherry', 'IN'),
  ('ST124', 'Punjab', 'IN'),
  ('ST125', 'Rajasthan', 'IN'),
  ('ST126', 'Sikkim', 'IN'),
  ('ST127', 'Tamil Nadu', 'IN'),
  ('ST128', 'Telangana', 'IN'),
  ('ST129', 'Tripura', 'IN'),
  ('ST130', 'Uttar Pradesh', 'IN'),
  ('ST131', 'Uttarakhand', 'IN'),
  ('ST132', 'West Bengal', 'IN');
