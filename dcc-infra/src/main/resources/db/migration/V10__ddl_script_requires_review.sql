-- DDL scripts that cannot be executed without a human review (manual migration plans).
alter table ddl_script add column requires_review boolean not null default false;
