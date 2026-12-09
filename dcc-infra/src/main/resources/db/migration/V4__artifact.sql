create table artifact (
    id                uuid primary key,
    tenant_id         uuid         not null,
    materialization_id uuid        not null,
    kind              varchar(32)  not null,
    ref               varchar(255) not null,
    content_hash      varchar(80)  not null,
    created_at        timestamp with time zone not null default now()
);

create index ix_artifact_tenant_ref on artifact (tenant_id, ref);
