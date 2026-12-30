package dev.homestock.households.application.service;

import dev.homestock.households.application.port.in.view.HouseholdSummaryView;
import dev.homestock.households.application.port.in.view.HouseholdView;
import dev.homestock.households.domain.model.Household;
import dev.homestock.households.domain.model.HouseholdSummary;
import org.mapstruct.Mapper;

/** Households as the input port shows them. */
@Mapper
interface HouseholdViews {
  HouseholdView view(Household household);

  HouseholdSummaryView summary(HouseholdSummary household, int toBuy);
}
