-- Households and who belongs to them, with which role (spec 2.2 and 2.3).
create table household (
  id uuid primary key default uuidv7(),
  -- text: Java limits the name to 80 characters as people see them, which can be many more
  -- code points, such as 80 family emoji.
  name text not null,
  timezone text not null,
  currency char(3) not null,
  -- Goes up by one with every change, so a change based on an old version can be refused.
  version bigint not null default 0,
  created_at timestamptz not null default now()
);

create table membership (
  household_id uuid not null references household,
  user_id uuid not null references app_user,
  role text not null check (role in ('VIEWER', 'MEMBER', 'ADMIN', 'OWNER')),
  joined_at timestamptz not null default now(),
  primary key (household_id, user_id)
);

-- Lists a person's households.
create index membership_user on membership (user_id);
