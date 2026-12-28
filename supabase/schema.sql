-- Mukuyu Independent — teacher sync backend (DEDICATED Supabase project,
-- independent from the Mukuyu website database). Run once in Supabase
-- Dashboard -> SQL Editor. Free tier is enough for a school.
-- Security: RLS on every table; only school members can read/write that
-- school's records. The app ships only the publishable anon key.
-- NEVER put the service_role key in the app or repo.

create extension if not exists pgcrypto;

create table if not exists public.schools (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  invite_code text unique not null,
  created_by uuid not null references auth.users(id),
  created_at timestamptz not null default now()
);

create table if not exists public.school_members (
  school_id uuid not null references public.schools(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  role text not null default 'teacher' check (role in ('admin','teacher')),
  email text,
  joined_at timestamptz not null default now(),
  primary key (school_id, user_id)
);

-- Generic synced records: learners / staff / marks / timetable.
-- Report cards + analysis are computed on-device from learners+marks,
-- so they sync automatically when those records sync.
create table if not exists public.sync_records (
  school_id uuid not null references public.schools(id) on delete cascade,
  entity_type text not null check (entity_type in ('learner','staff','mark','timetable')),
  entity_uuid text not null,
  payload jsonb not null default '{}'::jsonb,
  updated_at_ms bigint not null,
  deleted boolean not null default false,
  device_id text not null default '',
  updated_by uuid references auth.users(id),
  primary key (school_id, entity_type, entity_uuid)
);
create index if not exists sync_records_pull_idx
  on public.sync_records (school_id, updated_at_ms);

alter table public.schools enable row level security;
alter table public.school_members enable row level security;
alter table public.sync_records enable row level security;

create or replace function public.is_member(sid uuid)
returns boolean language sql security definer set search_path = public as $$
  select exists (select 1 from public.school_members
                 where school_id = sid and user_id = auth.uid());
$$;

drop policy if exists schools_select on public.schools;
create policy schools_select on public.schools for select
  using (public.is_member(id));
drop policy if exists members_select on public.school_members;
create policy members_select on public.school_members for select
  using (public.is_member(school_id));
drop policy if exists records_all on public.sync_records;
create policy records_all on public.sync_records for all
  using (public.is_member(school_id))
  with check (public.is_member(school_id));
-- No direct insert/update policies on schools/school_members:
-- membership changes only via the security-definer RPCs below.

create or replace function public.create_school(school_name text)
returns json language plpgsql security definer set search_path = public as $$
declare sid uuid; code text;
begin
  if auth.uid() is null then raise exception 'not signed in'; end if;
  code := upper(substr(md5(random()::text || clock_timestamp()::text), 1, 8));
  insert into public.schools(name, invite_code, created_by)
    values (coalesce(nullif(trim(school_name),''),'My School'), code, auth.uid())
    returning id into sid;
  insert into public.school_members(school_id, user_id, role, email)
    values (sid, auth.uid(), 'admin', auth.jwt() ->> 'email');
  return json_build_object('school_id', sid, 'invite_code', code, 'role', 'admin');
end $$;

create or replace function public.join_school(invite_code text)
returns json language plpgsql security definer set search_path = public as $$
declare sid uuid; code text; r text;
begin
  if auth.uid() is null then raise exception 'not signed in'; end if;
  select id, invite_code into sid, code from public.schools
    where invite_code = upper(trim(join_school.invite_code));
  if sid is null then raise exception 'Invalid invite code'; end if;
  insert into public.school_members(school_id, user_id, role, email)
    values (sid, auth.uid(), 'teacher', auth.jwt() ->> 'email')
    on conflict (school_id, user_id) do nothing;
  select role into r from public.school_members
    where school_id = sid and user_id = auth.uid();
  return json_build_object('school_id', sid, 'invite_code', code, 'role', r);
end $$;

grant execute on function public.create_school(text) to authenticated;
grant execute on function public.join_school(text) to authenticated;

-- Restore membership after sign-in on a new phone (app also queries
-- school_members directly, so this is a convenience/future-proofing).
create or replace function public.my_school()
returns json language plpgsql security definer set search_path = public as $$
declare r record;
begin
  if auth.uid() is null then raise exception 'not signed in'; end if;
  select m.school_id, m.role, s.invite_code, s.name into r
    from public.school_members m join public.schools s on s.id=m.school_id
   where m.user_id=auth.uid() limit 1;
  if r is null then return null; end if;
  return json_build_object('school_id',r.school_id,'role',r.role,
                           'invite_code',r.invite_code,'school_name',r.name);
end $$;
grant execute on function public.my_school() to authenticated;
