-- Demo data for LOCAL development only (`supabase start` / `supabase db reset`).
-- Same people and cases as the app's built-in SQLite seed. Every account's
-- password is password123. Never run this against a hosted project.

-- ------------------------------------------------------------------ users
with demo (id, email, full_name) as (values
  ('00000000-0000-4000-a000-000000000001'::uuid, 'coordinator@carelink.test', 'Coordinator Demo'),
  ('00000000-0000-4000-a000-000000000002'::uuid, 'worker@carelink.test',      'Worker Demo'),
  ('00000000-0000-4000-a000-000000000003'::uuid, 'reviewer@carelink.test',    'Reviewer Demo'),
  ('00000000-0000-4000-a000-000000000004'::uuid, 'resident@carelink.test',    'Margaret Thompson'),
  ('00000000-0000-4000-a000-000000000005'::uuid, 'worker2@carelink.test',     'Jane Foster'),
  ('00000000-0000-4000-a000-000000000006'::uuid, 'resident2@carelink.test',   'Robert Davies')
)
insert into auth.users (
  instance_id, id, aud, role, email, encrypted_password, email_confirmed_at,
  raw_app_meta_data, raw_user_meta_data, created_at, updated_at,
  confirmation_token, email_change, email_change_token_new, recovery_token
)
select '00000000-0000-0000-0000-000000000000', id, 'authenticated', 'authenticated', email,
       extensions.crypt('password123', extensions.gen_salt('bf')), now(),
       '{"provider":"email","providers":["email"]}', jsonb_build_object('full_name', full_name),
       now() - interval '21 days', now() - interval '21 days', '', '', '', ''
from demo;

insert into auth.identities (id, user_id, provider_id, identity_data, provider, last_sign_in_at, created_at, updated_at)
select gen_random_uuid(), id, id::text, jsonb_build_object('sub', id::text, 'email', email, 'email_verified', true),
       'email', now(), now(), now()
from auth.users where email like '%@carelink.test';

-- the sign-up trigger made everyone a resident; promote the staff
update public.profiles set role = 'CARE_COORDINATOR'      where id = '00000000-0000-4000-a000-000000000001';
update public.profiles set role = 'SUPPORT_WORKER'        where id in ('00000000-0000-4000-a000-000000000002', '00000000-0000-4000-a000-000000000005');
update public.profiles set role = 'SAFEGUARDING_REVIEWER' where id = '00000000-0000-4000-a000-000000000003';

-- --------------------------------------------------------------- requests
-- ids are fixed so visits and reviews below can refer to them
insert into public.welfare_requests (
  id, resident_id, title, description, category, address, notes, status, priority,
  deadline, assigned_worker_id, resident_summary, created_at, updated_at
) overriding system value values
  (1, '00000000-0000-4000-a000-000000000004', 'Father not answering calls',
   'My father Arthur (82) has not answered his phone for two days. Neighbours say they have not seen him. He lives alone and has a heart condition.',
   'Missed contact', '12 Elm Street, Northampton, NN1 4AB',
   'Spare key with next-door neighbour at No. 14. GP is Dr Patel at Northampton Surgery.',
   'SUBMITTED', 'HIGH', now() - interval '1 day', null, '', now() - interval '2 days', now() - interval '2 days'),
  (2, '00000000-0000-4000-a000-000000000004', 'Weekly wellbeing check - Doris',
   'Routine weekly check for Doris (78). She has been feeling low since her husband passed last month and her daughter is concerned.',
   'Routine check', '7 Oak Avenue, Northampton, NN2 7LR',
   'Prefers morning visits before 11 am. She has a cat - please be aware.',
   'SUBMITTED', 'MEDIUM', now() + interval '3 days', null, '', now() - interval '1 day', now() - interval '1 day'),
  (3, '00000000-0000-4000-a000-000000000004', 'Confused and distressed - urgent',
   'Resident appeared confused and distressed during my call. She kept asking for her late husband and did not recognise my voice at first.',
   'Wellbeing concern', '3 Maple Close, Northampton, NN3 2CD',
   'Power of attorney held by son James. Similar episode in March.',
   'UNDER_REVIEW', 'HIGH', now() + interval '1 day', null, '', now() - interval '3 days', now() - interval '2 days'),
  (4, '00000000-0000-4000-a000-000000000004', 'No response since Monday',
   'Resident George (75) has not responded to three scheduled calls since Monday. His carer is abroad and cannot be reached until Thursday.',
   'Missed contact', '18 Birch Road, Northampton, NN4 5FG',
   'Emergency contact: niece Susan. Friendly Labrador on site.',
   'ASSIGNED', 'HIGH', now() - interval '12 hours', '00000000-0000-4000-a000-000000000002', '', now() - interval '4 days', now() - interval '1 day'),
  (5, '00000000-0000-4000-a000-000000000004', 'Routine monthly visit - Edna',
   'Monthly welfare visit for Edna (81). She is mobile but increasingly forgetful. Family want a general check on her home environment and mood.',
   'Routine check', '22 Cedar Lane, Northampton, NN1 9HJ',
   'Allow at least 45 minutes - Edna loves a chat and usually has biscuits ready.',
   'ASSIGNED', 'MEDIUM', now() + interval '2 days', '00000000-0000-4000-a000-000000000002', '', now() - interval '5 days', now() - interval '2 days'),
  (6, '00000000-0000-4000-a000-000000000004', 'Post-discharge wellbeing check',
   'Welfare visit following hip-replacement surgery. Checking resident is managing at home, has adequate support, and is taking medication correctly.',
   'Wellbeing concern', '5 Pine Avenue, Northampton, NN2 3KL',
   'Hospital discharge summary in physical file. OT assessment still pending.',
   'VISIT_COMPLETED', 'MEDIUM', now() - interval '2 days', '00000000-0000-4000-a000-000000000002', '', now() - interval '14 days', now() - interval '1 day'),
  (7, '00000000-0000-4000-a000-000000000004', 'Routine quarterly check - Harold',
   'Quarterly check for Harold (79). Mobile, independent, no current concerns. Standard schedule visit.',
   'Routine check', '9 Willow Street, Northampton, NN3 8MN',
   'Harold volunteers at the local library on Tuesdays - not available before 2 pm that day.',
   'VERIFIED', 'LOW', now() - interval '5 days', '00000000-0000-4000-a000-000000000002',
   'Harold is well and needs no further action.', now() - interval '14 days', now() - interval '4 days'),
  (8, '00000000-0000-4000-a000-000000000004', 'Safeguarding concern - possible financial abuse',
   'During a routine visit the worker noticed several unfamiliar individuals at the property and a large quantity of cash on the table. Resident seemed anxious and reluctant to speak freely.',
   'Wellbeing concern', '14 Ash Grove, Northampton, NN4 1PQ',
   'Resident has no close family. Previously flagged as vulnerable to doorstep fraud.',
   'ESCALATED', 'HIGH', now() - interval '3 days', '00000000-0000-4000-a000-000000000002',
   'We have passed this to the safeguarding team, who will be in touch.', now() - interval '10 days', now() - interval '3 days'),
  (9, '00000000-0000-4000-a000-000000000006', 'Mother not answering calls - two days',
   'My mother Vera (84) has not picked up the phone for two days. She lives alone in sheltered housing and has a history of falls.',
   'Missed contact', '4 Hawthorn Court, Northampton, NN2 5TR',
   'Warden for the sheltered housing block is Alan. Vera has a fall detector but it has not been triggered.',
   'SUBMITTED', 'HIGH', now() + interval '1 day', null, '', now() - interval '1 day', now() - interval '1 day'),
  (10, '00000000-0000-4000-a000-000000000006', 'Post-op recovery check - Vera',
   'Follow-up welfare visit after cataract surgery last week. Her son is worried she may not be managing her eye-drops correctly.',
   'Wellbeing concern', '4 Hawthorn Court, Northampton, NN2 5TR',
   'Eye-drop schedule is three times daily. Instructions are pinned to the fridge.',
   'ASSIGNED', 'MEDIUM', now() + interval '2 days', '00000000-0000-4000-a000-000000000005', '', now() - interval '3 days', now() - interval '1 day'),
  (11, '00000000-0000-4000-a000-000000000006', 'Environmental hazard concern - damp and mould',
   'Worker visit found significant damp and mould in the bathroom and bedroom of resident Brian (77). Resident has mild asthma and the environment poses a health risk.',
   'Wellbeing concern', '31 Sycamore Drive, Northampton, NN4 8RT',
   'Landlord is Northampton Council Housing. Resident''s inhaler expired two months ago.',
   'VISIT_COMPLETED', 'HIGH', now() - interval '1 day', '00000000-0000-4000-a000-000000000002', '', now() - interval '6 days', now() - interval '1 day'),
  (12, '00000000-0000-4000-a000-000000000006', 'Routine bi-monthly check - Brian',
   'Scheduled bi-monthly welfare check for Brian (77). General wellbeing, home environment, and social connections.',
   'Routine check', '31 Sycamore Drive, Northampton, NN4 8RT',
   'Brian is hard of hearing - please speak clearly and ensure hearing aid is in.',
   'VERIFIED', 'LOW', now() - interval '7 days', '00000000-0000-4000-a000-000000000005',
   'Brian is well; routine checks continue as normal.', now() - interval '20 days', now() - interval '6 days');

select setval(pg_get_serial_sequence('public.welfare_requests', 'id'), 12);

insert into public.request_internal (request_id, internal_notes, group_tag) values
  (3,  'Flagged for priority review - possible dementia escalation.', ''),
  (4,  'Visit 9-11 am. Neighbour at No. 16 holds a spare key.', 'missed-contact-june'),
  (5,  'Part of the Cedar Lane cluster.', 'cedar-lane-cluster'),
  (6,  'Re-assigned after escalation. District nurse confirmed medication resolved.', ''),
  (7,  'Closed: all well. No further action required.', ''),
  (8,  'ESCALATED: Safeguarding risk identified. Referred to adult social care. Police informed.', 'safeguarding-june'),
  (10, 'Assigned to Jane Foster - she covers the Hawthorn Court area.', ''),
  (11, 'Worker raised environmental hazard flag on site. Recommend council housing referral.', ''),
  (12, 'Closed: all well. No further action required.', '');

-- ----------------------------------------------------------------- visits
insert into public.visits (request_id, worker_id, outcome_notes, started_at, completed_at) values
  (6, '00000000-0000-4000-a000-000000000002',
   'Resident appeared confused and was unable to recall her discharge medication schedule. Raising for safeguarding review - medical concern.',
   now() - interval '9 days' - interval '45 minutes', now() - interval '9 days'),
  (6, '00000000-0000-4000-a000-000000000002',
   'Second visit following escalation and district nurse follow-up. Medication blister pack correctly filled. No outstanding concerns.',
   now() - interval '2 days' - interval '35 minutes', now() - interval '2 days'),
  (7, '00000000-0000-4000-a000-000000000002',
   'Harold in excellent spirits. Home tidy, fridge well-stocked, neighbours checking in regularly. No concerns.',
   now() - interval '6 days' - interval '30 minutes', now() - interval '6 days'),
  (8, '00000000-0000-4000-a000-000000000002',
   'Found unknown individuals and a large quantity of cash at the property. Resident indicated she felt pressured. Ended visit and escalated.',
   now() - interval '5 days' - interval '25 minutes', now() - interval '5 days'),
  (11, '00000000-0000-4000-a000-000000000002',
   'Black mould on bedroom wall and ceiling, damp in bathroom, inhaler expired. Advised resident not to sleep in the bedroom until remediated.',
   now() - interval '1 day' - interval '40 minutes', now() - interval '1 day'),
  (12, '00000000-0000-4000-a000-000000000005',
   'Hearing aid in and working. Home clean, food in the fridge, no hazards. Son visits every weekend. No concerns.',
   now() - interval '8 days' - interval '35 minutes', now() - interval '8 days');

-- ---------------------------------------------------------------- reviews
insert into public.reviews (request_id, reviewer_id, decision, reason, reviewed_at) values
  (6,  '00000000-0000-4000-a000-000000000003', 'ESCALATED',
   'Medical concern - resident confused about medication dosage. Referred to district nurse before re-visit.', now() - interval '8 days'),
  (7,  '00000000-0000-4000-a000-000000000003', 'VERIFIED', '', now() - interval '4 days'),
  (8,  '00000000-0000-4000-a000-000000000003', 'ESCALATED',
   'Safeguarding risk identified - referred to adult social care, police notified.', now() - interval '3 days'),
  (12, '00000000-0000-4000-a000-000000000003', 'VERIFIED', '', now() - interval '6 days');

-- ------------------------------------------------------------- audit trail
-- one row per step that happened, built from the rows above
insert into public.audit_log (actor_id, action, request_id, details, created_at)
select resident_id, 'SUBMIT', id, '', created_at + interval '1 hour'
  from public.welfare_requests;
insert into public.audit_log (actor_id, action, request_id, details, created_at)
select '00000000-0000-4000-a000-000000000001', 'START_REVIEW', id, '', created_at + interval '1 day'
  from public.welfare_requests where status = 'UNDER_REVIEW';
insert into public.audit_log (actor_id, action, request_id, details, created_at)
select '00000000-0000-4000-a000-000000000001', 'ASSIGN', id, 'worker=' || assigned_worker_id, created_at + interval '1 day'
  from public.welfare_requests where assigned_worker_id is not null;
insert into public.audit_log (actor_id, action, request_id, details, created_at)
select worker_id, 'COMPLETE_VISIT', request_id, '', completed_at from public.visits;
insert into public.audit_log (actor_id, action, request_id, details, created_at)
select reviewer_id, case decision when 'VERIFIED' then 'VERIFY' else 'ESCALATE' end, request_id, reason, reviewed_at
  from public.reviews;
