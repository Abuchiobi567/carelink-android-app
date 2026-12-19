-- Say exactly which tables signed-in users may reach.
--
-- New Supabase projects (since 2026-05-30) no longer give API roles access to
-- new tables, so without these grants every query from the app fails with
-- "permission denied" on a hosted project. Row-level security still decides
-- which rows; these decide which operations. Signed-out users get nothing.
revoke all on all tables in schema public from anon, authenticated;

grant select                         on public.profiles         to authenticated;
grant update (full_name)             on public.profiles         to authenticated;
grant select, insert, update, delete on public.welfare_requests to authenticated;
grant select, insert, update         on public.request_internal to authenticated;
grant select on public.visits, public.reviews, public.audit_log to authenticated;

-- server-side admin tools (secret key); never used by the app
grant select, insert, update, delete on all tables in schema public to service_role;
