package dev.homestock.households.application.service;

import dev.homestock.households.application.port.in.view.MemberView;
import dev.homestock.households.domain.model.Member;
import java.util.List;
import org.mapstruct.Mapper;

/** Members as the input port shows them. */
@Mapper
interface MemberViews {
  MemberView view(Member member);

  List<MemberView> views(List<Member> members);
}
