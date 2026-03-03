ALTER TABLE launchpad_task
    ADD COLUMN IF NOT EXISTS currency varchar(3),
    ADD COLUMN IF NOT EXISTS amount numeric(19, 2);
