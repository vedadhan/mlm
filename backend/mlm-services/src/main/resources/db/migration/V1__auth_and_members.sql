-- Section 4.2 of MLM_ARCHITECTURE_AND_API_SPEC.md.
-- created_at and updated_at are added to every table by V6.

CREATE TABLE users (
  id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  username             VARCHAR(50)  NOT NULL UNIQUE CHECK (username = upper(username)), -- member code, or ADMIN
  member_id            BIGINT UNIQUE,                     -- FK to members; null for admins
  display_name         VARCHAR(120) NOT NULL,
  email                VARCHAR(160) NOT NULL,
  password_hash        VARCHAR(100) NOT NULL,
  role                 VARCHAR(20)  NOT NULL CHECK (role IN ('ROLE_USER','ROLE_ADMIN')),
  must_change_password BOOLEAN      NOT NULL DEFAULT TRUE,
  password_issued_at   TIMESTAMPTZ  NOT NULL,
  failed_attempts      INT          NOT NULL DEFAULT 0,
  locked_until         TIMESTAMPTZ
);

CREATE TABLE auth_sessions (
  id          UUID PRIMARY KEY,                           -- JWT "sid"
  user_id     BIGINT NOT NULL REFERENCES users(id),
  expires_at  TIMESTAMPTZ NOT NULL,                       -- login time + 12 h
  revoked_at  TIMESTAMPTZ,
  ip          VARCHAR(45),
  user_agent  VARCHAR(255)
);

CREATE TABLE members (
  id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code          VARCHAR(12)  NOT NULL UNIQUE,             -- AYU + 6 digits, see note
  name          VARCHAR(120) NOT NULL,
  email         VARCHAR(160) NOT NULL UNIQUE CHECK (email = lower(email)),
  mobile        VARCHAR(10)  NOT NULL UNIQUE,
  dob           DATE,
  gender        VARCHAR(10),
  father_name   VARCHAR(120),                             -- from the demo screens
  alt_phone     VARCHAR(15),                              -- from the demo screens
  address       VARCHAR(255) NOT NULL DEFAULT '',
  city          VARCHAR(80),
  state         VARCHAR(80),
  country       VARCHAR(80)  NOT NULL DEFAULT 'India',
  pincode       VARCHAR(6),
  pan_encrypted BYTEA,
  nominee_name     VARCHAR(120),
  nominee_relation VARCHAR(30),
  photo_file_id BIGINT,

  -- network
  sponsor_id    BIGINT REFERENCES members(id),            -- null = the company
  parent_id     BIGINT REFERENCES members(id),            -- null = top of a tree
  position      VARCHAR(5) NOT NULL CHECK (position IN ('LEFT','RIGHT')),
  depth         INT NOT NULL DEFAULT 0,

  -- running totals, changed only by the network module
  left_count    INT    NOT NULL DEFAULT 0,
  right_count   INT    NOT NULL DEFAULT 0,
  self_bv       BIGINT NOT NULL DEFAULT 0,
  self_dp       NUMERIC(14,2) NOT NULL DEFAULT 0,
  left_bv       BIGINT NOT NULL DEFAULT 0,                -- lifetime
  right_bv      BIGINT NOT NULL DEFAULT 0,                -- lifetime
  carry_forward_left_bv  BIGINT NOT NULL DEFAULT 0,       -- unmatched after the last closing
  carry_forward_right_bv BIGINT NOT NULL DEFAULT 0,
  rank_level    INT    NOT NULL DEFAULT 0,

  status        VARCHAR(10) NOT NULL DEFAULT 'INACTIVE' CHECK (status IN ('ACTIVE','INACTIVE')),
  joined_at     TIMESTAMPTZ NOT NULL,
  activated_at  TIMESTAMPTZ,
  kyc_status    VARCHAR(15) NOT NULL DEFAULT 'NOT_UPLOADED',
  block_login      BOOLEAN NOT NULL DEFAULT FALSE,
  block_payout     BOOLEAN NOT NULL DEFAULT FALSE,
  block_withdrawal BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX ux_members_slot ON members(parent_id, position) WHERE parent_id IS NOT NULL;
CREATE INDEX ix_members_sponsor ON members(sponsor_id);
ALTER TABLE users ADD FOREIGN KEY (member_id) REFERENCES members(id);

CREATE TABLE member_bank_accounts (
  member_id       BIGINT PRIMARY KEY REFERENCES members(id),
  account_name    VARCHAR(120),
  account_encrypted BYTEA,
  account_last4   VARCHAR(4),
  account_type    VARCHAR(10) CHECK (account_type IN ('SAVINGS','CURRENT')),
  ifsc            VARCHAR(11),
  bank_name       VARCHAR(120),
  branch          VARCHAR(160)
);

CREATE TABLE stored_files (
  id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  storage_key  VARCHAR(255) NOT NULL UNIQUE,              -- private bucket or folder
  file_name    VARCHAR(255) NOT NULL,
  content_type VARCHAR(100) NOT NULL,
  size_bytes   BIGINT NOT NULL,
  sha256       CHAR(64) NOT NULL
);

ALTER TABLE members ADD FOREIGN KEY (photo_file_id) REFERENCES stored_files(id);

CREATE TABLE kyc_documents (
  id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  member_id    BIGINT NOT NULL REFERENCES members(id),
  doc_type     VARCHAR(10) NOT NULL CHECK (doc_type IN ('AADHAAR','PAN','BANK')),
  file_id      BIGINT NOT NULL REFERENCES stored_files(id),
  status       VARCHAR(10) NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED')),
  remark       VARCHAR(255),
  uploaded_at  TIMESTAMPTZ NOT NULL,
  reviewed_by  BIGINT REFERENCES users(id),
  reviewed_at  TIMESTAMPTZ,
  is_current   BOOLEAN NOT NULL DEFAULT TRUE              -- older uploads are kept
);
CREATE UNIQUE INDEX ux_kyc_current ON kyc_documents(member_id, doc_type) WHERE is_current;

CREATE TABLE join_requests (
  id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  code         VARCHAR(12) NOT NULL UNIQUE,               -- JR5001
  name VARCHAR(120) NOT NULL, email VARCHAR(160) NOT NULL, mobile VARCHAR(10) NOT NULL,
  dob DATE NOT NULL, gender VARCHAR(10) NOT NULL,
  city VARCHAR(80) NOT NULL, state VARCHAR(80) NOT NULL, pincode VARCHAR(6) NOT NULL,
  sponsor_id   BIGINT REFERENCES members(id),
  position     VARCHAR(5) NOT NULL,
  status       VARCHAR(10) NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED')),
  requested_at TIMESTAMPTZ NOT NULL,
  member_id    BIGINT REFERENCES members(id),             -- set on approval
  remark       VARCHAR(255),
  reviewed_by  BIGINT REFERENCES users(id),
  reviewed_at  TIMESTAMPTZ
);
