-- MAAYA long-term memory foundation.
-- Apply only after the linked Supabase project is restored and the app has Supabase Auth.
create extension if not exists pgcrypto;

create table if not exists public.maaya_memories (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users(id) on delete cascade,
  memory_type text not null check (memory_type in ('preference','profile','goal','project','relationship','event','fact','other')),
  content text not null check (char_length(content) between 1 and 4000),
  importance smallint not null default 3 check (importance between 1 and 5),
  source text not null default 'user_confirmed' check (source in ('user_confirmed','user_shared','assistant_suggested')),
  tags text[] not null default '{}',
  is_pinned boolean not null default false,
  last_used_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  search_document tsvector not null default ''::tsvector
);

create or replace function public.maaya_refresh_memory_search_document()
returns trigger
language plpgsql
set search_path = ''
as $maaya$
begin
  new.search_document := to_tsvector('simple'::regconfig, coalesce(new.content, '') || ' ' || array_to_string(new.tags, ' '));
  return new;
end;
$maaya$;
revoke all on function public.maaya_refresh_memory_search_document() from public, anon, authenticated;

drop trigger if exists maaya_memories_search_document_trigger on public.maaya_memories;
create trigger maaya_memories_search_document_trigger
before insert or update of content, tags on public.maaya_memories
for each row execute function public.maaya_refresh_memory_search_document();

create index if not exists maaya_memories_owner_updated_idx on public.maaya_memories(owner_id, updated_at desc);
create index if not exists maaya_memories_search_idx on public.maaya_memories using gin(search_document);
create index if not exists maaya_memories_tags_idx on public.maaya_memories using gin(tags);

alter table public.maaya_memories enable row level security;
revoke all on public.maaya_memories from anon, public;
grant select, insert, update, delete on public.maaya_memories to authenticated;

drop policy if exists "Users read their own MAAYA memories" on public.maaya_memories;
create policy "Users read their own MAAYA memories" on public.maaya_memories
for select to authenticated using ((select auth.uid()) = owner_id);
drop policy if exists "Users create their own MAAYA memories" on public.maaya_memories;
create policy "Users create their own MAAYA memories" on public.maaya_memories
for insert to authenticated with check ((select auth.uid()) = owner_id);
drop policy if exists "Users update their own MAAYA memories" on public.maaya_memories;
create policy "Users update their own MAAYA memories" on public.maaya_memories
for update to authenticated using ((select auth.uid()) = owner_id) with check ((select auth.uid()) = owner_id);
drop policy if exists "Users delete their own MAAYA memories" on public.maaya_memories;
create policy "Users delete their own MAAYA memories" on public.maaya_memories
for delete to authenticated using ((select auth.uid()) = owner_id);

create table if not exists public.maaya_conversations (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references auth.users(id) on delete cascade,
  title text not null default 'New conversation',
  summary text not null default '',
  started_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (id, owner_id)
);
create index if not exists maaya_conversations_owner_updated_idx on public.maaya_conversations(owner_id, updated_at desc);
alter table public.maaya_conversations enable row level security;
revoke all on public.maaya_conversations from anon, public;
grant select, insert, update, delete on public.maaya_conversations to authenticated;

drop policy if exists "Users manage their own MAAYA conversations" on public.maaya_conversations;
create policy "Users manage their own MAAYA conversations" on public.maaya_conversations
for all to authenticated using ((select auth.uid()) = owner_id) with check ((select auth.uid()) = owner_id);

create table if not exists public.maaya_messages (
  id uuid primary key default gen_random_uuid(),
  conversation_id uuid not null,
  owner_id uuid not null references auth.users(id) on delete cascade,
  role text not null check (role in ('user','assistant','system')),
  content text not null check (char_length(content) <= 12000),
  created_at timestamptz not null default now(),
  retention_until timestamptz not null default (now() + interval '90 days'),
  foreign key (conversation_id, owner_id) references public.maaya_conversations(id, owner_id) on delete cascade
);
create index if not exists maaya_messages_conversation_time_idx on public.maaya_messages(conversation_id, created_at);
create index if not exists maaya_messages_owner_retention_idx on public.maaya_messages(owner_id, retention_until);
alter table public.maaya_messages enable row level security;
revoke all on public.maaya_messages from anon, public;
grant select, insert, delete on public.maaya_messages to authenticated;

drop policy if exists "Users read their own MAAYA messages" on public.maaya_messages;
create policy "Users read their own MAAYA messages" on public.maaya_messages
for select to authenticated using ((select auth.uid()) = owner_id);
drop policy if exists "Users add their own MAAYA messages" on public.maaya_messages;
create policy "Users add their own MAAYA messages" on public.maaya_messages
for insert to authenticated with check (
  (select auth.uid()) = owner_id
  and exists (
    select 1 from public.maaya_conversations c
    where c.id = conversation_id and c.owner_id = (select auth.uid())
  )
);
drop policy if exists "Users delete their own MAAYA messages" on public.maaya_messages;
create policy "Users delete their own MAAYA messages" on public.maaya_messages
for delete to authenticated using ((select auth.uid()) = owner_id);

create table if not exists public.maaya_settings (
  owner_id uuid primary key references auth.users(id) on delete cascade,
  language_style text not null default 'tanglish',
  voice_style text not null default 'indian_tamil_female',
  timezone text not null default 'Asia/Colombo',
  memory_enabled boolean not null default true,
  transcript_retention_days integer not null default 90 check (transcript_retention_days between 0 and 3650),
  preferences jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
alter table public.maaya_settings enable row level security;
revoke all on public.maaya_settings from anon, public;
grant select, insert, update, delete on public.maaya_settings to authenticated;

drop policy if exists "Users manage their own MAAYA settings" on public.maaya_settings;
create policy "Users manage their own MAAYA settings" on public.maaya_settings
for all to authenticated using ((select auth.uid()) = owner_id) with check ((select auth.uid()) = owner_id);

create or replace function public.maaya_search_memories(search_text text, result_limit integer default 8)
returns table (id uuid, memory_type text, content text, importance smallint, tags text[], is_pinned boolean, updated_at timestamptz)
language sql stable security invoker
set search_path = ''
as $$
  select m.id, m.memory_type, m.content, m.importance, m.tags, m.is_pinned, m.updated_at
  from public.maaya_memories m
  where m.owner_id = (select auth.uid())
    and m.search_document @@ plainto_tsquery('simple', coalesce(search_text, ''))
  order by m.is_pinned desc, m.importance desc, m.updated_at desc
  limit least(greatest(coalesce(result_limit, 8), 1), 20);
$$;
revoke all on function public.maaya_search_memories(text, integer) from public, anon;
grant execute on function public.maaya_search_memories(text, integer) to authenticated;

-- Transcript expiry is enforced by a scheduled server-side cleanup job later.
-- Curated memories have no automatic expiry; users can review, edit, export, or delete them.
