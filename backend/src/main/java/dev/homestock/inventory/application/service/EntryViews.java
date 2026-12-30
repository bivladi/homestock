package dev.homestock.inventory.application.service;

import dev.homestock.inventory.application.port.in.EntryView;
import dev.homestock.inventory.domain.model.ListEntry;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Entries of the "to buy" list as the input port shows them. */
@Mapper
interface EntryViews {
  @Mapping(target = "id", source = "named.entry.id")
  @Mapping(target = "status", source = "named.entry.status")
  @Mapping(target = "name", expression = "java(listed.name())")
  @Mapping(target = "itemId", source = "named.entry.itemId")
  @Mapping(target = "unit", source = "item.details.unit")
  @Mapping(target = "amount", source = "item.amount")
  @Mapping(target = "minimum", source = "item.details.minimum")
  @Mapping(target = "low", expression = "java(listed.low())")
  @Mapping(target = "quantity", source = "named.entry.quantity")
  @Mapping(target = "suggestedQuantity", expression = "java(listed.suggestedQuantity())")
  @Mapping(target = "addedBy", source = "named.addedBy")
  @Mapping(target = "orderedBy", source = "named.orderedBy")
  @Mapping(target = "orderedAt", source = "named.entry.orderedAt")
  @Mapping(target = "removable", expression = "java(listed.removable())")
  @Mapping(target = "changeId", source = "named.finishedBy")
  @Mapping(target = "version", source = "named.entry.version")
  EntryView view(ListEntry listed);

  List<EntryView> views(List<ListEntry> listed);
}
