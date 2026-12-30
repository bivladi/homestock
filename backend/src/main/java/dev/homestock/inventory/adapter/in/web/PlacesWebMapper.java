package dev.homestock.inventory.adapter.in.web;

import dev.homestock.contract.Place;
import dev.homestock.inventory.application.port.in.view.PlaceView;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/** Between the contract and the input port. */
@Mapper(unmappedSourcePolicy = ReportingPolicy.ERROR)
interface PlacesWebMapper {
  Place place(PlaceView place);

  List<Place> places(List<PlaceView> places);
}
