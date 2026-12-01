-- Audit draft changes on the server (review feedback on PR #2).
--
-- Residents create, edit and delete drafts with direct table writes, which
-- transition_request() never sees, so those changes left no audit trail.
-- These triggers record DRAFT_CREATED, DRAFT_UPDATED and DRAFT_DELETED.

-- Audit rows must outlive the request they describe: a deleted draft keeps
-- its history. The old foreign key tried to null request_id on delete, which
-- the append-only rule (rightly) refuses, so deleting an audited draft failed.
alter table public.audit_log drop constraint audit_log_request_id_fkey;

create function public.audit_draft_change()
returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  -- transition_request() writes its own audit row (SUBMIT etc.)
  if current_setting('carelink.in_transition', true) = 'on' then
    return coalesce(new, old);
  end if;

  if tg_op = 'INSERT' and new.status = 'DRAFT' then
    insert into public.audit_log (actor_id, action, request_id)
    values (auth.uid(), 'DRAFT_CREATED', new.id);
  elsif tg_op = 'UPDATE' and new.status = 'DRAFT' and (
          new.title, new.description, new.category, new.address, new.notes
        ) is distinct from (
          old.title, old.description, old.category, old.address, old.notes
        ) then
    insert into public.audit_log (actor_id, action, request_id)
    values (auth.uid(), 'DRAFT_UPDATED', new.id);
  elsif tg_op = 'DELETE' and old.status = 'DRAFT' then
    insert into public.audit_log (actor_id, action, request_id, details)
    values (auth.uid(), 'DRAFT_DELETED', old.id, coalesce(nullif(old.title, ''), '(untitled)'));
  end if;
  return coalesce(new, old);
end;
$$;

create trigger welfare_requests_audit_drafts
  after insert or update or delete on public.welfare_requests
  for each row execute function public.audit_draft_change();
