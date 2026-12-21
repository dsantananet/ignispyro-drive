-- Prototype. Timestamps are integer UNIX seconds; coordinates are a 0.01-degree grid.
CREATE TABLE incidents (
  id TEXT PRIMARY KEY NOT NULL,
  category TEXT NOT NULL CHECK(category IN ('road_obstruction','road_closure','poor_visibility','smoke_seen')),
  lat_cell INTEGER NOT NULL CHECK(lat_cell BETWEEN 3670 AND 4220),
  lon_cell INTEGER NOT NULL CHECK(lon_cell BETWEEN -980 AND -610),
  state TEXT NOT NULL DEFAULT 'pending' CHECK(state IN ('pending','approved','rejected')),
  submitted_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL CHECK(expires_at = submitted_at + 3600),
  moderated_at INTEGER
);
CREATE INDEX incidents_by_state_expiry ON incidents(state,expires_at,submitted_at);
CREATE TABLE admission_rate (
  hour INTEGER NOT NULL,
  scope TEXT NOT NULL,
  used INTEGER NOT NULL CHECK(used BETWEEN 1 AND 120),
  PRIMARY KEY (hour,scope)
);
-- Inbox bridge used only inside one SQLite statement. It is empty after each successful
-- admission and stores no persistent association between an incident and an account.
CREATE TABLE incident_intake (
  id TEXT PRIMARY KEY NOT NULL,
  category TEXT NOT NULL,
  lat_cell INTEGER NOT NULL,
  lon_cell INTEGER NOT NULL,
  submitted_at INTEGER NOT NULL,
  rate_key TEXT NOT NULL CHECK(length(rate_key) = 64 AND rate_key NOT GLOB '*[^0-9a-f]*')
);
CREATE TRIGGER limit_incident_intake BEFORE INSERT ON incident_intake BEGIN
  SELECT CASE WHEN COALESCE((
    SELECT used FROM admission_rate WHERE hour=NEW.submitted_at/3600 AND scope=NEW.rate_key
  ),0)>=3 OR COALESCE((
    SELECT used FROM admission_rate WHERE hour=NEW.submitted_at/3600 AND scope='global'
  ),0)>=120 OR (
    SELECT COUNT(*) FROM incidents WHERE state='pending' AND expires_at>NEW.submitted_at
  )>=120 THEN RAISE(IGNORE) END;
END;
CREATE TRIGGER save_incident_intake AFTER INSERT ON incident_intake BEGIN
  INSERT INTO incidents(id,category,lat_cell,lon_cell,submitted_at,expires_at)
    VALUES(NEW.id,NEW.category,NEW.lat_cell,NEW.lon_cell,NEW.submitted_at,NEW.submitted_at+3600);
  INSERT INTO admission_rate(hour,scope,used) VALUES(NEW.submitted_at/3600,NEW.rate_key,1)
    ON CONFLICT(hour,scope) DO UPDATE SET used=used+1;
  INSERT INTO admission_rate(hour,scope,used) VALUES(NEW.submitted_at/3600,'global',1)
    ON CONFLICT(hour,scope) DO UPDATE SET used=used+1;
  DELETE FROM incident_intake WHERE id=NEW.id;
END;
