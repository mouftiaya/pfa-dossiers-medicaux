-- Version 8: every change to the databases only ADDS nullable columns. Nothing is dropped, renamed or reset.
-- The services add these columns by themselves at startup (spring.jpa.hibernate.ddl-auto: update), so you normally
-- run nothing. This script is for a database managed by hand (e.g. phpMyAdmin) or to review what changes.
-- MySQL / MariaDB syntax; for PostgreSQL replace DATETIME with TIMESTAMP and TIME stays TIME.

-- consultationdb
ALTER TABLE consultations
  ADD COLUMN status VARCHAR(20) NULL,
  ADD COLUMN appointment_time TIME NULL,
  ADD COLUMN symptoms VARCHAR(2000) NULL,
  ADD COLUMN observations VARCHAR(2000) NULL,
  ADD COLUMN treatment VARCHAR(2000) NULL,
  ADD COLUMN recommendations VARCHAR(2000) NULL,
  ADD COLUMN follow_up VARCHAR(1000) NULL,
  ADD COLUMN follow_up_date DATE NULL,
  ADD COLUMN completed_by VARCHAR(255) NULL,
  ADD COLUMN completed_at DATETIME NULL,
  ADD COLUMN updated_at DATETIME NULL;
-- existing visits were already held: the service fills this itself at startup, only where status is empty
UPDATE consultations SET status = 'COMPLETED' WHERE status IS NULL;

-- patientdb
ALTER TABLE patients
  ADD COLUMN medical_conditions VARCHAR(1000) NULL,
  ADD COLUMN emergency_contact_name VARCHAR(150) NULL,
  ADD COLUMN emergency_contact_phone VARCHAR(30) NULL,
  ADD COLUMN emergency_contact_relation VARCHAR(50) NULL;

-- notificationdb
ALTER TABLE alerts
  ADD COLUMN read_at DATETIME NULL,
  ADD COLUMN read_by VARCHAR(100) NULL;

-- authdb
ALTER TABLE audit_logs
  ADD COLUMN resource VARCHAR(120) NULL,
  ADD COLUMN outcome VARCHAR(20) NULL;

-- aidb
ALTER TABLE ai_suggestions
  ADD COLUMN structured_json VARCHAR(12000) NULL;
