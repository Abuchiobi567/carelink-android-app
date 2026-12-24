-- Updates feed: what staff have done across all of a resident's own requests.

-- Which updates each person has been shown. One row per update, not a "read up
-- to id N" marker: ids are handed out before commit, so a lower id can appear
-- after a higher one was read, and a marker would hide it for good. App users
-- can't touch the table directly, so staff can't see whether a resident looked.
create table public.update_reads (
  user_id  uuid   not null references public.profiles (id) on delete cascade,
  audit_id bigint not null references public.audit_log (id) on delete cascade,
  primary key (user_id, audit_id)
);
alter table public.update_reads enable row level security;
revoke all on public.update_reads from anon, authenticated;

-- Newest first. Like request_activity(), it names a role, never a person, and
-- leaves out the internal details. The resident's own steps aren't news to them.
create function public.my_updates(p_limit int default 50)
returns table (
  id bigint, request_id bigint, title text, action text,
  created_at timestamptz, actor text, is_new boolean
)
language sql stable security definer set search_path = ''
as $$
  select a.id, r.id, r.title, a.action, a.created_at,
         case p.role
           when 'CARE_COORDINATOR' then 'A care coordinator'
           when 'SUPPORT_WORKER' then 'A support worker'
           when 'SAFEGUARDING_REVIEWER' then 'A safeguarding reviewer'
           else 'CareLink'
         end,
         not exists (select 1 from public.update_reads u where u.user_id = auth.uid() and u.audit_id = a.id)
    from public.audit_log a
    join public.welfare_requests r on r.id = a.request_id
    left join public.profiles p on p.id = a.actor_id
   where r.resident_id = auth.uid()
     and a.actor_id is distinct from auth.uid()
   order by a.created_at desc, a.id desc
   limit least(greatest(p_limit, 1), 200)
$$;

-- The app sends the ids it has shown; ids that aren't the caller's own updates
-- are ignored.
create function public.mark_updates_seen(p_ids bigint[])
returns void
language sql security definer set search_path = ''
as $$
  insert into public.update_reads (user_id, audit_id)
  select auth.uid(), a.id
    from public.audit_log a
    join public.welfare_requests r on r.id = a.request_id
   where a.id = any (p_ids)
     and r.resident_id = auth.uid()
     and a.actor_id is distinct from auth.uid()
  on conflict do nothing
$$;

revoke all on function public.my_updates(int), public.mark_updates_seen(bigint[]) from public, anon;
grant execute on function public.my_updates(int), public.mark_updates_seen(bigint[]) to authenticated;
