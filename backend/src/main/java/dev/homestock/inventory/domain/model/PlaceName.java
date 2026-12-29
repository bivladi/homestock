package dev.homestock.inventory.domain.model;

import dev.homestock.inventory.domain.exception.InvalidPlaceException;
import dev.homestock.inventory.domain.policy.Names;
import dev.homestock.text.VisibleText;

/** The name of a place, checked against spec 2.2, written in one way ({@link VisibleText#tidy}). */
public record PlaceName(String value) {
  public PlaceName {
    value = VisibleText.tidy(value);
    var problem = Names.problem(value);
    if (problem != null) {
      throw new InvalidPlaceException("name", problem);
    }
  }
}
