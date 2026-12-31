--liquibase formatted sql
--changeset bulba:053-deck-devices
ALTER TABLE deck_sessions
    ADD COLUMN device_id uuid NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    ADD COLUMN model varchar(64) NOT NULL DEFAULT 'Bulba Deck nano',
    ADD COLUMN linked_at timestamptz;
-- Existing C6 sessions have always been issued for exactly 90 days.
UPDATE deck_sessions SET linked_at = expires_at - interval '90 days';
ALTER TABLE deck_sessions ALTER COLUMN linked_at SET DEFAULT now(), ALTER COLUMN linked_at SET NOT NULL;
--rollback ALTER TABLE deck_sessions DROP COLUMN linked_at, DROP COLUMN model, DROP COLUMN device_id;
