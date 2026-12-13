-- PocketWallet Normalized PostgreSQL Schema (DBA-Reviewed)
-- Ready for Neon Postgres / Supabase Postgres via DATABASE_URL.
-- All currency amounts are stored as exact integer paise (BIGINT, 1 INR = 100 paise).

CREATE TABLE IF NOT EXISTS users (
  user_id                 TEXT PRIMARY KEY,
  name                    TEXT NOT NULL CHECK (char_length(name) BETWEEN 2 AND 40),
  mobile                  TEXT NOT NULL UNIQUE CHECK (mobile ~ '^[6-9][0-9]{9}$'),
  role                    TEXT NOT NULL CHECK (role IN ('PARENT', 'STUDENT')),
  pin_hash                TEXT NOT NULL,
  pin_salt                TEXT NOT NULL,
  failed_attempts         INTEGER NOT NULL DEFAULT 0 CHECK (failed_attempts >= 0),
  locked                  BOOLEAN NOT NULL DEFAULT FALSE,
  locked_until            TIMESTAMPTZ,
  parent_id               TEXT REFERENCES users(user_id) ON DELETE SET NULL,
  wallet_id               TEXT NOT NULL UNIQUE,
  balance_paise           BIGINT NOT NULL DEFAULT 0 CHECK (balance_paise >= 0 AND balance_paise <= 20000000),
  low_balance_threshold   BIGINT NOT NULL DEFAULT 0 CHECK (low_balance_threshold >= 0),
  monthly_allowance_paise BIGINT NOT NULL DEFAULT 0 CHECK (monthly_allowance_paise >= 0),
  last_allowance_month    TEXT,
  removed                 BOOLEAN NOT NULL DEFAULT FALSE,
  created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_users_parent ON users(parent_id) WHERE parent_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS category_caps (
  student_id  TEXT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  category    TEXT NOT NULL CHECK (category IN ('TRAVEL', 'FOOD', 'MISC')),
  cap_paise   BIGINT NOT NULL CHECK (cap_paise >= 100),
  PRIMARY KEY (student_id, category)
);

CREATE TABLE IF NOT EXISTS custom_categories (
  student_id  TEXT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  name        TEXT NOT NULL CHECK (char_length(name) BETWEEN 2 AND 20),
  PRIMARY KEY (student_id, name)
);

CREATE TABLE IF NOT EXISTS transactions (
  txn_id          TEXT PRIMARY KEY,
  receipt_code    TEXT NOT NULL UNIQUE,
  type            TEXT NOT NULL CHECK (type IN ('ADD_MONEY', 'TRANSFER_TO_CHILD', 'SPEND', 'REQUEST_PAYOUT', 'WALLET_TRANSFER', 'CHILD_REMOVED')),
  from_user_id    TEXT REFERENCES users(user_id) ON DELETE SET NULL,
  to_user_id      TEXT REFERENCES users(user_id) ON DELETE SET NULL,
  from_name       TEXT NOT NULL,
  to_name         TEXT NOT NULL,
  amount_paise    BIGINT NOT NULL CHECK (amount_paise > 0),
  category        TEXT CHECK (category IN ('TRAVEL', 'FOOD', 'MISC')),
  custom_category TEXT,
  pay_method      TEXT,
  status          TEXT NOT NULL CHECK (status IN ('SUCCESS', 'FAILED', 'ROLLED_BACK')),
  note            TEXT,
  created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_txn_from_time ON transactions(from_user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_txn_to_time   ON transactions(to_user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS money_requests (
  request_id     TEXT PRIMARY KEY,
  student_id     TEXT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  parent_id      TEXT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  amount_paise   BIGINT NOT NULL CHECK (amount_paise > 0),
  category       TEXT NOT NULL CHECK (category IN ('TRAVEL', 'FOOD', 'MISC')),
  reason         TEXT NOT NULL,
  status         TEXT NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
  parent_remark  TEXT,
  cap_raised     BOOLEAN NOT NULL DEFAULT FALSE,
  payout_txn_id  TEXT REFERENCES transactions(txn_id) ON DELETE SET NULL,
  created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  resolved_at    TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_req_parent_status ON money_requests(parent_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_req_student_time  ON money_requests(student_id, created_at DESC);

CREATE TABLE IF NOT EXISTS savings_goals (
  goal_id       TEXT PRIMARY KEY,
  student_id    TEXT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  title         TEXT NOT NULL CHECK (char_length(title) BETWEEN 1 AND 24),
  target_paise  BIGINT NOT NULL CHECK (target_paise > 0),
  saved_paise   BIGINT NOT NULL DEFAULT 0 CHECK (saved_paise >= 0),
  color_key     TEXT NOT NULL DEFAULT 'travel',
  created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_goals_student ON savings_goals(student_id);

CREATE TABLE IF NOT EXISTS notifications (
  notif_id    TEXT PRIMARY KEY,
  user_id     TEXT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  type        TEXT NOT NULL,
  message     TEXT NOT NULL,
  is_read     BOOLEAN NOT NULL DEFAULT FALSE,
  created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_notif_user_time ON notifications(user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS private_notes (
  user_id     TEXT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  txn_id      TEXT NOT NULL REFERENCES transactions(txn_id) ON DELETE CASCADE,
  note_text   TEXT NOT NULL CHECK (char_length(note_text) <= 100),
  updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  PRIMARY KEY (user_id, txn_id)
);

CREATE TABLE IF NOT EXISTS sessions (
  token_hash  TEXT PRIMARY KEY,
  user_id     TEXT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  expires_at  TIMESTAMPTZ NOT NULL,
  created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_sessions_expiry ON sessions(expires_at);

-- Atomic state snapshot store for unified Postgres/Blob serverless compatibility
CREATE TABLE IF NOT EXISTS pw_store_state (
  id          INTEGER PRIMARY KEY CHECK (id = 1),
  version     BIGINT NOT NULL DEFAULT 1,
  payload     JSONB NOT NULL,
  updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
