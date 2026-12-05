REVOKE ALL ON gym.demo_payment_credentials FROM PUBLIC;
DO $$ BEGIN
 IF EXISTS (SELECT FROM pg_roles WHERE rolname='anon') THEN
  REVOKE ALL ON gym.demo_payment_credentials FROM anon;
 END IF;
 IF EXISTS (SELECT FROM pg_roles WHERE rolname='authenticated') THEN
  REVOKE ALL ON gym.demo_payment_credentials FROM authenticated;
 END IF;
END $$;
ALTER TABLE gym.demo_payment_credentials ENABLE ROW LEVEL SECURITY;
