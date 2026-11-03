-- A subject may administer either the platform or a tenant, never both.
-- Refuse to deploy over existing conflicting grants; never delete an administrator
-- silently. The trigger covers writes that bypass the application layer, and an
-- advisory lock serializes concurrent grants for the same subject.

do $$
declare
    conflict record;
begin
    select subject,
           string_agg(role, ', ' order by role) as roles,
           string_agg(id::text, ', ' order by id) as assignment_ids
      into conflict
      from role_assignment
     where deleted_at is null
       and role in ('DCC_PLATFORM_ADMIN', 'DCC_TENANT_ADMIN')
     group by subject
    having count(distinct role) = 2
     limit 1;

    if found then
        raise exception 'administrator roles are mutually exclusive: subject % has both roles (%) in assignments %',
            conflict.subject, conflict.roles, conflict.assignment_ids
            using errcode = '23514';
    end if;
end $$;

create or replace function enforce_administrator_role_exclusivity()
returns trigger
language plpgsql
volatile
as $$
declare
    opposite_role varchar(64);
begin
    if new.deleted_at is not null
            or new.role not in ('DCC_PLATFORM_ADMIN', 'DCC_TENANT_ADMIN') then
        return new;
    end if;

    perform pg_advisory_xact_lock(
        hashtextextended('dcc.role_assignment.admin:' || new.subject, 0));

    opposite_role := case new.role
        when 'DCC_PLATFORM_ADMIN' then 'DCC_TENANT_ADMIN'
        else 'DCC_PLATFORM_ADMIN'
    end;

    if exists (
        select 1
          from role_assignment
         where subject = new.subject
           and role = opposite_role
           and deleted_at is null
           and id is distinct from new.id
    ) then
        raise exception 'administrator roles are mutually exclusive for subject %', new.subject
            using errcode = '23514';
    end if;

    return new;
end;
$$;

drop trigger if exists trg_role_assignment_administrator_exclusivity on role_assignment;
create trigger trg_role_assignment_administrator_exclusivity
    before insert or update on role_assignment
    for each row
    execute function enforce_administrator_role_exclusivity();
