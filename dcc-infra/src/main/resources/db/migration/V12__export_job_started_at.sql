alter table export_job add column started_at timestamp with time zone;

create index ix_export_job_status_started on export_job (status, started_at);
