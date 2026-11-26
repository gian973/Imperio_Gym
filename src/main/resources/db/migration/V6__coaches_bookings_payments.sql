ALTER TABLE members ADD COLUMN enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE members ADD COLUMN deleted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE members ADD COLUMN specialty VARCHAR(120) NOT NULL DEFAULT '';
ALTER TABLE class_schedules ADD COLUMN coach_id UUID REFERENCES members(id);
ALTER TABLE class_schedules ADD COLUMN room VARCHAR(80) NOT NULL DEFAULT 'Sala principal';
ALTER TABLE class_schedules ADD COLUMN cancelled BOOLEAN NOT NULL DEFAULT FALSE;
CREATE TABLE operation_lock (id INTEGER PRIMARY KEY);
INSERT INTO operation_lock(id) VALUES (1);
CREATE TABLE coach_availability (
 id UUID PRIMARY KEY, coach_id UUID NOT NULL REFERENCES members(id), available_date DATE NOT NULL,
 starts_at TIME NOT NULL, ends_at TIME NOT NULL, CHECK(ends_at > starts_at)
);
CREATE INDEX availability_coach_date ON coach_availability(coach_id,available_date);
CREATE TABLE class_bookings (
 id UUID PRIMARY KEY, schedule_id UUID NOT NULL REFERENCES class_schedules(id),
 member_id UUID NOT NULL REFERENCES members(id), status VARCHAR(16) NOT NULL CHECK(status IN ('CONFIRMADA','CANCELADA')),
 created_at TIMESTAMP WITH TIME ZONE NOT NULL, UNIQUE(schedule_id,member_id)
);
CREATE INDEX bookings_member ON class_bookings(member_id,status);
CREATE TABLE payment_orders (
 id UUID PRIMARY KEY, member_id UUID NOT NULL REFERENCES members(id), plan_id VARCHAR(32) NOT NULL REFERENCES plans(id),
 amount NUMERIC(10,2) NOT NULL CHECK(amount > 0), months INTEGER NOT NULL CHECK(months > 0),
 kind VARCHAR(32) NOT NULL CHECK(kind IN ('COMPRA','RENOVACION')),
 provider_id VARCHAR(100) UNIQUE, checkout_url VARCHAR(1000),
 status VARCHAR(32) NOT NULL CHECK(status IN ('CREADA','PENDIENTE','PAGADA','CANCELADA','REEMBOLSADA','EN_REVISION')),
 created_at TIMESTAMP WITH TIME ZONE NOT NULL, paid_at TIMESTAMP WITH TIME ZONE,
 membership_start DATE, membership_end DATE
);
