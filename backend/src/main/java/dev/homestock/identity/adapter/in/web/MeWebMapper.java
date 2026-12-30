package dev.homestock.identity.adapter.in.web;

import dev.homestock.contract.Me;
import dev.homestock.identity.application.port.in.view.SignedInUser;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/** Between the contract and the input port. */
@Mapper(unmappedSourcePolicy = ReportingPolicy.ERROR)
interface MeWebMapper {
  @BeanMapping(ignoreUnmappedSourceProperties = "emailVerified")
  Me me(SignedInUser user);
}
