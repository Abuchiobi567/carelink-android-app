-- Server-side checks for the CareLink workflow and row-level security.
-- Run with: supabase test db
-- Self-contained: uses its own @tests.local users, so it passes with or
-- without supabase/seed.sql loaded.
begin;
create extension if not exists pgtap with schema extensions;
select plan(55);

-- ---------------------------------------------------------------- users
-- signing up creates a RESIDENT profile; staff roles are then granted by
-- an admin (here: the test, running as postgres)
insert into auth.users (id, email, raw_user_meta_data) values
  ('11111111-1111-1111-1111-111111111111', 't-resident@tests.local',  '{"full_name":"Margaret Thompson"}'),
  ('22222222-2222-2222-2222-222222222222', 't-resident2@tests.local', '{"full_name":"Robert Davies"}'),
  ('33333333-3333-3333-3333-333333333333', 't-coordinator@tests.local', '{"full_name":"Coordinator Demo"}'),
  ('44444444-4444-4444-4444-444444444444', 't-worker@tests.local',    '{"full_name":"Worker Demo"}'),
  ('55555555-5555-5555-5555-555555555555', 't-worker2@tests.local',   '{"full_name":"Jane Foster"}'),
  ('66666666-6666-6666-6666-666666666666', 't-reviewer@tests.local',  '{"full_name":"Reviewer Demo"}');

select is(
  (select count(*)::int from public.profiles p join auth.users u on u.id = p.id
    where u.email like '%@tests.local' and p.role = 'RESIDENT'), 6,
  'every sign-up starts as a resident'
);

update public.profiles set role = 'CARE_COORDINATOR'      where id = '33333333-3333-3333-3333-333333333333';
update public.profiles set role = 'SUPPORT_WORKER'        where id in ('44444444-4444-4444-4444-444444444444', '55555555-5555-5555-5555-555555555555');
update public.profiles set role = 'SAFEGUARDING_REVIEWER' where id = '66666666-6666-6666-6666-666666666666';

-- ------------------------------------------------------- resident drafts
set local role authenticated;
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111111","role":"authenticated"}', true);

insert into public.welfare_requests (resident_id) values ('11111111-1111-1111-1111-111111111111');
select id as rid from public.welfare_requests where resident_id = '11111111-1111-1111-1111-111111111111' \gset

select throws_ok(
  $$insert into public.welfare_requests (resident_id, status) values ('11111111-1111-1111-1111-111111111111', 'SUBMITTED')$$,
  '42501', null, 'residents can only create drafts'
);
select throws_ok(
  'select public.transition_request(' || :rid || ', ''SUBMIT'')',
  '23514', null, 'an empty draft cannot be submitted'
);
select throws_ok(
  'update public.welfare_requests set status = ''VERIFIED'' where id = ' || :rid,
  '42501', null, 'status cannot be changed with a direct update'
);

update public.welfare_requests
   set title = 'Father not answering calls', description = 'No answer for two days.',
       address = '12 Elm Street, Northampton', category = 'Missed contact'
 where id = :rid;

select is(
  (public.transition_request(:rid, 'SUBMIT')).status, 'SUBMITTED'::public.request_status,
  'resident submits a complete draft'
);
select is(
  (select count(*)::int from public.welfare_requests
    where id = :rid and title = 'Father not answering calls'), 1,
  'resident still reads their own request'
);
-- RLS hides a submitted row from the resident's UPDATE, so this changes nothing
update public.welfare_requests set title = 'changed after submit' where id = :rid;
select is(
  (select title from public.welfare_requests where id = :rid), 'Father not answering calls',
  'a submitted request cannot be edited by the resident'
);

-- ------------------------------------------------------------ visibility
select set_config('request.jwt.claims', '{"sub":"22222222-2222-2222-2222-222222222222","role":"authenticated"}', true);
select is((select count(*)::int from public.welfare_requests), 0, 'another resident sees nothing');

select set_config('request.jwt.claims', '{"sub":"44444444-4444-4444-4444-444444444444","role":"authenticated"}', true);
select is((select count(*)::int from public.welfare_requests), 0, 'a worker sees no unassigned requests');
select throws_ok(
  'select public.transition_request(' || :rid || ', ''ASSIGN'', ''{"worker_id":"44444444-4444-4444-4444-444444444444","deadline":"2099-01-01T00:00:00Z"}'')',
  '42501', null, 'a worker cannot assign'
);

-- ------------------------------------------------------------ assignment
select set_config('request.jwt.claims', '{"sub":"33333333-3333-3333-3333-333333333333","role":"authenticated"}', true);
select is((select count(*)::int from public.welfare_requests where id = :rid), 1, 'the coordinator sees the submitted request');
select throws_ok(
  'select public.transition_request(' || :rid || ', ''ASSIGN'', ''{"worker_id":"44444444-4444-4444-4444-444444444444","deadline":"2000-01-01T00:00:00Z"}'')',
  '23514', null, 'the deadline must be in the future'
);
select throws_ok(
  'select public.transition_request(' || :rid || ', ''ASSIGN'', ''{"worker_id":"11111111-1111-1111-1111-111111111111","deadline":"2099-01-01T00:00:00Z"}'')',
  '23514', null, 'only a support worker can be assigned'
);
select is(
  (public.transition_request(:rid, 'ASSIGN',
    '{"worker_id":"44444444-4444-4444-4444-444444444444","deadline":"2099-01-01T00:00:00Z","priority":"HIGH","internal_notes":"Spare key at No. 14"}')).status,
  'ASSIGNED'::public.request_status,
  'the coordinator assigns a worker'
);

select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111111","role":"authenticated"}', true);
select is((select count(*)::int from public.request_internal), 0, 'residents cannot read internal notes');

-- ----------------------------------------------------------------- visit
select set_config('request.jwt.claims', '{"sub":"55555555-5555-5555-5555-555555555555","role":"authenticated"}', true);
select throws_ok(
  'select public.transition_request(' || :rid || ', ''COMPLETE_VISIT'', ''{"outcome_notes":"done"}'')',
  '42501', null, 'another worker cannot complete the visit'
);

select set_config('request.jwt.claims', '{"sub":"44444444-4444-4444-4444-444444444444","role":"authenticated"}', true);
select is(
  (select internal_notes from public.request_internal where request_id = :rid), 'Spare key at No. 14',
  'the assigned worker reads the coordinator notes'
);
select throws_ok(
  'select public.transition_request(' || :rid || ', ''COMPLETE_VISIT'', ''{"outcome_notes":"   "}'')',
  '23514', null, 'outcome notes are required'
);
select is(
  (public.transition_request(:rid, 'COMPLETE_VISIT', '{"outcome_notes":"Arthur was well, phone was unplugged."}')).status,
  'VISIT_COMPLETED'::public.request_status,
  'the assigned worker completes the visit'
);

select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111111","role":"authenticated"}', true);
select is((select count(*)::int from public.visits), 0, 'residents cannot read staff visit notes');

-- ------------------------------------------------ escalation and re-visit
select set_config('request.jwt.claims', '{"sub":"66666666-6666-6666-6666-666666666666","role":"authenticated"}', true);
select throws_ok(
  'select public.transition_request(' || :rid || ', ''ESCALATE'', ''{}'')',
  '23514', null, 'escalation needs a reason'
);
select is(
  (public.transition_request(:rid, 'ESCALATE',
    '{"reason":"Medical concern","notes":"Unsure about medication","resident_summary":"We are arranging a follow-up visit."}')).status,
  'ESCALATED'::public.request_status,
  'the reviewer escalates'
);
select throws_ok(
  'select public.transition_request(' || :rid || ', ''VERIFY'')',
  '55000', null, 'an escalated request cannot be verified directly'
);

select set_config('request.jwt.claims', '{"sub":"33333333-3333-3333-3333-333333333333","role":"authenticated"}', true);
select is(
  (public.transition_request(:rid, 'REASSIGN',
    '{"worker_id":"44444444-4444-4444-4444-444444444444","deadline":"2099-02-01T00:00:00Z"}')).status,
  'ASSIGNED'::public.request_status,
  'the coordinator sends an escalated case back for a re-visit'
);

select set_config('request.jwt.claims', '{"sub":"44444444-4444-4444-4444-444444444444","role":"authenticated"}', true);
select lives_ok(
  'select public.transition_request(' || :rid || ', ''COMPLETE_VISIT'', ''{"outcome_notes":"Medication sorted with the district nurse."}'')',
  'the worker completes the re-visit'
);

select set_config('request.jwt.claims', '{"sub":"66666666-6666-6666-6666-666666666666","role":"authenticated"}', true);
select is(
  (public.transition_request(:rid, 'VERIFY')).status, 'VERIFIED'::public.request_status,
  'the reviewer verifies the re-visit'
);

select set_config('request.jwt.claims', '{"sub":"33333333-3333-3333-3333-333333333333","role":"authenticated"}', true);
select throws_ok(
  'select public.transition_request(' || :rid || ', ''CLOSE'', ''{"reason":"x"}'')',
  '55000', null, 'a verified request is final'
);
select is(
  (select array_agg(action order by id) from public.audit_log where request_id = :rid),
  array['DRAFT_CREATED', 'DRAFT_UPDATED', 'SUBMIT', 'ASSIGN', 'COMPLETE_VISIT', 'ESCALATE', 'REASSIGN', 'COMPLETE_VISIT', 'VERIFY'],
  'every step is in the audit log, in order'
);

-- ----------------------------------------------------- roles and audit log
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111111","role":"authenticated"}', true);
select throws_ok(
  $$update public.profiles set role = 'CARE_COORDINATOR' where id = '11111111-1111-1111-1111-111111111111'$$,
  '42501', null, 'users cannot change their own role'
);
select is((select count(*)::int from public.audit_log), 0, 'residents cannot read the audit log');

-- --------------------------------------------------- request activity feed
select is(
  (select count(*)::int from public.request_activity(:rid)), 9,
  'the resident sees every step of their own request'
);
select is(
  (select count(*)::int from public.request_activity(:rid)
    where details <> '' or actor not in ('You', 'A care coordinator', 'A support worker', 'A safeguarding reviewer')), 0,
  'the resident sees roles, not staff names or internal details'
);
select set_config('request.jwt.claims', '{"sub":"22222222-2222-2222-2222-222222222222","role":"authenticated"}', true);
select is((select count(*)::int from public.request_activity(:rid)), 0, 'another resident sees nothing');
select set_config('request.jwt.claims', '{"sub":"33333333-3333-3333-3333-333333333333","role":"authenticated"}', true);
select ok(
  exists (select 1 from public.request_activity(:rid) where actor = 'Worker Demo' and action = 'COMPLETE_VISIT'),
  'staff see who did each step'
);

-- --------------------------------------------------------- updates feed
select is((select count(*)::int from public.my_updates()), 0, 'staff have no updates feed of their own');
select set_config('request.jwt.claims', '{"sub":"22222222-2222-2222-2222-222222222222","role":"authenticated"}', true);
select is((select count(*)::int from public.my_updates()), 0, 'another resident gets none of these updates');
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111111","role":"authenticated"}', true);
select ok(
  (select count(*) > 2 and bool_and(is_new) from public.my_updates()),
  'the resident gets every staff step, all new at first'
);
select is(
  (select count(*)::int from public.my_updates()
    where action = 'SUBMIT' or actor not in ('A care coordinator', 'A support worker', 'A safeguarding reviewer')), 0,
  'the feed skips the resident''s own steps and names roles, not people'
);
select max(id) as newest, count(*) as total from public.my_updates() \gset
select public.mark_updates_seen(array[:newest]::bigint[]);
select public.mark_updates_seen(array[:newest]::bigint[]);
select ok(
  (select count(*) = :total - 1 and max(id) < :newest from public.my_updates() where is_new),
  'only what was shown is read: an update with a lower id stays new'
);
select set_config('request.jwt.claims', '{"sub":"22222222-2222-2222-2222-222222222222","role":"authenticated"}', true);
select public.mark_updates_seen(array[:newest]::bigint[]);
reset role;
select is(
  (select count(*)::int from public.update_reads where user_id = '22222222-2222-2222-2222-222222222222'), 0,
  'marking someone else''s update does nothing'
);
set local role authenticated;
select throws_ok('select * from public.update_reads', '42501', null, 'nobody can read what others have seen');
select set_config('request.jwt.claims', '{"sub":"33333333-3333-3333-3333-333333333333","role":"authenticated"}', true);

-- --------------------------------------------------------- worker workload
select is(
  (select count(*)::int from public.worker_workload()
    where worker_id in ('44444444-4444-4444-4444-444444444444', '55555555-5555-5555-5555-555555555555')), 2,
  'coordinators see a row for every support worker, busy or not'
);
select is(
  (select open_visits from public.worker_workload() where worker_id = '44444444-4444-4444-4444-444444444444'),
  (select count(*)::int from public.welfare_requests
    where assigned_worker_id = '44444444-4444-4444-4444-444444444444' and status = 'ASSIGNED'),
  'open visits match the worker''s assigned requests'
);
select ok(
  (select sum(completed_30d) from public.worker_workload()
    where worker_id in ('44444444-4444-4444-4444-444444444444', '55555555-5555-5555-5555-555555555555')) >= 2,
  'visits completed this month are counted'
);
select set_config('request.jwt.claims', '{"sub":"44444444-4444-4444-4444-444444444444","role":"authenticated"}', true);
select is((select count(*)::int from public.worker_workload()), 0, 'workers cannot see the team workload');
select set_config('request.jwt.claims', '{"sub":"11111111-1111-1111-1111-111111111111","role":"authenticated"}', true);

-- ---------------------------------------------------- draft audit trail
insert into public.welfare_requests (resident_id, title)
values ('11111111-1111-1111-1111-111111111111', 'Throwaway draft') returning id as did \gset
update public.welfare_requests set title = 'Throwaway draft, edited' where id = :did;
with gone as (delete from public.welfare_requests where id = :did returning id)
select is((select count(*)::int from gone), 1, 'a resident can delete their own draft');

reset role;
select is(
  (select array_agg(action order by id) from public.audit_log where request_id = :did),
  array['DRAFT_CREATED', 'DRAFT_UPDATED', 'DRAFT_DELETED'],
  'creating, editing and deleting a draft are audited, and the history outlives the draft'
);
select is(
  (select count(*)::int from public.audit_log where request_id = :did and actor_id = '11111111-1111-1111-1111-111111111111'), 3,
  'draft audit rows name the resident'
);

select throws_ok(
  'delete from public.audit_log',
  'P0001', 'audit_log is append-only', 'not even the owner can delete audit rows'
);

set local role anon;
select throws_ok(
  'select public.transition_request(' || :rid || ', ''VERIFY'')',
  '42501', null, 'signed-out callers cannot run the workflow'
);

select throws_ok('select * from public.my_updates()', '42501', null, 'signed-out callers get no updates');
reset role;

-- table access is granted on purpose, not inherited from platform defaults
select table_privs_are('public', 'welfare_requests', 'authenticated',
  array['SELECT', 'INSERT', 'UPDATE', 'DELETE'], 'signed-in users get only what drafts need');
select table_privs_are('public', 'audit_log', 'authenticated',
  array['SELECT'], 'the audit log is read-only for signed-in users');
select table_privs_are('public', 'profiles', 'authenticated',
  array['SELECT'], 'profiles allow no table-wide update, so roles cannot be changed');
select is(
  (select count(*)::int from information_schema.role_table_grants
    where table_schema = 'public' and grantee = 'anon'), 0,
  'signed-out users have no access to any table'
);

select * from finish();
rollback;
