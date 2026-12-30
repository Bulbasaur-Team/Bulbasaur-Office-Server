--liquibase formatted sql
--changeset bulba:052-deck
CREATE TABLE deck_sessions (
    key_hash varchar(64) PRIMARY KEY,
    player_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
    expires_at timestamptz NOT NULL DEFAULT (now() + interval '90 days')
);
CREATE INDEX deck_sessions_player ON deck_sessions(player_id);
--rollback DROP TABLE deck_sessions;
