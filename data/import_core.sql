BEGIN;

-- 1. Specialties
CREATE TEMP TABLE stg_specialties (
    code VARCHAR(40),
    name_en VARCHAR(80),
    name_hi VARCHAR(80)
);

\copy stg_specialties FROM 'data/specialties.csv' WITH (FORMAT csv, HEADER true, ENCODING 'UTF8');

INSERT INTO specialties (code, name_en, name_hi)
SELECT code, name_en, name_hi
FROM stg_specialties
ON CONFLICT (code) DO NOTHING;


-- 2. Facilities
CREATE TEMP TABLE stg_facilities (
    id BIGINT,
    name VARCHAR(200),
    type VARCHAR(20),
    lat DOUBLE PRECISION,
    lng DOUBLE PRECISION,
    address TEXT,
    city VARCHAR(60),
    specialties TEXT,
    category VARCHAR(20),
    pmjayempanelled BOOLEAN,
    hasemergency BOOLEAN,
    rating NUMERIC(2,1),
    source VARCHAR(20)
);

\copy stg_facilities FROM 'data/facilities.csv' WITH (FORMAT csv, HEADER true, ENCODING 'UTF8');

INSERT INTO facilities (
    id, name, type, category, city, address, lat, lng,
    pmjay_empanelled, has_emergency, rating, source
)
SELECT
    id, name, type, category, city, address, lat, lng,
    pmjayempanelled, hasemergency, rating, source
FROM stg_facilities
ON CONFLICT (id) DO NOTHING;

INSERT INTO facility_specialties (facility_id, specialty_id)
SELECT DISTINCT f.id, s.id
FROM stg_facilities f
CROSS JOIN LATERAL unnest(string_to_array(f.specialties, ';')) AS x(code)
JOIN specialties s ON s.code = trim(x.code)
ON CONFLICT DO NOTHING;


-- 3. Procedures
CREATE TEMP TABLE stg_procedures (
    code VARCHAR(40),
    name_en VARCHAR(120),
    name_hi VARCHAR(120),
    specialty VARCHAR(40),
    type VARCHAR(12),
    typical_stay_days INT
);

\copy stg_procedures FROM 'data/procedures.csv' WITH (FORMAT csv, HEADER true, ENCODING 'UTF8');

INSERT INTO procedures (
    code, name_en, name_hi, specialty_id, type, typical_stay_days
)
SELECT
    p.code, p.name_en, p.name_hi, s.id, p.type, p.typical_stay_days
FROM stg_procedures p
JOIN specialties s ON s.code = p.specialty
ON CONFLICT (code) DO NOTHING;


-- 4. Doctors
CREATE TEMP TABLE stg_doctors (
    id BIGINT,
    facility_id BIGINT,
    name VARCHAR(120),
    specialty VARCHAR(40),
    qualification VARCHAR(120),
    opd_days VARCHAR(40),
    opd_time VARCHAR(40),
    consult_fee_inr BIGINT,
    languages VARCHAR(80),
    synthetic BOOLEAN
);

\copy stg_doctors FROM 'data/doctors.csv' WITH (FORMAT csv, HEADER true, ENCODING 'UTF8');

INSERT INTO doctors (
    id, facility_id, name, specialty_id, qualification,
    opd_days, opd_time, consult_fee_inr, languages, synthetic
)
SELECT
    d.id, d.facility_id, d.name, s.id, d.qualification,
    d.opd_days, d.opd_time, d.consult_fee_inr, d.languages, d.synthetic
FROM stg_doctors d
JOIN specialties s ON s.code = d.specialty
ON CONFLICT (id) DO NOTHING;


-- 5. Benchmark rates
-- rate_inr is TEXT here because CSV contains "not found".
CREATE TEMP TABLE stg_benchmark_rates (
    procedure_code VARCHAR(40),
    scheme VARCHAR(10),
    rate_inr TEXT,
    source_name VARCHAR(120),
    source_url TEXT,
    source_year INT
);

\copy stg_benchmark_rates FROM 'data/benchmark_rates.csv' WITH (FORMAT csv, HEADER true, ENCODING 'UTF8');

INSERT INTO benchmark_rates (
    procedure_id, scheme, rate_inr, source_name, source_url, source_year
)
SELECT
    p.id,
    CASE WHEN b.scheme = 'PM-JAY' THEN 'PMJAY' ELSE b.scheme END,
    b.rate_inr::BIGINT,
    b.source_name,
    b.source_url,
    b.source_year
FROM stg_benchmark_rates b
JOIN procedures p ON p.code = b.procedure_code
WHERE b.rate_inr ~ '^[0-9]+$'
  AND b.scheme IN ('CGHS', 'PM-JAY')
ON CONFLICT (procedure_id, scheme) DO NOTHING;


-- 6. Service prices
CREATE TEMP TABLE stg_service_prices (
    facility_id BIGINT,
    procedure_code VARCHAR(40),
    room_category VARCHAR(12),
    price_low_inr BIGINT,
    price_high_inr BIGINT,
    available BOOLEAN,
    synthetic BOOLEAN
);

\copy stg_service_prices FROM 'data/service_prices.csv' WITH (FORMAT csv, HEADER true, ENCODING 'UTF8');

INSERT INTO service_prices (
    facility_id, procedure_id, room_category,
    price_low_inr, price_high_inr, available, synthetic
)
SELECT
    sp.facility_id, p.id, sp.room_category,
    sp.price_low_inr, sp.price_high_inr,
    sp.available, sp.synthetic
FROM stg_service_prices sp
JOIN procedures p ON p.code = sp.procedure_code
ON CONFLICT (facility_id, procedure_id, room_category) DO NOTHING;


-- 7. Synchronize ID sequences
SELECT setval(
    pg_get_serial_sequence('facilities', 'id'),
    (SELECT MAX(id) FROM facilities)
);

SELECT setval(
    pg_get_serial_sequence('doctors', 'id'),
    (SELECT MAX(id) FROM doctors)
);

SELECT setval(
    pg_get_serial_sequence('procedures', 'id'),
    (SELECT MAX(id) FROM procedures)
);

COMMIT;
