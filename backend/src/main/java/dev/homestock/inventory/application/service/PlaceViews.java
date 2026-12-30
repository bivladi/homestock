package dev.homestock.inventory.application.service;

import dev.homestock.inventory.application.port.in.PlaceView;
import dev.homestock.inventory.domain.model.Place;
import java.util.List;
import org.mapstruct.Mapper;

/** Places as the input port shows them. */
@Mapper
interface PlaceViews {
  PlaceView view(Place place);

  List<PlaceView> views(List<Place> places);
}
