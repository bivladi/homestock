package dev.homestock.inventory.application.service;

import dev.homestock.inventory.application.port.in.view.ChangeView;
import dev.homestock.inventory.domain.model.ItemChange;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Changes as the input port shows them. */
@Mapper
interface ChangeViews {
  @Mapping(target = "amountDifference", source = "effect.difference")
  @Mapping(target = "counting", source = "effect.counting")
  @Mapping(target = "runningLow", source = "effect.runningLow")
  @Mapping(target = "undoable", expression = "java(change.undoable())")
  ChangeView view(ItemChange change);

  List<ChangeView> views(List<ItemChange> changes);
}
