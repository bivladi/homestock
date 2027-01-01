package dev.homestock.households.domain.enums;

/** What a member may try to do in a household, with the words used to refuse it. */
public enum Action {
  VIEW("seeing this household"),
  LEAVE("leaving this household"),
  CHANGE_DETAILS("changing this household's details"),
  MANAGE_INVITATIONS("managing invitations"),
  CHANGE_ITEMS("changing items and places"),
  CHANGE_AMOUNTS("changing amounts and the shopping list"),
  DELETE("deleting this household");

  private final String description;

  Action(String description) {
    this.description = description;
  }

  /**
   * For messages to people, such as "Your role does not allow changing this household's details."
   */
  public String description() {
    return description;
  }
}
