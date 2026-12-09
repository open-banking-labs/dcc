create table plan (
    code                  varchar(64) primary key,
    name                  varchar(255) not null,
    max_entities          integer not null,
    max_calls_per_month   integer not null,
    monthly_price_cents   bigint not null
);

insert into plan (code, name, max_entities, max_calls_per_month, monthly_price_cents)
values ('free', 'Free', 50, 10000, 0),
       ('pro', 'Pro', 5000, 1000000, 9900);

create table metering_record (
    id         uuid primary key,
    tenant_id  uuid         not null,
    metric     varchar(64)  not null,
    quantity   integer      not null,
    period     varchar(7)   not null,
    created_at timestamp with time zone not null default now(),
    constraint ux_metering unique (tenant_id, metric, period)
);

create table invoice (
    id          uuid primary key,
    tenant_id   uuid        not null,
    period      varchar(7)  not null,
    total_cents bigint      not null,
    status      varchar(32) not null,
    created_at  timestamp with time zone not null default now(),
    constraint ux_invoice unique (tenant_id, period)
);

create table invoice_line (
    invoice_id      uuid        not null,
    metric          varchar(64) not null,
    quantity        integer     not null,
    unit_price_cents bigint     not null,
    amount_cents    bigint      not null,
    constraint fk_invoice_line foreign key (invoice_id) references invoice (id) on delete cascade
);
