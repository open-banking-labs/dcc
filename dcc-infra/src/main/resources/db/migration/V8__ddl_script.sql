-- DDL migration history: one immutable script per target version transition.
create table ddl_script (
    id               uuid primary key,
    tenant_id        uuid         not null,
    application_code varchar(64)  not null,
    target_ref       varchar(128) not null,
    entity_code      varchar(64)  not null,
    from_version     varchar(32),
    to_version       varchar(32)  not null,
    script_version   varchar(16)  not null,
    description      varchar(500) not null,
    dialect_code     varchar(32)  not null,
    script           text         not null,
    checksum         varchar(64)  not null,
    created_at       timestamp with time zone not null default now(),
    constraint ux_ddl_script_version unique (tenant_id, application_code, target_ref, script_version),
    constraint ux_ddl_script_change unique (
        tenant_id, application_code, target_ref, entity_code, from_version, to_version
    )
);

create index ix_ddl_script_tenant_target on ddl_script (tenant_id, application_code, target_ref, script_version);
