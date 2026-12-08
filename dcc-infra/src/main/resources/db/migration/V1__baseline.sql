-- DCC v2 baseline. Snapshot persistence + projection tables (ADR-0008).
-- Portable between PostgreSQL and H2 (PostgreSQL mode).

create table tenant (
    id            uuid primary key,
    code          varchar(64)  not null,
    name          varchar(255) not null,
    status        varchar(32)  not null,
    plan_code     varchar(64),
    created_at    timestamp with time zone not null default now(),
    constraint ux_tenant_code unique (code)
);

create table concept (
    id            uuid primary key,
    tenant_id     uuid         not null,
    code          varchar(64)  not null,
    name          varchar(255) not null,
    definition    text         not null,
    domain_code   varchar(64),
    owner         varchar(128) not null,
    sensitivity   varchar(32)  not null,
    status        varchar(32)  not null,
    created_at    timestamp with time zone not null default now(),
    updated_at    timestamp with time zone not null default now(),
    constraint ux_concept_code unique (tenant_id, code)
);

create table concept_alias (
    tenant_id     uuid         not null,
    concept_id    uuid         not null,
    alias         varchar(128) not null,
    constraint pk_concept_alias primary key (concept_id, alias),
    constraint ux_concept_alias unique (tenant_id, alias),
    constraint fk_concept_alias_concept foreign key (concept_id) references concept (id) on delete cascade
);

create table dictionary_item (
    id            uuid primary key,
    tenant_id     uuid         not null,
    code          varchar(64)  not null,
    name          varchar(255) not null,
    data_type     varchar(32)  not null,
    length        integer,
    precision     integer,
    scale         integer,
    required      boolean      not null,
    pattern       varchar(512),
    sensitivity   varchar(32)  not null,
    status        varchar(32)  not null,
    created_at    timestamp with time zone not null default now(),
    updated_at    timestamp with time zone not null default now(),
    constraint ux_dictionary_code unique (tenant_id, code)
);

create table dictionary_enum_value (
    item_id       uuid         not null,
    code          varchar(64)  not null,
    label         varchar(255) not null,
    sort_order    integer      not null,
    constraint pk_dictionary_enum_value primary key (item_id, code),
    constraint fk_enum_item foreign key (item_id) references dictionary_item (id) on delete cascade
);

create table logical_entity (
    id              uuid primary key,
    tenant_id       uuid         not null,
    code            varchar(64)  not null,
    concept_code    varchar(64)  not null,
    name            varchar(255) not null,
    description     text,
    extends_code    varchar(64),
    status          varchar(32)  not null,
    current_version varchar(32)  not null,
    created_at      timestamp with time zone not null default now(),
    constraint ux_entity_code unique (tenant_id, code)
);

create table logical_entity_version (
    id            uuid primary key,
    entity_id     uuid         not null,
    version       varchar(32)  not null,
    content       text         not null,
    content_hash  varchar(80)  not null,
    status        varchar(32)  not null,
    message       varchar(512),
    created_by    varchar(128),
    created_at    timestamp with time zone not null default now(),
    constraint ux_entity_version unique (entity_id, version),
    constraint fk_entity_version_entity foreign key (entity_id) references logical_entity (id) on delete cascade
);

create table entity_field_projection (
    entity_id       uuid        not null,
    version         varchar(32) not null,
    field_code      varchar(64) not null,
    dictionary_code varchar(64),
    required        boolean     not null,
    identity        boolean     not null,
    sensitivity     varchar(32) not null,
    constraint pk_entity_field_projection primary key (entity_id, version, field_code),
    constraint fk_field_projection_entity foreign key (entity_id) references logical_entity (id) on delete cascade
);

create table materialization (
    id               uuid primary key,
    tenant_id        uuid         not null,
    entity_code      varchar(64)  not null,
    entity_version   varchar(32)  not null,
    application_code varchar(64)  not null,
    target_kind      varchar(32)  not null,
    target_name      varchar(128) not null,
    content          text         not null,
    content_hash     varchar(80)  not null,
    created_at       timestamp with time zone not null default now(),
    constraint ux_materialization_target unique (tenant_id, application_code, target_kind, target_name)
);

create table reference (
    id            uuid primary key,
    tenant_id     uuid        not null,
    from_kind     varchar(32) not null,
    from_code     varchar(64) not null,
    from_field    varchar(64) not null default '',
    to_kind       varchar(32) not null,
    to_code       varchar(64) not null,
    created_at    timestamp with time zone not null default now(),
    constraint ux_reference unique (tenant_id, from_kind, from_code, from_field, to_kind, to_code)
);

create table change_request (
    id            uuid primary key,
    tenant_id     uuid         not null,
    target_type   varchar(32)  not null,
    target_code   varchar(64)  not null,
    change_kind   varchar(32)  not null,
    diff          text         not null,
    status        varchar(32)  not null,
    requested_by  varchar(128),
    decided_by    varchar(128),
    created_at    timestamp with time zone not null default now()
);

create index ix_concept_tenant on concept (tenant_id);
create index ix_dictionary_tenant on dictionary_item (tenant_id);
create index ix_entity_tenant on logical_entity (tenant_id);
create index ix_materialization_tenant on materialization (tenant_id);
create index ix_reference_to on reference (tenant_id, to_kind, to_code);
create index ix_reference_from on reference (tenant_id, from_kind, from_code);
create index ix_change_request_target on change_request (tenant_id, target_type, target_code);
