-- Deleting an item, which happens with its household, looks for entries that refer to it. The
-- unique index knows open ones only (phase 1, spec 2.7).
create index shopping_list_entry_any_item on shopping_list_entry (item_id);
