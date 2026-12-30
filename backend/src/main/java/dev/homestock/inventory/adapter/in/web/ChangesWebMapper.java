package dev.homestock.inventory.adapter.in.web;

import dev.homestock.contract.Change;
import dev.homestock.contract.ChangePage;
import dev.homestock.inventory.application.port.in.view.ChangePageView;
import dev.homestock.inventory.application.port.in.view.ChangeView;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/** Between the contract and the input port. */
@Mapper(uses = UtcTimes.class, unmappedSourcePolicy = ReportingPolicy.ERROR)
interface ChangesWebMapper {
  @Mapping(target = "type", source = "kind")
  Change change(ChangeView change);

  ChangePage page(ChangePageView page);
}
