CREATE TABLE IF NOT EXISTS wkp_partition_locks
(
    id           BIGSERIAL PRIMARY KEY NOT NULL,
    bucket_id    TEXT                  NOT NULL,
    source_id    TEXT                  NOT NULL,
    topic        TEXT                  NOT NULL,
    partition_nr INT                   NOT NULL,
    deadline     TIMESTAMPTZ(6)        NULL,
    process_id   UUID                  NOT NULL,
    node_id      TEXT                  NOT NULL,
    time_changed TIMESTAMPTZ(6)        NOT NULL,

    UNIQUE (bucket_id, source_id, topic, partition_nr)
);

CREATE INDEX IF NOT EXISTS wkp_partition_locks_idx1 ON wkp_partition_locks (time_changed);

CREATE TABLE IF NOT EXISTS wkp_broken_entity_messages
(
    id            BIGSERIAL PRIMARY KEY NOT NULL,
    component_key TEXT                  NOT NULL,
    entity_key    TEXT                  NOT NULL,
    unique_key    TEXT                  NOT NULL,
    time_changed  TIMESTAMPTZ(6)        NOT NULL,

    UNIQUE (component_key, entity_key, unique_key)
);

CREATE TABLE IF NOT EXISTS wkp_processed_messages
(
    id            BIGSERIAL PRIMARY KEY NOT NULL,
    component_key TEXT                  NOT NULL,
    unique_key    TEXT                  NOT NULL,
    time_changed  TIMESTAMPTZ(6)        NOT NULL,

    UNIQUE (component_key, unique_key)
);

CREATE TABLE IF NOT EXISTS wkp_processed_messages_with_uuid
(
    id            BIGSERIAL PRIMARY KEY NOT NULL,
    component_key TEXT                  NOT NULL,
    unique_key    UUID                  NOT NULL,
    time_changed  TIMESTAMPTZ(6)        NOT NULL,

    UNIQUE (component_key, unique_key)
);
