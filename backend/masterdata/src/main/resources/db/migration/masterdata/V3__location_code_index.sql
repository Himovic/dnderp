-- Scanned location codes are resolved per company (mobile terminals, putaway, picking).
CREATE INDEX location_code_idx ON location (code);
