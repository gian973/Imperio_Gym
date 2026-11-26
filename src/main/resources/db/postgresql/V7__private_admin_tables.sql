REVOKE ALL ON gym.operation_lock, gym.coach_availability, gym.class_bookings, gym.payment_orders FROM PUBLIC;
DO $$ BEGIN
 IF EXISTS (SELECT FROM pg_roles WHERE rolname='anon') THEN
  REVOKE ALL ON gym.operation_lock, gym.coach_availability, gym.class_bookings, gym.payment_orders FROM anon;
 END IF;
 IF EXISTS (SELECT FROM pg_roles WHERE rolname='authenticated') THEN
  REVOKE ALL ON gym.operation_lock, gym.coach_availability, gym.class_bookings, gym.payment_orders FROM authenticated;
 END IF;
END $$;
ALTER TABLE gym.operation_lock ENABLE ROW LEVEL SECURITY;
ALTER TABLE gym.coach_availability ENABLE ROW LEVEL SECURITY;
ALTER TABLE gym.class_bookings ENABLE ROW LEVEL SECURITY;
ALTER TABLE gym.payment_orders ENABLE ROW LEVEL SECURITY;
