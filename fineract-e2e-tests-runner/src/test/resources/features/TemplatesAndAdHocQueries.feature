@TemplatesAndAdHocQueriesFeature
Feature: Templates and ad hoc queries

  @TestRailId:C132504
  Scenario: A template with a plain placeholder is merged
    When Admin creates a template with text "Hello {{name}}"
    Then Merging the last created template with value "World" succeeds

  @TestRailId:C132505
  Scenario: A template that includes another template by name is rejected
    When Admin creates a template with text "Hello {{>other}}"
    Then Merging the last created template with value "World" is rejected

  Scenario: A template is created with its mappers
    When Admin creates a template with text "Hello {{client.displayName}}" and the following mappers:
      | order | key      | value                            |
      | 0     | client   | v1/clients/{{clientId}}          |
      | 1     | accounts | v1/clients/{{clientId}}/accounts |
    Then The last created template has only the following mappers:
      | order | key      | value                            |
      | 0     | client   | v1/clients/{{clientId}}          |
      | 1     | accounts | v1/clients/{{clientId}}/accounts |

  Scenario: A template that is created without mappers has none
    When Admin creates a template with text "Hello {{name}}"
    Then The last created template has no mappers
    Then Merging the last created template with value "World" succeeds

  Scenario: Updating a template replaces the mappers it was created with
    When Admin creates a template with text "Hello {{client.displayName}}" and the following mappers:
      | order | key    | value                   |
      | 0     | client | v1/clients/{{clientId}} |
    When Admin updates the last created template with text "Loan {{loan.accountNo}}" and the following mappers:
      | order | key  | value               |
      | 0     | loan | v1/loans/{{loanId}} |
    Then The last created template has only the following mappers:
      | order | key  | value               |
      | 0     | loan | v1/loans/{{loanId}} |

  Scenario: The old key names of the mappers are accepted when a template is created and updated
    When Admin creates a template with text "Hello {{client.displayName}}" and the following mappers in the old request format:
      | order | key    | value                   |
      | 0     | client | v1/clients/{{clientId}} |
    Then The last created template has only the following mappers:
      | order | key    | value                   |
      | 0     | client | v1/clients/{{clientId}} |
    When Admin updates the last created template with text "Loan {{loan.accountNo}}" and the following mappers in the old request format:
      | order | key  | value               |
      | 1     | loan | v1/loans/{{loanId}} |
    Then The last created template has only the following mappers:
      | order | key  | value               |
      | 1     | loan | v1/loans/{{loanId}} |

  Scenario: A template that was created with mappers is deleted
    When Admin creates a template with text "Hello {{client.displayName}}" and the following mappers:
      | order | key    | value                   |
      | 0     | client | v1/clients/{{clientId}} |
    When Admin deletes the last created template
    Then The last created template is not found

  @TestRailId:C132506
  Scenario: An ad hoc query is updated only with a valid SQL statement
    When Admin creates an ad hoc query
    Then Updating the last created ad hoc query with SQL "SELECT id FROM m_client WHERE 1 = 0" succeeds
    Then Updating the last created ad hoc query with SQL "SELECT id FROM m_client; drop table x" is rejected
