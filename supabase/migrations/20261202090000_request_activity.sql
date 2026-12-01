-- Activity feed for one request (Phase 4: the timeline on the request screen).
--
-- The audit log itself stays staff-only: it names staff and holds internal
-- details such as escalation reasons. This function gives each person the
-- slice they may see:
--   * the resident who owns the request: what happened and when, with the
--     actor shown as "You" or a role ("A care coordinator"), never a staff
--     name, and no details;
--   * coordinators, reviewers and the assigned worker: names and details.
-- Anyone else gets no rows.
create function public.request_activity(p_request_id bigint)
returns table (action text, created_at timestamptz, actor text, details text)
language plpgsql stable security definer set search_path = ''
as $$
#variable_conflict use_column
declare
  v_uid uuid := auth.uid();
  v_req public.welfare_requests;
  v_staff boolean;
begin
  select * into v_req from public.welfare_requests r where r.id = p_request_id;
  if not found then
    return;
  end if;
  v_staff := public.is_staff_viewer() or v_req.assigned_worker_id = v_uid;
  if not v_staff and v_req.resident_id is distinct from v_uid then
    return;
  end if;

  return query
    select a.action,
           a.created_at,
           case
             when v_staff then coalesce(p.full_name, 'Unknown user')
             when a.actor_id = v_uid then 'You'
             else case p.role
               when 'CARE_COORDINATOR' then 'A care coordinator'
               when 'SUPPORT_WORKER' then 'A support worker'
               when 'SAFEGUARDING_REVIEWER' then 'A safeguarding reviewer'
               else 'CareLink'
             end
           end,
           case when v_staff then a.details else '' end
      from public.audit_log a
      left join public.profiles p on p.id = a.actor_id
     where a.request_id = p_request_id
     order by a.created_at, a.id;
end;
$$;

revoke all on function public.request_activity(bigint) from public, anon;
grant execute on function public.request_activity(bigint) to authenticated;
