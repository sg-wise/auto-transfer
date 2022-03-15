CREATE TABLE outgoing_message_0_0 (
  id BIGSERIAL PRIMARY KEY,
  message BYTEA NOT NULL
) WITH (autovacuum_analyze_threshold=2000000000, autovacuum_vacuum_threshold=100000, toast_tuple_target=8160);

ALTER TABLE outgoing_message_0_0 ALTER COLUMN id SET (n_distinct=1000000);
VACUUM FULL outgoing_message_0_0;

CREATE TABLE outgoing_message_0_1 (
  id BIGSERIAL PRIMARY KEY,
  message BYTEA NOT NULL
) WITH (autovacuum_analyze_threshold=2000000000, autovacuum_vacuum_threshold=100000, toast_tuple_target=8160);

ALTER TABLE outgoing_message_0_1 ALTER COLUMN id SET (n_distinct=1000000);
VACUUM FULL outgoing_message_0_1;

CREATE TABLE outgoing_message_1_0 (
  id BIGSERIAL PRIMARY KEY,
  message BYTEA NOT NULL
) WITH (autovacuum_analyze_threshold=2000000000, autovacuum_vacuum_threshold=100000, toast_tuple_target=8160);

ALTER TABLE outgoing_message_1_0 ALTER COLUMN id SET (n_distinct=1000000);
VACUUM FULL outgoing_message_1_0;

CREATE TABLE outgoing_message_1_1 (
  id BIGSERIAL PRIMARY KEY,
  message BYTEA NOT NULL
) WITH (autovacuum_analyze_threshold=2000000000, autovacuum_vacuum_threshold=100000, toast_tuple_target=8160);

ALTER TABLE outgoing_message_1_1 ALTER COLUMN id SET (n_distinct=1000000);
VACUUM FULL outgoing_message_1_1;


ALTER TABLE outgoing_message_0_0 ALTER COLUMN message SET STORAGE EXTERNAL;
ALTER TABLE outgoing_message_0_1 ALTER COLUMN message SET STORAGE EXTERNAL;
ALTER TABLE outgoing_message_1_0 ALTER COLUMN message SET STORAGE EXTERNAL;
ALTER TABLE outgoing_message_1_1 ALTER COLUMN message SET STORAGE EXTERNAL;
