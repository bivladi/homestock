-- What a household keeps, and every change of it (phase 1, spec 2.1 and 3.2).
create table item (
  id uuid primary key default uuidv7(),
  household_id uuid not null references household,
  -- text: Java limits it to 80 characters as people see them, and the unit to 20.
  name text not null,
  unit text,
  -- Null when the item is not counted.
  amount integer check (amount between 0 and 9999),
  minimum integer not null check (minimum between 0 and 9999),
  -- Goes up by one with every change of name, unit, minimum or places.
  version bigint not null default 0,
  created_at timestamptz not null default now(),
  -- A removed item stays, because its changes refer to it.
  removed_at timestamptz
);

-- One item for each name, whatever its case. A removed item frees its name.
create unique index item_name on item (household_id, lower(name)) where removed_at is null;

create table item_place (
  item_id uuid not null references item,
  -- Removing a place takes its label off all items.
  place_id uuid not null references place on delete cascade,
  primary key (item_id, place_id)
);

create index item_place_place on item_place (place_id);

create table item_change (
  id uuid primary key default uuidv7(),
  item_id uuid not null references item,
  household_id uuid not null references household,
  kind text not null check (kind in ('ADDED', 'REMOVED')),
  user_id uuid not null references app_user,
  at timestamptz not null default now(),
  -- Null when the change does not touch the amount, or the item is not counted.
  amount_difference integer,
  amount_after integer,
  -- Chosen by the app that sent the change, so that a repeated request does nothing.
  idempotency_key uuid,
  unique (household_id, idempotency_key)
);

create index item_change_item on item_change (item_id);
