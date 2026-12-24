#!/usr/bin/env python3
"""Local SQLite regression test for the D1 schema's two-device invariant."""
import pathlib
import sqlite3

ROOT = pathlib.Path(__file__).resolve().parents[1]
schema = (ROOT / "schema.sql").read_text(encoding="utf-8")
db = sqlite3.connect(":memory:")
db.executescript(schema)

db.execute(
    "INSERT INTO licenses(key_hash,email_masked,status,created_at,updated_at) VALUES(?,?,?,?,?)",
    ("hash", "", "active", 1, 1),
)

def add(device):
    db.execute(
        """INSERT INTO devices
           (license_key_hash,device_id,device_name,active,created_at,last_seen_at,deactivated_at)
           VALUES(?,?,?,1,?,?,NULL)
           ON CONFLICT(license_key_hash,device_id) DO UPDATE SET
             device_name=excluded.device_name, active=1,
             last_seen_at=excluded.last_seen_at, deactivated_at=NULL""",
        ("hash", device, device, 1, 1),
    )

add("device-000000000001")
add("device-000000000002")
try:
    add("device-000000000003")
except sqlite3.IntegrityError as exc:
    assert "DEVICE_LIMIT" in str(exc), str(exc)
else:
    raise AssertionError("Third active device was incorrectly accepted")

# Re-activating an already-active device must not consume another slot.
add("device-000000000001")

# Deactivation releases a slot; a new device can then activate.
db.execute(
    "UPDATE devices SET active=0,deactivated_at=2 WHERE license_key_hash=? AND device_id=?",
    ("hash", "device-000000000001"),
)
add("device-000000000003")

active = db.execute(
    "SELECT COUNT(*) FROM devices WHERE license_key_hash=? AND active=1", ("hash",)
).fetchone()[0]
assert active == 2, f"Expected exactly two active devices, got {active}"

# Updating an inactive device back to active must also obey the cap.
try:
    db.execute(
        "UPDATE devices SET active=1 WHERE license_key_hash=? AND device_id=?",
        ("hash", "device-000000000001"),
    )
except sqlite3.IntegrityError as exc:
    assert "DEVICE_LIMIT" in str(exc), str(exc)
else:
    raise AssertionError("Reactivation beyond the cap was incorrectly accepted")

print("PASS: two-device cap, duplicate activation, deactivation, and reactivation")
