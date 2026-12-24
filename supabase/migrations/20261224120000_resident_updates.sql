-- Updates feed: what staff have done across all of a resident's own requests.

-- How far each person has read. App users can't touch the table directly, so
-- staff can't see when a resident last looked.
create table public.update_reads (
  user_id      uuid primary key references public.profiles (id) on delete cascade,
  last_seen_id bigint not null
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
         a.id > coalesce((select u.last_seen_id from public.update_reads u where u.user_id = auth.uid()), 0)
    from public.audit_log a
    join public.welfare_requests r on r.id = a.request_id
    left join public.profiles p on p.id = a.actor_id
   where r.resident_id = auth.uid()
     and a.actor_id is distinct from auth.uid()
   order by a.created_at desc, a.id desc
   limit least(greatest(p_limit, 1), 200)
$$;

-- The app sends the newest id it has shown, not "now", so an update that
-- arrives while the list is open still counts as new. Never moves backwards.
create function public.mark_updates_seen(p_last_id bigint)
returns void
language sql security definer set search_path = ''
as $$
  insert into public.update_reads as u (user_id, last_seen_id)
  select p.id, p_last_id from public.profiles p where p.id = auth.uid()
  on conflict (user_id) do update
    set last_seen_id = greatest(u.last_seen_id, excluded.last_seen_id)
$$;

revoke all on function public.my_updates(int), public.mark_updates_seen(bigint) from public, anon;
grant execute on function public.my_updates(int), public.mark_updates_seen(bigint) to authenticated;
