-- Parakh schema v1. Source of truth: docs/design-pack.md (Data model).
-- Money is BIGINT rupees. Enums are VARCHAR + CHECK.

CREATE TABLE specialties (
  id BIGSERIAL PRIMARY KEY,
  code VARCHAR(40) UNIQUE NOT NULL,
  name_en VARCHAR(80) NOT NULL,
  name_hi VARCHAR(80) NOT NULL
);

CREATE TABLE facilities (
  id BIGSERIAL PRIMARY KEY,
  name VARCHAR(200) NOT NULL,
  type VARCHAR(20) NOT NULL CHECK (type IN ('HOSPITAL','CLINIC','DIAGNOSTIC')),
  category VARCHAR(20) NOT NULL CHECK (category IN ('GOVT','TRUST','PRIVATE_STANDARD','PRIVATE_PREMIUM')),
  city VARCHAR(60) NOT NULL,
  address TEXT,
  lat DOUBLE PRECISION NOT NULL,
  lng DOUBLE PRECISION NOT NULL,
  pmjay_empanelled BOOLEAN NOT NULL DEFAULT FALSE,  -- synthetic, labelled in UI
  has_emergency BOOLEAN NOT NULL DEFAULT FALSE,
  rating NUMERIC(2,1),
  source VARCHAR(20) NOT NULL DEFAULT 'OSM'
);

CREATE TABLE facility_specialties (
  facility_id BIGINT REFERENCES facilities(id) ON DELETE CASCADE,
  specialty_id BIGINT REFERENCES specialties(id),
  PRIMARY KEY (facility_id, specialty_id)
);

CREATE TABLE procedures (
  id BIGSERIAL PRIMARY KEY,
  code VARCHAR(40) UNIQUE NOT NULL,
  name_en VARCHAR(120) NOT NULL,
  name_hi VARCHAR(120) NOT NULL,
  specialty_id BIGINT REFERENCES specialties(id),
  type VARCHAR(12) NOT NULL CHECK (type IN ('CONSULT','TEST','PROCEDURE')),
  typical_stay_days INT NOT NULL DEFAULT 0
);

CREATE TABLE benchmark_rates (
  id BIGSERIAL PRIMARY KEY,
  procedure_id BIGINT NOT NULL REFERENCES procedures(id),
  scheme VARCHAR(10) NOT NULL CHECK (scheme IN ('CGHS','PMJAY')),
  rate_inr BIGINT NOT NULL,
  source_name VARCHAR(120) NOT NULL,
  source_url TEXT,
  source_year INT,
  UNIQUE (procedure_id, scheme)
);

CREATE TABLE service_prices (
  id BIGSERIAL PRIMARY KEY,
  facility_id BIGINT NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
  procedure_id BIGINT NOT NULL REFERENCES procedures(id),
  room_category VARCHAR(12) NOT NULL DEFAULT 'NA' CHECK (room_category IN ('NA','GENERAL','SEMI_PRIVATE','PRIVATE')),
  price_low_inr BIGINT NOT NULL,
  price_high_inr BIGINT NOT NULL CHECK (price_high_inr >= price_low_inr),
  available BOOLEAN NOT NULL DEFAULT TRUE,
  synthetic BOOLEAN NOT NULL DEFAULT TRUE,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (facility_id, procedure_id, room_category)
);

CREATE TABLE users (
  id BIGSERIAL PRIMARY KEY,
  email VARCHAR(160) UNIQUE NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  role VARCHAR(10) NOT NULL CHECK (role IN ('PATIENT','ADMIN')),
  facility_id BIGINT REFERENCES facilities(id),  -- set for ADMIN only
  language VARCHAR(2) NOT NULL DEFAULT 'en',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE health_profiles (
  user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  age_band VARCHAR(10),
  home_city VARCHAR(60),
  has_pmjay_card BOOLEAN,
  conditions_note TEXT,  -- free text, optional
  consent_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE estimates (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
  procedure_id BIGINT NOT NULL REFERENCES procedures(id),
  facility_id BIGINT REFERENCES facilities(id),
  city_tier SMALLINT NOT NULL,
  hospital_category VARCHAR(20) NOT NULL,
  room_category VARCHAR(12) NOT NULL,
  stay_days INT NOT NULL,
  low_inr BIGINT NOT NULL, mid_inr BIGINT NOT NULL, high_inr BIGINT NOT NULL,
  confidence VARCHAR(6) NOT NULL CHECK (confidence IN ('LOW','MEDIUM','HIGH')),
  method VARCHAR(12) NOT NULL CHECK (method IN ('ML','STATISTICAL')),
  true_cost_inr BIGINT,       -- null until the true-cost step
  true_cost_inputs JSONB,     -- travel mode, attendants, days, wage
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE plans (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  estimate_id BIGINT REFERENCES estimates(id) ON DELETE SET NULL,
  title VARCHAR(120) NOT NULL,
  budget_inr BIGINT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE plan_items (
  id BIGSERIAL PRIMARY KEY,
  plan_id BIGINT NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
  title VARCHAR(160) NOT NULL,
  due_date DATE,
  done BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE expenses (
  id BIGSERIAL PRIMARY KEY,
  plan_id BIGINT NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
  category VARCHAR(20) NOT NULL CHECK (category IN ('TREATMENT','MEDICINE','TEST','TRAVEL','STAY','OTHER')),
  amount_inr BIGINT NOT NULL,
  spent_on DATE NOT NULL,
  note VARCHAR(200)
);

CREATE TABLE reminders (
  id BIGSERIAL PRIMARY KEY,
  plan_id BIGINT NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
  title VARCHAR(160) NOT NULL,
  remind_at TIMESTAMPTZ NOT NULL,
  done BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE chat_sessions (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
  language VARCHAR(2) NOT NULL DEFAULT 'en',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE chat_messages (
  id BIGSERIAL PRIMARY KEY,
  session_id BIGINT NOT NULL REFERENCES chat_sessions(id) ON DELETE CASCADE,
  sender VARCHAR(10) NOT NULL CHECK (sender IN ('USER','ASSISTANT')),
  content TEXT NOT NULL,  -- stored after name/phone stripping
  emergency BOOLEAN NOT NULL DEFAULT FALSE,
  specialty_codes VARCHAR(200),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE bill_checks (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
  facility_id BIGINT REFERENCES facilities(id),
  hospital_category VARCHAR(20) NOT NULL,
  total_billed_inr BIGINT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE bill_check_items (
  id BIGSERIAL PRIMARY KEY,
  bill_check_id BIGINT NOT NULL REFERENCES bill_checks(id) ON DELETE CASCADE,
  line_text VARCHAR(300) NOT NULL,
  amount_inr BIGINT NOT NULL,
  procedure_id BIGINT REFERENCES procedures(id),  -- null = UNKNOWN
  benchmark_low_inr BIGINT, benchmark_high_inr BIGINT,
  status VARCHAR(10) NOT NULL CHECK (status IN ('FAIR','HIGH','VERY_HIGH','UNKNOWN'))
);

CREATE TABLE audit_log (
  id BIGSERIAL PRIMARY KEY,
  user_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
  action VARCHAR(10) NOT NULL CHECK (action IN ('CREATE','UPDATE','DELETE')),
  entity VARCHAR(40) NOT NULL,
  entity_id BIGINT NOT NULL,
  payload JSONB NOT NULL,
  prev_hash CHAR(64) NOT NULL,
  hash CHAR(64) NOT NULL UNIQUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE estimate_reviews (
  id BIGSERIAL PRIMARY KEY,
  estimate_id BIGINT NOT NULL UNIQUE REFERENCES estimates(id) ON DELETE CASCADE,
  user_id BIGINT REFERENCES users(id) ON DELETE CASCADE,
  actual_total_inr BIGINT CHECK (actual_total_inr > 0),
  rating SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 5),
  within_range BOOLEAN,
  error_pct NUMERIC(6,2),
  comment VARCHAR(300),
  synthetic BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE doctors (
  id BIGSERIAL PRIMARY KEY,
  facility_id BIGINT NOT NULL REFERENCES facilities(id) ON DELETE CASCADE,
  name VARCHAR(120) NOT NULL,             -- made-up names only
  specialty_id BIGINT NOT NULL REFERENCES specialties(id),
  qualification VARCHAR(120),
  opd_days VARCHAR(40),                   -- e.g. Mon,Wed,Fri
  opd_time VARCHAR(40),                   -- e.g. 10:00-14:00
  consult_fee_inr BIGINT,
  languages VARCHAR(80),
  synthetic BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX idx_service_prices_proc ON service_prices (procedure_id, facility_id);
CREATE INDEX idx_facilities_city ON facilities (city);
CREATE INDEX idx_estimates_user ON estimates (user_id);
CREATE INDEX idx_messages_session ON chat_messages (session_id);
CREATE INDEX idx_doctors_specialty ON doctors (specialty_id, facility_id);
