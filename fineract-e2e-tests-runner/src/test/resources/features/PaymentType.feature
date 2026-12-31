@PaymentTypeFeature
Feature: PaymentType

  Scenario: A payment type that is created with only a name gets the default values
    When Admin creates a payment type with only a name
    Then The payment type has position 0 and is not system defined

  Scenario: A payment type with a blank name or a negative position is refused
    Then Creating a payment type with name "" is refused because the name is blank
    And Creating a payment type with name "   " is refused because the name is blank
    And Creating a payment type with position -1 is refused because the position is negative
    When Admin creates a payment type with only a name
    Then Updating the payment type with name "" is refused because the name is blank
    And Updating the payment type with name "   " is refused because the name is blank
    And Updating the payment type with position -1 is refused because the position is negative
    And The payment type still has its name and position 0
