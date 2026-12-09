-- Materialization optimistic locking + one carrier row per materialization (H2/PostgreSQL portable).

alter table materialization add column row_version bigint not null default 0;

-- Keep only the newest carrier per materialization before enforcing uniqueness:
-- latest created_at wins, ties are broken by the largest id (UUID ordering is stable in both DBs).
delete from artifact
where id in (
    select id from (
        select id,
               row_number() over (
                   partition by materialization_id
                   order by created_at desc, id desc
               ) as duplicate_rank
        from artifact
    ) ranked
    where ranked.duplicate_rank > 1
);

alter table artifact add constraint ux_artifact_materialization unique (materialization_id);
