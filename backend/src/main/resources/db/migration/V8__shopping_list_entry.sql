-- The "to buy" list of a household (phase 1, spec 2.4 and 3.2).
create table shopping_list_entry (
  id uuid primary key default uuidv7(),
  household_id uuid not null references household,
  -- An item, or a text for what the household does not track. Java limits it to 80 characters.
  item_id uuid references item,
  text text,
  -- TO_BUY and ORDERED are open: people see them.
  status text not null default 'TO_BUY' check (status in ('TO_BUY', 'ORDERED', 'DONE')),
  -- How many were ordered. Null when nobody said, or nothing is ordered.
  quantity integer check (quantity between 1 and 9999),
  -- Null when the app added it, because the item is low.
  added_by uuid references app_user,
  -- Both stay when the order has arrived, as does the quantity, so that undoing the arrival brings
  -- the order back as it was.
  ordered_by uuid references app_user,
  ordered_at timestamptz,
  -- Chosen by the app of the person who added it, so that a repeated request does nothing.
  idempotency_key uuid,
  -- Goes up by one with every change.
  version bigint not null default 0,
  created_at timestamptz not null default now(),
  check ((item_id is null) <> (text is null)),
  check (status <> 'ORDERED' or (ordered_by is not null and ordered_at is not null)),
  unique (household_id, idempotency_key)
);

-- An item is on the list once.
create unique index shopping_list_entry_item on shopping_list_entry (item_id)
  where status <> 'DONE';

-- What people see. Finished entries stay, and there will be many.
create index shopping_list_entry_open on shopping_list_entry (household_id)
  where status <> 'DONE';

alter table item_change
  drop constraint item_change_kind_check,
  add constraint item_change_kind_check
    check (kind in ('ADDED', 'USED', 'CORRECTED', 'RUNNING_LOW', 'BOUGHT', 'ARRIVED', 'UNDO',
                    'REMOVED')),
  -- The entry that BOUGHT and ARRIVED finished. One that came back can be removed.
  add column entry_id uuid references shopping_list_entry on delete set null;

create index item_change_entry on item_change (entry_id) where entry_id is not null;

-- What is low already.
insert into shopping_list_entry (household_id, item_id)
select household_id, id from item
where removed_at is null and (running_low or amount < minimum);
