-- Ortak Galeri - Supabase Schema
-- Supabase Dashboard -> SQL Editor kısmına yapıştırıp "Run" butonuna basın.

create table if not exists public.spaces (
    id text primary key,
    name text not null,
    kind text not null check (kind in ('FOLDER', 'EVENT')),
    join_code text not null unique,
    created_by text not null,
    storage_policy_id text not null default 'permanent',
    starts_at timestamptz,
    ends_at timestamptz,
    allow_guest_upload boolean not null default true,
    created_at timestamptz not null default now()
);

create table if not exists public.albums (
    id text primary key,
    space_id text not null references public.spaces(id) on delete cascade,
    parent_id text,
    name text not null,
    created_at timestamptz not null default now()
);

create table if not exists public.media_items (
    id text primary key,
    space_id text not null references public.spaces(id) on delete cascade,
    album_id text not null references public.albums(id) on delete cascade,
    name text not null,
    size_bytes bigint not null default 0,
    thumbnail_url text not null,
    original_url text not null,
    uploader_id text not null,
    captured_at timestamptz not null default now(),
    uploaded_at timestamptz not null default now(),
    expires_at timestamptz,
    exif_summary jsonb not null default '{}'::jsonb,
    download_count int not null default 0,
    width_px int not null default 1920,
    height_px int not null default 1080,
    color_seed int not null default 0
);

create table if not exists public.reactions (
    id bigserial primary key,
    media_id text not null references public.media_items(id) on delete cascade,
    user_id text not null,
    code text not null,
    created_at timestamptz not null default now()
);

-- Demo/Okul projesi için RLS kapatılır veya açık policy verilir
alter table public.spaces enable row level security;
alter table public.albums enable row level security;
alter table public.media_items enable row level security;
alter table public.reactions enable row level security;

drop policy if exists "public_all_spaces" on public.spaces;
create policy "public_all_spaces" on public.spaces for all using (true) with check (true);

drop policy if exists "public_all_albums" on public.albums;
create policy "public_all_albums" on public.albums for all using (true) with check (true);

drop policy if exists "public_all_media" on public.media_items;
create policy "public_all_media" on public.media_items for all using (true) with check (true);

drop policy if exists "public_all_reactions" on public.reactions;
create policy "public_all_reactions" on public.reactions for all using (true) with check (true);

-- Storage (photos bucket) izinleri
insert into storage.buckets (id, name, public)
values ('photos', 'photos', true)
on conflict (id) do update set public = true;

drop policy if exists "public_read_photos" on storage.objects;
create policy "public_read_photos" on storage.objects for select using (bucket_id = 'photos');

drop policy if exists "public_insert_photos" on storage.objects;
create policy "public_insert_photos" on storage.objects for insert with check (bucket_id = 'photos');

drop policy if exists "public_delete_photos" on storage.objects;
create policy "public_delete_photos" on storage.objects for delete using (bucket_id = 'photos');
