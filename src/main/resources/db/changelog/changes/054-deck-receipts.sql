--liquibase formatted sql
--changeset bulba:054-deck-receipts
CREATE TABLE deck_receipts (
    player_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
    attempt_id uuid NOT NULL,
    PRIMARY KEY (player_id, attempt_id)
);
--rollback DROP TABLE deck_receipts;
