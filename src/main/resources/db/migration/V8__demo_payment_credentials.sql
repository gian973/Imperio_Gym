CREATE TABLE demo_payment_credentials (
 id VARCHAR(40) PRIMARY KEY,
 method VARCHAR(16) NOT NULL CHECK(method IN ('card','yape','plin')),
 identifier VARCHAR(32) NOT NULL,
 holder VARCHAR(100) NOT NULL DEFAULT '',
 expiry VARCHAR(5) NOT NULL DEFAULT '',
 secret VARCHAR(6) NOT NULL,
 outcome VARCHAR(16) NOT NULL CHECK(outcome IN ('approved','failed')),
 UNIQUE(method, identifier, holder)
);
ALTER TABLE payment_orders ADD COLUMN payment_method VARCHAR(16);
