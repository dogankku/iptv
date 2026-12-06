-- Ekran IPTV senkron tablosu: kullanıcı başına tek satır JSON.
create table if not exists public.ekran_sync (
  user_id uuid primary key references auth.users (id) on delete cascade,
  data jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now()
);

alter table public.ekran_sync enable row level security;

create policy "kendi satırını oku" on public.ekran_sync
  for select to authenticated using ((select auth.uid()) = user_id);

create policy "kendi satırını ekle" on public.ekran_sync
  for insert to authenticated with check ((select auth.uid()) = user_id);

create policy "kendi satırını güncelle" on public.ekran_sync
  for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);

create policy "kendi satırını sil" on public.ekran_sync
  for delete to authenticated using ((select auth.uid()) = user_id);

create or replace function public.ekran_sync_touch() returns trigger
language plpgsql set search_path = '' as $$
begin
  new.updated_at := now();
  return new;
end $$;

drop trigger if exists ekran_sync_touch on public.ekran_sync;
create trigger ekran_sync_touch before update on public.ekran_sync
  for each row execute function public.ekran_sync_touch();
