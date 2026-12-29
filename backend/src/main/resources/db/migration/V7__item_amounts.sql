-- Changing amounts, the mark "running low" and undo (phase 1, spec 2.3 and 3.2).
alter table item add column running_low boolean not null default false;

alter table item_change
  drop constraint item_change_kind_check,
  add constraint item_change_kind_check
    check (kind in ('ADDED', 'USED', 'CORRECTED', 'RUNNING_LOW', 'UNDO', 'REMOVED')),
  -- True when the change started counting the item, false when it stopped. Otherwise null.
  add column counting boolean,
  -- True when the change set the mark, false when it took it away. Otherwise null.
  add column running_low boolean,
  -- The change that this one reverses. A change is undone once.
  add column undoes uuid unique references item_change;

-- The activity of a household, newest first.
create index item_change_household on item_change (household_id, id);
