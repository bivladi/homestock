-- Labels that say where the items of a household are (phase 1, spec 2.2).
create table place (
  id uuid primary key default uuidv7(),
  household_id uuid not null references household,
  -- text: Java limits it to 80 characters as people see them.
  name text not null,
  -- Goes up by one with every change, so a change based on an old version can be refused.
  version bigint not null default 0,
  -- Chosen by the app that added it, so that a repeated request adds nothing.
  idempotency_key uuid not null,
  created_at timestamptz not null default now(),
  unique (household_id, idempotency_key)
);

-- One place for each name, whatever its case. It also finds a household's places.
create unique index place_name on place (household_id, lower(name));
