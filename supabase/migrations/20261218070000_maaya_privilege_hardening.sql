-- Tighten MAAYA table grants. Supabase projects can have broad default privileges
-- for authenticated; RLS remains enabled as a second layer of protection.
revoke all on table
  public.maaya_memories,
  public.maaya_conversations,
  public.maaya_messages,
  public.maaya_settings
from anon, public, authenticated;

grant select, insert, update, delete on table
  public.maaya_memories,
  public.maaya_conversations,
  public.maaya_settings
to authenticated;

grant select, insert, delete on table public.maaya_messages to authenticated;
