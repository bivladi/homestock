package dev.homestock.inventory.adapter.in.web;

import dev.homestock.contract.Entry;
import dev.homestock.contract.EntryChanges;
import dev.homestock.contract.NewEntry;
import dev.homestock.inventory.application.port.in.command.AddEntry;
import dev.homestock.inventory.application.port.in.command.ChangeEntry;
import dev.homestock.inventory.application.port.in.view.EntryView;
import dev.homestock.inventory.domain.enums.EntryStatus;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/** Between the contract and the input port. */
@Mapper(uses = UtcTimes.class, unmappedSourcePolicy = ReportingPolicy.ERROR)
interface ShoppingListWebMapper {
  @Nullable EntryStatus status(dev.homestock.contract.@Nullable EntryStatus status);

  AddEntry add(NewEntry entry);

  ChangeEntry change(EntryChanges changes);

  Entry entry(EntryView entry);

  List<Entry> entries(List<EntryView> entries);
}
