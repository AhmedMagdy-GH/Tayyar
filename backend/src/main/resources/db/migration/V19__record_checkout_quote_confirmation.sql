ALTER TABLE checkout_receipts ADD COLUMN quote_version VARCHAR(64)
 CHECK (quote_version ~ '^[0-9a-f]{64}$');
