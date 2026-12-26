-- Section 4.6 of MLM_ARCHITECTURE_AND_API_SPEC.md.
-- created_at and updated_at are added to every table by V6.

CREATE TABLE countries (code VARCHAR(12) PRIMARY KEY, name VARCHAR(80) NOT NULL UNIQUE, dial_code VARCHAR(6), active BOOLEAN NOT NULL DEFAULT TRUE);
CREATE TABLE states (code VARCHAR(12) PRIMARY KEY, name VARCHAR(80) NOT NULL, country_code VARCHAR(12) NOT NULL REFERENCES countries(code), active BOOLEAN NOT NULL DEFAULT TRUE, UNIQUE (country_code, name));
CREATE TABLE cities (code VARCHAR(12) PRIMARY KEY, name VARCHAR(80) NOT NULL, state_code VARCHAR(12) NOT NULL REFERENCES states(code), active BOOLEAN NOT NULL DEFAULT TRUE, UNIQUE (state_code, name));
CREATE TABLE company_banks (
  code VARCHAR(12) PRIMARY KEY, bank_name VARCHAR(120) NOT NULL, account_name VARCHAR(120) NOT NULL,
  account_number VARCHAR(18) NOT NULL, ifsc VARCHAR(11) NOT NULL, branch VARCHAR(160), upi VARCHAR(80),
  active BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE support_tickets (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, code VARCHAR(12) NOT NULL UNIQUE,  -- TKT1077
  member_id BIGINT NOT NULL REFERENCES members(id),
  kind VARCHAR(12) NOT NULL CHECK (kind IN ('COMPLAINT','SUGGESTION')),
  subject VARCHAR(160) NOT NULL, message TEXT NOT NULL,
  status VARCHAR(10) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','RESOLVED')),
  reply TEXT, replied_by BIGINT REFERENCES users(id), replied_at TIMESTAMPTZ
);
CREATE TABLE enquiries (
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, code VARCHAR(12) NOT NULL UNIQUE,  -- ENQ3001
  name VARCHAR(120) NOT NULL, email VARCHAR(160) NOT NULL, mobile VARCHAR(10) NOT NULL,
  subject VARCHAR(160) NOT NULL, message TEXT NOT NULL,
  status VARCHAR(10) NOT NULL DEFAULT 'OPEN', reply TEXT
);
CREATE TABLE audit_log (                                  -- every admin write
  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id BIGINT NOT NULL REFERENCES users(id), action VARCHAR(60) NOT NULL,
  entity VARCHAR(40) NOT NULL, entity_ref VARCHAR(40) NOT NULL,
  before_data JSONB, after_data JSONB, ip VARCHAR(45), at TIMESTAMPTZ NOT NULL
);
CREATE TABLE idempotency_keys (
  user_id BIGINT NOT NULL REFERENCES users(id), key VARCHAR(80) NOT NULL,
  request_hash CHAR(64) NOT NULL, response_status INT, response_body JSONB, expires_at TIMESTAMPTZ NOT NULL,
  PRIMARY KEY (user_id, key)
);
