-- CareLink core schema.
--
-- Rules this migration enforces on the server (gap numbers from the PRD):
--   G2  every status change goes through transition_request(), whose table
--       matches app/src/main/java/com/example/carelink/domain/RequestWorkflow.kt
--   G3  row-level security: residents see their own requests, workers see the
--       visits assigned to them, coordinators and reviewers see everything
--   G4  each action (status change + visit/review row + audit row) runs in one
--       transaction inside transition_request()
--   G12 residents never read staff notes; they get resident_summary instead
--   G22 audit_log is append-only, even for the table owner

-- ---------------------------------------------------------------------------
-- Types
-- ---------------------------------------------------------------------------

create type public.user_role as enum (
  'RESIDENT', 'CARE_COORDINATOR', 'SUPPORT_WORKER', 'SAFEGUARDING_REVIEWER'
);

create type public.request_status as enum (
  'DRAFT', 'SUBMITTED', 'UNDER_REVIEW', 'ASSIGNED', 'VISIT_COMPLETED',
  'VERIFIED', 'ESCALATED', 'CLOSED'
);

create type public.request_priority as enum ('LOW', 'MEDIUM', 'HIGH');

create type public.concern_category as enum (
  'Routine check', 'Missed contact', 'Wellbeing concern'
);

create type public.escalation_reason as enum (
  'Safeguarding risk identified', 'Medical concern', 'Environmental hazard',
  'Resident not contactable', 'Other'
);

-- ---------------------------------------------------------------------------
-- Tables
-- ---------------------------------------------------------------------------

create table public.profiles (
  id         uuid primary key references auth.users (id) on delete cascade,
  full_name  text not null check (length(trim(full_name)) between 1 and 120),
  role       public.user_role not null default 'RESIDENT',
  created_at timestamptz not null default now()
);

create table public.welfare_requests (
  id                 bigint generated always as identity primary key,
  resident_id        uuid not null references public.profiles (id),
  title              text not null default '' check (length(title) <= 120),
  description        text not null default '' check (length(description) <= 4000),
  category           public.concern_category not null default 'Routine check',
  address            text not null default '' check (length(address) <= 300),
  notes              text not null default '' check (length(notes) <= 2000),
  status             public.request_status not null default 'DRAFT',
  priority           public.request_priority not null default 'MEDIUM',
  deadline           timestamptz,
  assigned_worker_id uuid references public.profiles (id),
  -- what the resident is told about the outcome (G12); staff notes stay internal
  resident_summary   text not null default '' check (length(resident_summary) <= 2000),
  created_at         timestamptz not null default now(),
  updated_at         timestamptz not null default now()
);

create index welfare_requests_status_idx   on public.welfare_requests (status);
create index welfare_requests_deadline_idx on public.welfare_requests (deadline);
create index welfare_requests_worker_idx   on public.welfare_requests (assigned_worker_id);
create index welfare_requests_resident_idx on public.welfare_requests (resident_id);

-- staff-only fields live in their own table: RLS works per row, so keeping
-- them on welfare_requests would let residents read them (G12)
create table public.request_internal (
  request_id     bigint primary key references public.welfare_requests (id) on delete cascade,
  internal_notes text not null default '' check (length(internal_notes) <= 4000),
  group_tag      text not null default '' check (length(group_tag) <= 60),
  updated_at     timestamptz not null default now()
);

create table public.visits (
  id            bigint generated always as identity primary key,
  request_id    bigint not null references public.welfare_requests (id) on delete restrict,
  worker_id     uuid not null references public.profiles (id),
  outcome_notes text not null check (length(trim(outcome_notes)) between 1 and 4000),
  started_at    timestamptz,
  completed_at  timestamptz not null default now(),
  check (started_at is null or started_at <= completed_at)
);
create index visits_request_idx on public.visits (request_id);

create table public.reviews (
  id          bigint generated always as identity primary key,
  request_id  bigint not null references public.welfare_requests (id) on delete restrict,
  reviewer_id uuid not null references public.profiles (id),
  decision    public.request_status not null check (decision in ('VERIFIED', 'ESCALATED')),
  reason      text not null default '' check (length(reason) <= 2000),
  reviewed_at timestamptz not null default now()
);
create index reviews_request_idx on public.reviews (request_id);

create table public.audit_log (
  id         bigint generated always as identity primary key,
  actor_id   uuid references public.profiles (id),
  action     text not null,
  request_id bigint references public.welfare_requests (id) on delete set null,
  details    text not null default '',
  created_at timestamptz not null default now()
);
create index audit_log_request_idx on public.audit_log (request_id);
create index audit_log_created_idx on public.audit_log (created_at desc);

-- ---------------------------------------------------------------------------
-- Helpers
-- ---------------------------------------------------------------------------

-- the caller's role; security definer so policies can read profiles without
-- recursing into profiles' own policies
create function public.current_user_role()
returns public.user_role
language sql stable security definer set search_path = ''
as $$
  select role from public.profiles where id = auth.uid()
$$;

create function public.is_staff_viewer()
returns boolean
language sql stable security definer set search_path = ''
as $$
  select coalesce(
    public.current_user_role() in ('CARE_COORDINATOR', 'SAFEGUARDING_REVIEWER'),
    false
  )
$$;

-- every sign-up becomes a resident; staff roles are granted by an admin with
-- the service role (G23 will add an invite flow)
create function public.handle_new_user()
returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  insert into public.profiles (id, full_name)
  values (new.id, coalesce(nullif(trim(new.raw_user_meta_data ->> 'full_name'), ''), 'New user'));
  insert into public.audit_log (actor_id, action) values (new.id, 'REGISTER');
  return new;
end;
$$;

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- audit rows can never change (G22). Applies to every role, owner included.
create function public.audit_log_is_append_only()
returns trigger
language plpgsql
as $$
begin
  raise exception 'audit_log is append-only';
end;
$$;

create trigger audit_log_no_update before update or delete on public.audit_log
  for each row execute function public.audit_log_is_append_only();
create trigger audit_log_no_truncate before truncate on public.audit_log
  for each statement execute function public.audit_log_is_append_only();

-- outside transition_request() (which sets carelink.in_transition for its own
-- transaction), the only direct UPDATE allowed is a resident editing the
-- details of their own draft; RLS limits who reaches this trigger.
create function public.guard_request_update()
returns trigger
language plpgsql
as $$
begin
  if current_setting('carelink.in_transition', true) = 'on' then
    new.updated_at := now();
    return new;
  end if;

  if new.id <> old.id or new.resident_id <> old.resident_id or new.created_at <> old.created_at
     or new.status <> old.status or new.priority <> old.priority
     or new.assigned_worker_id is distinct from old.assigned_worker_id
     or new.deadline is distinct from old.deadline
     or new.resident_summary <> old.resident_summary then
    raise exception 'only draft details can be edited directly; use transition_request()'
      using errcode = '42501';
  end if;

  new.updated_at := now();
  return new;
end;
$$;

create trigger welfare_requests_guard before update on public.welfare_requests
  for each row execute function public.guard_request_update();

-- ---------------------------------------------------------------------------
-- The workflow (G2 + G4). Mirrors RequestWorkflow.kt.
-- ---------------------------------------------------------------------------

create function public.transition_request(
  p_request_id bigint,
  p_action     text,
  p_params     jsonb default '{}'::jsonb
)
returns public.welfare_requests
language plpgsql security definer set search_path = ''
as $$
declare
  v_uid     uuid := auth.uid();
  v_role    public.user_role := public.current_user_role();
  v_req     public.welfare_requests;
  v_from    public.request_status[];
  v_to      public.request_status;
  v_needs   public.user_role;
  v_worker  uuid;
  v_text    text;
  v_details text := '';
begin
  if v_uid is null or v_role is null then
    raise exception 'not signed in' using errcode = '42501';
  end if;

  -- the transition table: action -> (from statuses, to status, role)
  case p_action
    when 'SUBMIT'         then v_from := '{DRAFT}';                  v_to := 'SUBMITTED';       v_needs := 'RESIDENT';
    when 'START_REVIEW'   then v_from := '{SUBMITTED}';              v_to := 'UNDER_REVIEW';    v_needs := 'CARE_COORDINATOR';
    when 'ASSIGN'         then v_from := '{SUBMITTED,UNDER_REVIEW}'; v_to := 'ASSIGNED';        v_needs := 'CARE_COORDINATOR';
    when 'COMPLETE_VISIT' then v_from := '{ASSIGNED}';               v_to := 'VISIT_COMPLETED'; v_needs := 'SUPPORT_WORKER';
    when 'VERIFY'         then v_from := '{VISIT_COMPLETED}';        v_to := 'VERIFIED';        v_needs := 'SAFEGUARDING_REVIEWER';
    when 'ESCALATE'       then v_from := '{VISIT_COMPLETED}';        v_to := 'ESCALATED';       v_needs := 'SAFEGUARDING_REVIEWER';
    when 'REASSIGN'       then v_from := '{ESCALATED}';              v_to := 'ASSIGNED';        v_needs := 'CARE_COORDINATOR';
    when 'CLOSE'          then v_from := '{ESCALATED}';              v_to := 'CLOSED';          v_needs := 'CARE_COORDINATOR';
    else raise exception 'unknown action %', p_action using errcode = '22023';
  end case;

  -- lock the row so two people acting at once can't both succeed
  select * into v_req from public.welfare_requests where id = p_request_id for update;
  if not found then
    raise exception 'request % not found', p_request_id using errcode = 'P0002';
  end if;

  if v_role <> v_needs then
    raise exception '% cannot %', v_role, p_action using errcode = '42501';
  end if;
  if not (v_req.status = any (v_from)) then
    raise exception 'cannot % a request that is %', p_action, v_req.status using errcode = '55000';
  end if;
  if v_role = 'RESIDENT' and v_req.resident_id <> v_uid then
    raise exception 'this request belongs to another resident' using errcode = '42501';
  end if;
  if v_role = 'SUPPORT_WORKER' and v_req.assigned_worker_id is distinct from v_uid then
    raise exception 'this visit is assigned to another worker' using errcode = '42501';
  end if;

  perform set_config('carelink.in_transition', 'on', true);

  case p_action
    when 'SUBMIT' then
      if trim(v_req.title) = '' or trim(v_req.description) = '' or trim(v_req.address) = '' then
        raise exception 'title, description and address are required' using errcode = '23514';
      end if;
      update public.welfare_requests set status = v_to where id = p_request_id;

    when 'START_REVIEW' then
      update public.welfare_requests set status = v_to where id = p_request_id;

    when 'ASSIGN', 'REASSIGN' then
      v_worker := (p_params ->> 'worker_id')::uuid;
      if v_worker is null or not exists (
        select 1 from public.profiles where id = v_worker and role = 'SUPPORT_WORKER'
      ) then
        raise exception 'worker_id must be a support worker' using errcode = '23514';
      end if;
      if (p_params ->> 'deadline') is null or (p_params ->> 'deadline')::timestamptz <= now() then
        raise exception 'deadline must be in the future' using errcode = '23514';
      end if;
      update public.welfare_requests set
        status             = v_to,
        assigned_worker_id = v_worker,
        deadline           = (p_params ->> 'deadline')::timestamptz,
        priority           = coalesce((p_params ->> 'priority')::public.request_priority, priority)
      where id = p_request_id;
      if p_params ? 'internal_notes' then
        insert into public.request_internal (request_id, internal_notes)
        values (p_request_id, p_params ->> 'internal_notes')
        on conflict (request_id) do update
          set internal_notes = excluded.internal_notes, updated_at = now();
      end if;
      v_details := 'worker=' || v_worker;

    when 'COMPLETE_VISIT' then
      v_text := trim(coalesce(p_params ->> 'outcome_notes', ''));
      if v_text = '' then
        raise exception 'outcome notes are required' using errcode = '23514';
      end if;
      insert into public.visits (request_id, worker_id, outcome_notes, started_at)
      values (p_request_id, v_uid, v_text, (p_params ->> 'started_at')::timestamptz);
      update public.welfare_requests set status = v_to where id = p_request_id;

    when 'VERIFY' then
      insert into public.reviews (request_id, reviewer_id, decision, reason)
      values (p_request_id, v_uid, 'VERIFIED', '');
      update public.welfare_requests set
        status           = v_to,
        resident_summary = coalesce(p_params ->> 'resident_summary', resident_summary)
      where id = p_request_id;

    when 'ESCALATE' then
      v_text := (p_params ->> 'reason')::public.escalation_reason::text;
      if v_text is null then
        raise exception 'an escalation reason is required' using errcode = '23514';
      end if;
      if nullif(trim(p_params ->> 'notes'), '') is not null then
        v_text := v_text || ' - ' || trim(p_params ->> 'notes');
      end if;
      insert into public.reviews (request_id, reviewer_id, decision, reason)
      values (p_request_id, v_uid, 'ESCALATED', v_text);
      update public.welfare_requests set
        status           = v_to,
        priority         = coalesce((p_params ->> 'priority')::public.request_priority, priority),
        resident_summary = coalesce(p_params ->> 'resident_summary', resident_summary)
      where id = p_request_id;
      v_details := v_text;

    when 'CLOSE' then
      v_text := trim(coalesce(p_params ->> 'reason', ''));
      if v_text = '' then
        raise exception 'a closing reason is required' using errcode = '23514';
      end if;
      update public.welfare_requests set
        status           = v_to,
        resident_summary = coalesce(p_params ->> 'resident_summary', resident_summary)
      where id = p_request_id;
      v_details := v_text;
  end case;

  insert into public.audit_log (actor_id, action, request_id, details)
  values (v_uid, p_action, p_request_id, v_details);

  perform set_config('carelink.in_transition', 'off', true);

  select * into v_req from public.welfare_requests where id = p_request_id;
  return v_req;
end;
$$;

-- ---------------------------------------------------------------------------
-- Row-level security (G3, G12)
-- ---------------------------------------------------------------------------

alter table public.profiles         enable row level security;
alter table public.welfare_requests enable row level security;
alter table public.request_internal enable row level security;
alter table public.visits           enable row level security;
alter table public.reviews          enable row level security;
alter table public.audit_log        enable row level security;

-- profiles: everyone reads their own; coordinators and reviewers read all
-- (worker picker, audit names); workers read the residents they visit
create policy "read own profile" on public.profiles
  for select to authenticated using (id = (select auth.uid()));
create policy "staff read profiles" on public.profiles
  for select to authenticated using ((select public.is_staff_viewer()));
create policy "workers read their residents" on public.profiles
  for select to authenticated using (
    exists (select 1 from public.welfare_requests r
            where r.resident_id = profiles.id and r.assigned_worker_id = (select auth.uid()))
  );
-- users may rename themselves but never change their role
create policy "update own name" on public.profiles
  for update to authenticated using (id = (select auth.uid())) with check (id = (select auth.uid()));
revoke update on public.profiles from authenticated, anon;
grant update (full_name) on public.profiles to authenticated;

-- welfare_requests
create policy "residents read own requests" on public.welfare_requests
  for select to authenticated using (resident_id = (select auth.uid()));
create policy "staff read submitted requests" on public.welfare_requests
  for select to authenticated using ((select public.is_staff_viewer()) and status <> 'DRAFT');
create policy "workers read assigned requests" on public.welfare_requests
  for select to authenticated using (assigned_worker_id = (select auth.uid()));

create policy "residents create drafts" on public.welfare_requests
  for insert to authenticated with check (
    resident_id = (select auth.uid())
    and status = 'DRAFT'
    and (select public.current_user_role()) = 'RESIDENT'
  );
create policy "residents edit own drafts" on public.welfare_requests
  for update to authenticated
  using (resident_id = (select auth.uid()) and status = 'DRAFT')
  with check (resident_id = (select auth.uid()) and status = 'DRAFT');
create policy "residents delete own drafts" on public.welfare_requests
  for delete to authenticated using (resident_id = (select auth.uid()) and status = 'DRAFT');

-- request_internal: coordinators and reviewers read all, workers read the
-- notes for their own visits, coordinators write notes and group tags
create policy "staff read internal notes" on public.request_internal
  for select to authenticated using ((select public.is_staff_viewer()));
create policy "workers read notes for their visits" on public.request_internal
  for select to authenticated using (
    exists (select 1 from public.welfare_requests r
            where r.id = request_internal.request_id
              and r.assigned_worker_id = (select auth.uid()))
  );
create policy "coordinators add internal notes" on public.request_internal
  for insert to authenticated
  with check ((select public.current_user_role()) = 'CARE_COORDINATOR');
create policy "coordinators edit internal notes" on public.request_internal
  for update to authenticated
  using ((select public.current_user_role()) = 'CARE_COORDINATOR')
  with check ((select public.current_user_role()) = 'CARE_COORDINATOR');
revoke delete on public.request_internal from authenticated;

-- visits and reviews hold staff notes, so residents can't read them at all;
-- residents see resident_summary on their request instead (G12)
create policy "staff read visits" on public.visits
  for select to authenticated using ((select public.is_staff_viewer()));
create policy "workers read own visit history" on public.visits
  for select to authenticated using (
    exists (select 1 from public.welfare_requests r
            where r.id = visits.request_id and r.assigned_worker_id = (select auth.uid()))
  );

create policy "staff read reviews" on public.reviews
  for select to authenticated using ((select public.is_staff_viewer()));

create policy "staff read audit log" on public.audit_log
  for select to authenticated using ((select public.is_staff_viewer()));

-- visits, reviews and audit rows are written only by transition_request()
-- and handle_new_user(), which run as the owner; no insert/update/delete
-- policies exist for app users on those tables.
revoke insert, update, delete on public.visits, public.reviews, public.audit_log
  from authenticated, anon;

-- the anon (signed-out) role gets nothing
revoke all on all tables in schema public from anon;
revoke execute on function public.transition_request(bigint, text, jsonb) from public, anon;
grant execute on function public.transition_request(bigint, text, jsonb) to authenticated;
