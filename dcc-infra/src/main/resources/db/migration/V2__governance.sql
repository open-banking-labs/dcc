create table quality_rule (
    id          uuid primary key,
    tenant_id   uuid         not null,
    code        varchar(128) not null,
    scope       varchar(32)  not null,
    target_code varchar(128) not null,
    rule_type   varchar(32)  not null,
    severity    varchar(16)  not null,
    params      text         not null,
    created_at  timestamp with time zone not null default now(),
    constraint ux_quality_rule_code unique (tenant_id, code)
);

create table audit_entry (
    id          uuid primary key,
    tenant_id   uuid         not null,
    actor       varchar(128),
    action      varchar(64)  not null,
    target_type varchar(32)  not null,
    target_code varchar(128) not null,
    detail      text,
    at          timestamp with time zone not null default now()
);

alter table change_request add column decided_at timestamp with time zone;
alter table change_request add column decision_note varchar(512);

create index ix_quality_rule_target on quality_rule (tenant_id, target_code);
create index ix_audit_target on audit_entry (tenant_id, target_code);
