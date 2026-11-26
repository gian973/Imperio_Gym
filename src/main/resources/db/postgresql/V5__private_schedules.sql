REVOKE ALL ON gym.class_schedules FROM PUBLIC;
DO $$ BEGIN
 IF EXISTS (SELECT FROM pg_roles WHERE rolname='anon') THEN
  REVOKE ALL ON gym.class_schedules FROM anon;
 END IF;
 IF EXISTS (SELECT FROM pg_roles WHERE rolname='authenticated') THEN
  REVOKE ALL ON gym.class_schedules FROM authenticated;
 END IF;
END $$;
ALTER TABLE gym.class_schedules ENABLE ROW LEVEL SECURITY;
