ALTER TABLE launchpad_task
    ADD COLUMN IF NOT EXISTS closing_reason varchar(255);
