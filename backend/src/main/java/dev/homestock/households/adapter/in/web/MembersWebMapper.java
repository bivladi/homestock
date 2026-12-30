package dev.homestock.households.adapter.in.web;

import dev.homestock.contract.Member;
import dev.homestock.households.application.port.in.view.MemberView;
import dev.homestock.households.domain.enums.Role;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/** Between the contract and the input port. */
@Mapper(uses = UtcTimes.class, unmappedSourcePolicy = ReportingPolicy.ERROR)
interface MembersWebMapper {
  Role role(dev.homestock.contract.Role role);

  Member member(MemberView member);

  List<Member> members(List<MemberView> members);
}
