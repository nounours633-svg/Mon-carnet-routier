-- Widget Android Mon Carnet Routier
-- À examiner puis appliquer uniquement après validation. Ce fichier n'est PAS exécuté automatiquement.
-- Les tables sont dans public uniquement pour permettre l'accès via PostgREST par le backend.
-- Aucun droit n'est accordé à anon/authenticated : seul service_role peut les lire/écrire.
-- RLS reste activé comme défense supplémentaire.

create table if not exists public.widget_pairing_codes (
  code_hash text primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null,
  redeemed_at timestamptz
);

create index if not exists widget_pairing_codes_expiry_idx
  on public.widget_pairing_codes (expires_at);

create table if not exists public.widget_tokens (
  token_hash text primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null,
  last_used_at timestamptz,
  revoked_at timestamptz
);

create index if not exists widget_tokens_user_idx
  on public.widget_tokens (user_id);

alter table public.widget_pairing_codes enable row level security;
alter table public.widget_tokens enable row level security;

revoke all on public.widget_pairing_codes from public, anon, authenticated;
revoke all on public.widget_tokens from public, anon, authenticated;
grant select, insert, update, delete on public.widget_pairing_codes to service_role;
grant select, insert, update, delete on public.widget_tokens to service_role;

comment on table public.widget_pairing_codes is
  'Codes temporaires à usage unique pour associer un widget Android à un compte.';
comment on table public.widget_tokens is
  'Jetons opaques révocables du widget Android ; seuls leurs hash sont stockés.';
