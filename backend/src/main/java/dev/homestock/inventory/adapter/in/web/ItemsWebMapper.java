package dev.homestock.inventory.adapter.in.web;

import dev.homestock.contract.Item;
import dev.homestock.contract.ItemChanges;
import dev.homestock.contract.NewItem;
import dev.homestock.inventory.application.port.in.command.AddItem;
import dev.homestock.inventory.application.port.in.command.ChangeItem;
import dev.homestock.inventory.application.port.in.view.ItemView;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/** Between the contract and the input port. */
@Mapper(unmappedSourcePolicy = ReportingPolicy.ERROR)
interface ItemsWebMapper {
  AddItem add(NewItem item);

  ChangeItem change(ItemChanges changes);

  Item item(ItemView item);

  List<Item> items(List<ItemView> items);
}
