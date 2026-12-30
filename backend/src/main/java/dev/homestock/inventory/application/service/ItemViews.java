package dev.homestock.inventory.application.service;

import dev.homestock.inventory.application.port.in.view.ItemView;
import dev.homestock.inventory.domain.model.Item;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Items as the input port shows them. */
@Mapper
interface ItemViews {
  @Mapping(target = "name", source = "details.name")
  @Mapping(target = "unit", source = "details.unit")
  @Mapping(target = "minimum", source = "details.minimum")
  @Mapping(target = "low", expression = "java(item.low())")
  ItemView view(Item item);

  List<ItemView> views(List<Item> items);

  /** A set has no order of its own, and people should not see places jump. */
  default List<UUID> sorted(Set<UUID> placeIds) {
    return placeIds.stream().sorted().toList();
  }
}
