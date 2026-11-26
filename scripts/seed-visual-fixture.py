"""Prepare a membership only for the disposable account created by visual-qa.cjs."""

from pathlib import Path
import json
import re

account = json.loads(Path(".tools/qa-account.json").read_text())
email = account["email"]
assert re.fullmatch(r"visual\.[0-9]+@example\.test", email)
sql = f"""INSERT INTO gym.memberships(id,member_id,plan_id,starts_on,ends_on,status)
SELECT RANDOM_UUID(), id, 'monthly', CURRENT_DATE - 5, CURRENT_DATE + 25, 'ACTIVA'
FROM gym.members WHERE email='{email}'
AND NOT EXISTS (SELECT 1 FROM gym.memberships WHERE member_id=gym.members.id);
"""
Path(".tools/visual-fixture.sql").write_text(sql, encoding="utf-8")
