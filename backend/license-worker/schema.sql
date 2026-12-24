PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS licenses (
  key_hash TEXT PRIMARY KEY,
  email_masked TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'revoked')),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS devices (
  license_key_hash TEXT NOT NULL,
  device_id TEXT NOT NULL,
  device_name TEXT NOT NULL DEFAULT '',
  active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0, 1)),
  created_at INTEGER NOT NULL,
  last_seen_at INTEGER NOT NULL,
  deactivated_at INTEGER,
  PRIMARY KEY (license_key_hash, device_id),
  FOREIGN KEY (license_key_hash) REFERENCES licenses(key_hash) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_devices_license_active
  ON devices (license_key_hash, active);

-- Enforce the two-device limit inside SQLite itself. D1 serializes writes;
-- these triggers also protect against future code paths that bypass Worker checks.
CREATE TRIGGER IF NOT EXISTS enforce_two_active_devices_insert
BEFORE INSERT ON devices
WHEN NEW.active = 1
BEGIN
  SELECT CASE WHEN (
    SELECT COUNT(*) FROM devices
    WHERE license_key_hash = NEW.license_key_hash AND active = 1
  ) >= 2 THEN RAISE(ABORT, 'DEVICE_LIMIT') END;
END;

CREATE TRIGGER IF NOT EXISTS enforce_two_active_devices_update
BEFORE UPDATE OF active ON devices
WHEN NEW.active = 1 AND OLD.active <> 1
BEGIN
  SELECT CASE WHEN (
    SELECT COUNT(*) FROM devices
    WHERE license_key_hash = NEW.license_key_hash
      AND active = 1
      AND device_id <> NEW.device_id
  ) >= 2 THEN RAISE(ABORT, 'DEVICE_LIMIT') END;
END;
