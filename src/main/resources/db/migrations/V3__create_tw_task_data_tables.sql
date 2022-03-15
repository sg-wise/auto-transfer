CREATE TABLE tw_task_data (
    task_id UUID PRIMARY KEY NOT NULL,
    data_format INT NOT NULL,
    data BYTEA NOT NULL
) WITH (toast_tuple_target=8160);

ALTER TABLE tw_task_data ALTER COLUMN data SET STORAGE EXTERNAL;
