package dev.homestock.households.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.contract.HouseholdChanges;
import dev.homestock.households.application.port.in.command.ChangeHousehold;
import org.junit.jupiter.api.Test;

class HouseholdsWebMapperTest {
  private final HouseholdsWebMapper mapper = new HouseholdsWebMapperImpl();

  /** Left out means "stays as it is". */
  @Test
  void whatWasLeftOutStaysNull() {
    assertThat(mapper.change(new HouseholdChanges(3L, null, null, null)))
        .isEqualTo(new ChangeHousehold(3, null, null, null));
  }
}
