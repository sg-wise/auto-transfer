CREATE TABLE IF NOT EXISTS global_switch_off
(
   id               UUID           PRIMARY KEY,
   reason_key       VARCHAR(255)   DEFAULT NULL,
   display_message  VARCHAR(255)   DEFAULT NULL,
   comment          VARCHAR(255)   NOT NULL,
   last_updated_by  VARCHAR(255)   NOT NULL,
   created_time     TIMESTAMP      DEFAULT CURRENT_TIMESTAMP,
   updated_time     TIMESTAMP      DEFAULT NULL,
   conditions       TEXT           NOT NULL
);
