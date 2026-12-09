create table export_job (
    id               uuid primary key,
    tenant_id        uuid         not null,
    type             varchar(32)  not null,
    format           varchar(32)  not null,
    application_code varchar(128),
    codes            varchar(2000),
    all_scope        boolean      not null,
    status           varchar(32)  not null,
    file_name        varchar(255),
    error            varchar(1000),
    created_at       timestamp with time zone not null default now()
);

create index ix_export_job_tenant_created on export_job (tenant_id, created_at);
