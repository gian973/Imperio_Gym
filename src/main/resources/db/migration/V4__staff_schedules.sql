ALTER TABLE members ADD COLUMN role VARCHAR(16) NOT NULL DEFAULT 'MEMBER'
    CHECK (role IN ('MEMBER', 'ADMIN', 'COACH'));
CREATE TABLE class_schedules (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    class_date DATE NOT NULL,
    starts_at TIME NOT NULL,
    ends_at TIME NOT NULL,
    capacity INTEGER NOT NULL CHECK (capacity > 0),
    created_by UUID NOT NULL REFERENCES members(id),
    CHECK (ends_at > starts_at)
);
CREATE INDEX schedules_date ON class_schedules(class_date, starts_at);
