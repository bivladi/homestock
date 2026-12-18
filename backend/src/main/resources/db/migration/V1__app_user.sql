-- Our own id for each person, linked to the identity provider's id (ADR 4).
create table app_user (
  id uuid primary key default uuidv7(),
  issuer text not null,
  subject text not null,
  display_name text not null,
  email text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (issuer, subject)
);
