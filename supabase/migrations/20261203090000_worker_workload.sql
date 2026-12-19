-- Coordinator workload view (Phase 5): how much each support worker has on.
--
-- Security invoker, so row-level security still applies to every table it
-- reads; on top of that it returns rows only to coordinators and reviewers.
--   open_visits      visits assigned and not yet done
--   overdue          of those, past their deadline
--   high_priority    of those, HIGH priority
--   awaiting_review  visits done, waiting for a safeguarding reviewer
--   completed_30d    visits the worker completed in the last 30 days
create function public.worker_workload()
returns table (
  worker_id uuid,
  full_name text,
  open_visits int,
  overdue int,
  high_priority int,
  awaiting_review int,
  completed_30d int
)
language sql stable security invoker set search_path = ''
as $$
  select p.id,
         p.full_name,
         count(r.id) filter (where r.status = 'ASSIGNED')::int,
         count(r.id) filter (where r.status = 'ASSIGNED' and r.deadline < now())::int,
         count(r.id) filter (where r.status = 'ASSIGNED' and r.priority = 'HIGH')::int,
         count(r.id) filter (where r.status = 'VISIT_COMPLETED')::int,
         (select count(*)::int from public.visits v
           where v.worker_id = p.id and v.completed_at > now() - interval '30 days')
    from public.profiles p
    left join public.welfare_requests r on r.assigned_worker_id = p.id
   where p.role = 'SUPPORT_WORKER'
     and public.is_staff_viewer()
   group by p.id, p.full_name
   order by 3 desc, 4 desc, p.full_name
$$;

revoke all on function public.worker_workload() from public, anon;
grant execute on function public.worker_workload() to authenticated;
