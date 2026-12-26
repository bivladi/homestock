-- Invitations to join a household (spec 2.4).
create table invitation (
  id uuid primary key default uuidv7(),
  household_id uuid not null references household,
  -- In lower case: Java writes every address in one form, so equal addresses are equal text.
  email text not null,
  role text not null check (role in ('VIEWER', 'MEMBER', 'ADMIN', 'OWNER')),
  -- SHA-256 of the token in the link. Null until the first email is sent. The token itself is
  -- never stored.
  token_hash bytea unique,
  -- An invitation that has expired stays PENDING: see expires_at.
  status text not null default 'PENDING' check (status in ('PENDING', 'ACCEPTED', 'REVOKED')),
  invited_by uuid not null references app_user,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null
);

-- One pending invitation for each address. It also finds a household's pending invitations.
create unique index invitation_pending on invitation (household_id, email)
  where status = 'PENDING';
