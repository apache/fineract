@ShareAccount
Feature: ShareMarketPrice

  Background:
    Given Admin sets the business date to "01 January 2025"
    And Admin creates a EUR savings product with dormancy tracking
    And Admin creates a EUR share product with unit price 2 and the following market prices:
      | From date        | Price |
      | 01 February 2025 | 3     |
      | 01 March 2025    | 4     |
      | 01 April 2025    | 5     |
      | 01 May 2025      | 6     |
      | 01 June 2025     | 7     |
    And Admin creates a client with random data
    And Client creates a "first" new EUR savings account with "01 January 2025" submitted on date
    And Approve "first" EUR savings account on "01 January 2025" date
    And Activate "first" EUR savings account on "01 January 2025" date

  Scenario: The price shown and the price charged change on the day a market price period starts
    When Admin sets the business date to "31 March 2025"
    And Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "31 March 2025" date
    Then Share account linked to the "first" EUR savings account shows a market price of 4
    And Share account linked to the "first" EUR savings account has the following share transactions:
      | Date          | Type      | Shares | Price |
      | 31 March 2025 | purchased | 100    | 4.0   |
    When Admin sets the business date to "01 April 2025"
    And Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 April 2025" date
    Then Share account linked to the "first" EUR savings account shows a market price of 5
    And Share account linked to the "first" EUR savings account has the following share transactions:
      | Date          | Type      | Shares | Price |
      | 01 April 2025 | purchased | 100    | 5.0   |

  Scenario: Additional purchases and redemptions are charged the latest price that started by the requested date
    When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
    And Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin sets the business date to "15 June 2025"
    And Admin applies for 50 additional shares on the share account linked to the "first" EUR savings account on "15 March 2025" date
    And Admin redeems 10 shares of the share account linked to the "first" EUR savings account on "01 May 2025" date
    Then Share account linked to the "first" EUR savings account shows a market price of 7
    And Share account linked to the "first" EUR savings account has the following share transactions:
      | Date            | Type      | Shares | Price |
      | 01 January 2025 | purchased | 100    | 2.0   |
      | 15 March 2025   | purchased | 50     | 4.0   |
      | 01 May 2025     | redeemed  | 10     | 6.0   |

  Scenario: The unit price is used before the first market price period starts
    When Admin sets the business date to "31 January 2025"
    And Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "31 January 2025" date
    Then Share account linked to the "first" EUR savings account shows a market price of 2
    And Share account linked to the "first" EUR savings account has the following share transactions:
      | Date            | Type      | Shares | Price |
      | 31 January 2025 | purchased | 100    | 2.0   |

  Scenario: Closing a share account redeems its shares at the latest price that started by the closing date
    When Admin submits a share account application with 100 shares linked to the "first" EUR savings account on "01 January 2025" date
    And Admin approves the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin activates the share account linked to the "first" EUR savings account on "01 January 2025" date
    And Admin sets the business date to "15 June 2025"
    And Admin closes the share account linked to the "first" EUR savings account on "30 April 2025" date
    Then Share account linked to the "first" EUR savings account has status "Closed"
    And Share account linked to the "first" EUR savings account shows a market price of 7
    And Share account linked to the "first" EUR savings account has the following share transactions:
      | Date            | Type      | Shares | Price |
      | 01 January 2025 | purchased | 100    | 2.0   |
      | 30 April 2025   | redeemed  | 100    | 5.0   |
