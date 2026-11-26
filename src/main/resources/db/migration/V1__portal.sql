CREATE TABLE members (
 id UUID PRIMARY KEY, email VARCHAR(254) NOT NULL UNIQUE, name VARCHAR(100) NOT NULL,
 password_hash VARCHAR(255) NOT NULL, whatsapp BOOLEAN NOT NULL DEFAULT FALSE,
 phone VARCHAR(20) NOT NULL DEFAULT '', notice7 BOOLEAN NOT NULL DEFAULT TRUE, notice1 BOOLEAN NOT NULL DEFAULT TRUE,
 CONSTRAINT email_normalized CHECK (email = lower(email))
);
CREATE TABLE plans (
 id VARCHAR(32) PRIMARY KEY, name VARCHAR(100) NOT NULL, months INTEGER NOT NULL CHECK(months > 0),
 price NUMERIC(10,2) NOT NULL CHECK(price > 0), list_price NUMERIC(10,2) NOT NULL CHECK(list_price >= price)
);
CREATE TABLE memberships (
 id UUID PRIMARY KEY, member_id UUID NOT NULL UNIQUE REFERENCES members(id), plan_id VARCHAR(32) NOT NULL REFERENCES plans(id),
 starts_on DATE NOT NULL, ends_on DATE NOT NULL, status VARCHAR(32) NOT NULL CHECK(status IN ('ACTIVA','SUSPENDIDA','CANCELADA')),
 CHECK(ends_on >= starts_on)
);
CREATE TABLE purchase_intents (
 id UUID PRIMARY KEY, member_id UUID NOT NULL REFERENCES members(id), plan_id VARCHAR(32) NOT NULL REFERENCES plans(id),
 amount NUMERIC(10,2) NOT NULL CHECK(amount > 0), months INTEGER NOT NULL CHECK(months > 0),
 kind VARCHAR(32) NOT NULL CHECK(kind IN ('COMPRA','RENOVACION')),
 status VARCHAR(32) NOT NULL CHECK(status IN ('PENDIENTE_DE_PAGO')), created_at TIMESTAMP WITH TIME ZONE NOT NULL,
 UNIQUE(member_id,plan_id,kind,status)
);
CREATE INDEX intents_member ON purchase_intents(member_id,created_at);
CREATE TABLE freeze_requests (
 id UUID PRIMARY KEY, member_id UUID NOT NULL REFERENCES members(id), membership_id UUID NOT NULL REFERENCES memberships(id),
 kind VARCHAR(32) NOT NULL CHECK(kind IN ('Salud','Viaje')), starts_on DATE NOT NULL, ends_on DATE NOT NULL,
 reason VARCHAR(1000) NOT NULL CHECK(length(trim(reason)) >= 10), status VARCHAR(32) NOT NULL CHECK(status IN ('ENVIADA','EN_REVISION','APROBADA','RECHAZADA')),
 rejection VARCHAR(255), created_at TIMESTAMP WITH TIME ZONE NOT NULL,
 file_path VARCHAR(255) UNIQUE, file_name VARCHAR(255), file_type VARCHAR(100), file_size BIGINT,
 CHECK(ends_on >= starts_on),
 CHECK((file_path IS NULL AND file_name IS NULL AND file_type IS NULL AND file_size IS NULL) OR
 (file_path IS NOT NULL AND file_name IS NOT NULL AND file_type IN ('application/pdf','image/jpeg','image/png') AND file_size BETWEEN 1 AND 5242880))
);
CREATE INDEX freezes_member ON freeze_requests(member_id,created_at);
