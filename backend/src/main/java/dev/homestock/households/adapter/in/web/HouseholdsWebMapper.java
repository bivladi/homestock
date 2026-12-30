package dev.homestock.households.adapter.in.web;

import dev.homestock.contract.Household;
import dev.homestock.contract.HouseholdChanges;
import dev.homestock.contract.HouseholdSummary;
import dev.homestock.contract.NewHousehold;
import dev.homestock.households.application.port.in.command.ChangeHousehold;
import dev.homestock.households.application.port.in.command.CreateHousehold;
import dev.homestock.households.application.port.in.view.HouseholdSummaryView;
import dev.homestock.households.application.port.in.view.HouseholdView;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/** Between the contract and the input port. */
@Mapper(unmappedSourcePolicy = ReportingPolicy.ERROR)
interface HouseholdsWebMapper {
  CreateHousehold create(NewHousehold household);

  ChangeHousehold change(HouseholdChanges changes);

  Household household(HouseholdView household);

  List<HouseholdSummary> summaries(List<HouseholdSummaryView> households);
}
