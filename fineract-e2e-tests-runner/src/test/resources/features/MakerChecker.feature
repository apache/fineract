@MakerCheckerFeature
Feature: Maker-checker

# Every scenario gives the maker only the permission of the command, and the checker only its checker permission.
# The maker's request is queued, the maker cannot check it, and the checker applies or rejects it.

# A new code value is returned as the subResourceId; the resourceId is the id of its code.
  @MakerCheckerCoverage
  Scenario Outline: With maker-checker enabled a <permission> request is only created once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates user "maker" holding only the permissions "<permission>"
    When Admin creates user "checker" holding only the permissions "<permission>_CHECKER"
    Given Maker-checker approval is required for permission "<permission>"
    When "maker" submits POST "<path>" with command "" and body '<body>'
    Then The submitted command awaits approval
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then The entity whose <id field> the approval returned can be read at "<path>"

    Examples:
      | permission          | path               | id field      | body                                                                                                                                                           |
      | CREATE_CODE         | codes              | resourceId    | {"name":"{unique}"}                                                                                                                                            |
      | CREATE_CODEVALUE    | codes/1/codevalues | subResourceId | {"name":"{unique}"}                                                                                                                                            |
      | CREATE_FUND         | funds              | resourceId    | {"name":"{unique}"}                                                                                                                                            |
      | CREATE_ROLE         | roles              | resourceId    | {"name":"{unique}","description":"maker-checker"}                                                                                                              |
      | CREATE_CLIENT       | clients            | resourceId    | {"officeId":1,"legalFormId":1,"firstname":"Maker","lastname":"{unique}","active":false,"locale":"en"}                                                          |
      | CREATE_HOLIDAY      | holidays           | resourceId    | {"name":"{unique}","fromDate":"1 March 2030","toDate":"2 March 2030","reschedulingType":1,"offices":[{"officeId":1}],"locale":"en","dateFormat":"d MMMM yyyy"} |
      | CREATE_TAXCOMPONENT | taxes/component    | resourceId    | {"name":"{unique}","percentage":10,"startDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}                                                      |
      | CREATE_TELLER       | tellers            | resourceId    | {"officeId":1,"name":"{unique}","description":"maker-checker","startDate":"1 January 2025","status":300,"locale":"en","dateFormat":"d MMMM yyyy"}              |

  @MakerCheckerCoverage
  Scenario Outline: With maker-checker enabled a <permission> change is only applied once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin sends POST "<create path>" with command "" and body '<create body>' and remembers its <id field> as "target"
    When Admin creates user "maker" holding only the permissions "<permission>"
    When Admin creates user "checker" holding only the permissions "<permission>_CHECKER"
    Given Maker-checker approval is required for permission "<permission>"
    When "maker" submits <method> "<create path>/{target}" with command "<command>" and body '<body>'
    Then The submitted command awaits approval
    Then Field "<field>" of "<create path>/{target}" is not "<value>"
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then Field "<field>" of "<create path>/{target}" is "<value>"

    Examples:
      | permission          | create path        | id field      | create body                                                                                                                                                    | method | command  | body                                                                                                                                                     | field        | value           |
      | UPDATE_CODE         | codes              | resourceId    | {"name":"{unique}"}                                                                                                                                            | PUT    |          | {"name":"Updated{unique}"}                                                                                                                               | name         | Updated{unique} |
      | UPDATE_CODEVALUE    | codes/1/codevalues | subResourceId | {"name":"{unique}"}                                                                                                                                            | PUT    |          | {"name":"Updated{unique}"}                                                                                                                               | name         | Updated{unique} |
      | UPDATE_FUND         | funds              | resourceId    | {"name":"{unique}"}                                                                                                                                            | PUT    |          | {"name":"Updated{unique}"}                                                                                                                               | name         | Updated{unique} |
      | UPDATE_ROLE         | roles              | resourceId    | {"name":"{unique}","description":"maker-checker"}                                                                                                              | PUT    |          | {"description":"Updated{unique}"}                                                                                                                        | description  | Updated{unique} |
      | DISABLE_ROLE        | roles              | resourceId    | {"name":"{unique}","description":"maker-checker"}                                                                                                              | POST   | disable  | {}                                                                                                                                                       | disabled     | true            |
      | UPDATE_HOLIDAY      | holidays           | resourceId    | {"name":"{unique}","fromDate":"1 March 2030","toDate":"2 March 2030","reschedulingType":1,"offices":[{"officeId":1}],"locale":"en","dateFormat":"d MMMM yyyy"} | PUT    |          | {"name":"Updated{unique}"}                                                                                                                               | name         | Updated{unique} |
      | ACTIVATE_HOLIDAY    | holidays           | resourceId    | {"name":"{unique}","fromDate":"1 March 2030","toDate":"2 March 2030","reschedulingType":1,"offices":[{"officeId":1}],"locale":"en","dateFormat":"d MMMM yyyy"} | POST   | activate | {}                                                                                                                                                       | status.value | Active          |
      | UPDATE_TAXCOMPONENT | taxes/component    | resourceId    | {"name":"{unique}","percentage":10,"startDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}                                                      | PUT    |          | {"name":"Updated{unique}"}                                                                                                                               | name         | Updated{unique} |
      | ACTIVATE_CLIENT     | clients            | resourceId    | {"officeId":1,"legalFormId":1,"firstname":"Maker","lastname":"{unique}","active":false,"locale":"en"}                                                          | POST   | activate | {"activationDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}                                                                             | status.value | Active          |
      | UPDATE_TELLER       | tellers            | resourceId    | {"officeId":1,"name":"{unique}","description":"maker-checker","startDate":"1 January 2025","status":300,"locale":"en","dateFormat":"d MMMM yyyy"}              | PUT    |          | {"officeId":1,"name":"Updated{unique}","description":"maker-checker","startDate":"1 January 2025","status":300,"locale":"en","dateFormat":"d MMMM yyyy"} | name         | Updated{unique} |

  @MakerCheckerCoverage
  Scenario Outline: With maker-checker enabled a <permission> deletion only happens once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin sends POST "<create path>" with command "" and body '<create body>' and remembers its <id field> as "target"
    When Admin creates user "maker" holding only the permissions "<permission>"
    When Admin creates user "checker" holding only the permissions "<permission>_CHECKER"
    Given Maker-checker approval is required for permission "<permission>"
    When "maker" submits DELETE "<create path>/{target}" with command "" and body '{}'
    Then The submitted command awaits approval
    Then "<create path>/{target}" can be read
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then "<create path>/{target}" cannot be read

    Examples:
      | permission       | create path        | id field      | create body                                                                                                                                       |
      | DELETE_CODE      | codes              | resourceId    | {"name":"{unique}"}                                                                                                                               |
      | DELETE_CODEVALUE | codes/1/codevalues | subResourceId | {"name":"{unique}"}                                                                                                                               |
      | DELETE_ROLE      | roles              | resourceId    | {"name":"{unique}","description":"maker-checker"}                                                                                                 |
      | DELETE_CLIENT    | clients            | resourceId    | {"officeId":1,"legalFormId":1,"firstname":"Maker","lastname":"{unique}","active":false,"locale":"en"}                                             |
      | DELETE_TELLER    | tellers            | resourceId    | {"officeId":1,"name":"{unique}","description":"maker-checker","startDate":"1 January 2025","status":300,"locale":"en","dateFormat":"d MMMM yyyy"} |

  @MakerCheckerCoverage
  Scenario Outline: With maker-checker enabled a client change by <permission> is only applied once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates user "maker" holding only the permissions "<permission>"
    When Admin creates user "checker" holding only the permissions "<permission>_CHECKER"
    Given Maker-checker approval is required for permission "<permission>"
    When "maker" submits <method> "<path>" with command "<command>" and body '<body>'
    Then The submitted command awaits approval
    Then Field "<field>" of "clients/{clientId}" is not "<value>"
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then Field "<field>" of "clients/{clientId}" is "<value>"

    Examples:
      | permission    | method | path               | command | body                                                | field    | value            |
      | UPDATE_CLIENT | PUT    | clients/{clientId} |         | {"firstname":"Maker","lastname":"Approved{unique}"} | lastname | Approved{unique} |

  @MakerCheckerCoverage
  Scenario Outline: With maker-checker enabled a submitted loan is changed by <permission> only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    When Admin creates user "maker" holding only the permissions "<permission>"
    When Admin creates user "checker" holding only the permissions "<permission>_CHECKER"
    Given Maker-checker approval is required for permission "<permission>"
    When "maker" submits POST "loans/{loanId}" with command "<command>" and body '<body>'
    Then The submitted command awaits approval
    Then Field "status.value" of "loans/{loanId}" is "Submitted and pending approval"
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then Field "status.value" of "loans/{loanId}" is "<status>"

    Examples:
      | permission    | command              | body                                                                          | status                 |
      | APPROVE_LOAN  | approve              | {"approvedOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}  | Approved               |
      | REJECT_LOAN   | reject               | {"rejectedOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}  | Rejected               |
      | WITHDRAW_LOAN | withdrawnByApplicant | {"withdrawnOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"} | Withdrawn by applicant |

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a submitted loan is deleted only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    When Admin creates user "maker" holding only the permissions "DELETE_LOAN"
    When Admin creates user "checker" holding only the permissions "DELETE_LOAN_CHECKER"
    Given Maker-checker approval is required for permission "DELETE_LOAN"
    When "maker" submits DELETE "loans/{loanId}" with command "" and body '{}'
    Then The submitted command awaits approval
    Then "loans/{loanId}" can be read
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then "loans/{loanId}" cannot be read

  @MakerCheckerCoverage
  Scenario Outline: With maker-checker enabled an approved loan is changed by <permission> only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    And Admin successfully approves the loan on "1 January 2025" with "1000" amount and expected disbursement date on "1 January 2025"
    When Admin creates user "maker" holding only the permissions "<permission>"
    When Admin creates user "checker" holding only the permissions "<permission>_CHECKER"
    Given Maker-checker approval is required for permission "<permission>"
    When "maker" submits POST "loans/{loanId}" with command "<command>" and body '<body>'
    Then The submitted command awaits approval
    Then Field "status.value" of "loans/{loanId}" is "Approved"
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then Field "status.value" of "loans/{loanId}" is "<status>"

    Examples:
      | permission        | command      | body                                                                                                          | status                         |
      | DISBURSE_LOAN     | disburse     | {"actualDisbursementDate":"1 January 2025","transactionAmount":1000,"locale":"en","dateFormat":"d MMMM yyyy"} | Active                         |
      | APPROVALUNDO_LOAN | undoapproval | {}                                                                                                            | Submitted and pending approval |

  @MakerCheckerCoverage
  Scenario Outline: With maker-checker enabled an active loan is changed by <permission> only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    And Admin successfully approves the loan on "1 January 2025" with "1000" amount and expected disbursement date on "1 January 2025"
    When Admin successfully disburse the loan on "1 January 2025" with "1000" EUR transaction amount
    When Admin sends POST "charges" with command "" and body '{"chargeAppliesTo":1,"chargeTimeType":2,"chargeCalculationType":1,"chargePaymentMode":0,"name":"{unique}","amount":10,"active":true,"penalty":false,"currencyCode":"EUR","locale":"en"}' and remembers the resource as "charge"
    When Admin creates user "maker" holding only the permissions "<permission>"
    When Admin creates user "checker" holding only the permissions "<permission>_CHECKER"
    Given Maker-checker approval is required for permission "<permission>"
    When "maker" submits POST "<path>" with command "<command>" and body '<body>'
    Then The submitted command awaits approval
    Then Field "<field>" of "loans/{loanId}" is not "<value>"
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then Field "<field>" of "loans/{loanId}" is "<value>"

    Examples:
      | permission         | path                        | command       | body                                                                                                  | field                     | value                |
      | REPAYMENT_LOAN     | loans/{loanId}/transactions | repayment     | {"transactionDate":"1 January 2025","transactionAmount":100,"locale":"en","dateFormat":"d MMMM yyyy"} | summary.totalRepayment    | 100                  |
      | WRITEOFF_LOAN      | loans/{loanId}/transactions | writeoff      | {"transactionDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}                         | status.value              | Closed (written off) |
      | DISBURSALUNDO_LOAN | loans/{loanId}              | undodisbursal | {}                                                                                                    | status.value              | Approved             |
      | CREATE_LOANCHARGE  | loans/{loanId}/charges      |               | {"chargeId":{charge},"amount":10,"dueDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"} | summary.feeChargesCharged | 10                   |

  @MakerCheckerCoverage
  Scenario Outline: With maker-checker enabled a submitted savings account is changed by <permission> only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 January 2025" submitted on date
    When Admin creates user "maker" holding only the permissions "<permission>"
    When Admin creates user "checker" holding only the permissions "<permission>_CHECKER"
    Given Maker-checker approval is required for permission "<permission>"
    When "maker" submits POST "savingsaccounts/{savingsId}" with command "<command>" and body '<body>'
    Then The submitted command awaits approval
    Then Field "status.value" of "savingsaccounts/{savingsId}" is "Submitted and pending approval"
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then Field "status.value" of "savingsaccounts/{savingsId}" is "<status>"

    Examples:
      | permission              | command              | body                                                                          | status                 |
      | APPROVE_SAVINGSACCOUNT  | approve              | {"approvedOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}  | Approved               |
      | REJECT_SAVINGSACCOUNT   | reject               | {"rejectedOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}  | Rejected               |
      | WITHDRAW_SAVINGSACCOUNT | withdrawnByApplicant | {"withdrawnOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"} | Withdrawn by applicant |

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a submitted savings account is deleted only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 January 2025" submitted on date
    When Admin creates user "maker" holding only the permissions "DELETE_SAVINGSACCOUNT"
    When Admin creates user "checker" holding only the permissions "DELETE_SAVINGSACCOUNT_CHECKER"
    Given Maker-checker approval is required for permission "DELETE_SAVINGSACCOUNT"
    When "maker" submits DELETE "savingsaccounts/{savingsId}" with command "" and body '{}'
    Then The submitted command awaits approval
    Then "savingsaccounts/{savingsId}" can be read
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then "savingsaccounts/{savingsId}" cannot be read

  @MakerCheckerCoverage
  Scenario Outline: With maker-checker enabled an approved savings account is changed by <permission> only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 January 2025" submitted on date
    And Approve EUR savings account on "1 January 2025" date
    When Admin creates user "maker" holding only the permissions "<permission>"
    When Admin creates user "checker" holding only the permissions "<permission>_CHECKER"
    Given Maker-checker approval is required for permission "<permission>"
    When "maker" submits POST "savingsaccounts/{savingsId}" with command "<command>" and body '<body>'
    Then The submitted command awaits approval
    Then Field "status.value" of "savingsaccounts/{savingsId}" is "Approved"
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then Field "status.value" of "savingsaccounts/{savingsId}" is "<status>"

    Examples:
      | permission                  | command      | body                                                                          | status                         |
      | ACTIVATE_SAVINGSACCOUNT     | activate     | {"activatedOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"} | Active                         |
      | APPROVALUNDO_SAVINGSACCOUNT | undoapproval | {}                                                                            | Submitted and pending approval |

  @MakerCheckerCoverage
  Scenario Outline: With maker-checker enabled an active savings account is changed by <permission> only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 January 2025" submitted on date
    And Approve EUR savings account on "1 January 2025" date
    And Activate EUR savings account on "1 January 2025" date
    When Admin sends POST "savingsaccounts/{savingsId}/transactions" with command "deposit" and body '{"transactionDate":"1 January 2025","transactionAmount":100,"paymentTypeId":2,"locale":"en","dateFormat":"d MMMM yyyy"}'
    When Admin creates user "maker" holding only the permissions "<permission>"
    When Admin creates user "checker" holding only the permissions "<permission>_CHECKER"
    Given Maker-checker approval is required for permission "<permission>"
    When "maker" submits POST "<path>" with command "<command>" and body '<body>'
    Then The submitted command awaits approval
    Then Field "<field>" of "savingsaccounts/{savingsId}" is not "<value>"
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then Field "<field>" of "savingsaccounts/{savingsId}" is "<value>"

    Examples:
      | permission                | path                                     | command    | body                                                                                                                   | field                  | value  |
      | DEPOSIT_SAVINGSACCOUNT    | savingsaccounts/{savingsId}/transactions | deposit    | {"transactionDate":"1 January 2025","transactionAmount":50,"paymentTypeId":2,"locale":"en","dateFormat":"d MMMM yyyy"} | summary.accountBalance | 150    |
      | WITHDRAWAL_SAVINGSACCOUNT | savingsaccounts/{savingsId}/transactions | withdrawal | {"transactionDate":"1 January 2025","transactionAmount":40,"paymentTypeId":2,"locale":"en","dateFormat":"d MMMM yyyy"} | summary.accountBalance | 60     |
      | CLOSE_SAVINGSACCOUNT      | savingsaccounts/{savingsId}              | close      | {"closedOnDate":"1 January 2025","withdrawBalance":true,"locale":"en","dateFormat":"d MMMM yyyy"}                      | status.value           | Closed |

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a rejected client change is never applied, and only a checker can reject it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates user "maker" holding only the permissions "UPDATE_CLIENT"
    When Admin creates user "checker" holding only the permissions "UPDATE_CLIENT_CHECKER"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    When "maker" submits PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Rejected{unique}"}'
    Then The submitted command awaits approval
    Then "maker" cannot reject the submitted command because it is not a checker
    When "checker" rejects the submitted command
    Then Field "lastname" of "clients/{clientId}" is not "Rejected{unique}"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a rejected loan approval leaves the loan pending
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    When Admin creates user "maker" holding only the permissions "APPROVE_LOAN"
    When Admin creates user "checker" holding only the permissions "APPROVE_LOAN_CHECKER"
    Given Maker-checker approval is required for permission "APPROVE_LOAN"
    When "maker" submits POST "loans/{loanId}" with command "approve" and body '{"approvedOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}'
    Then The submitted command awaits approval
    Then "maker" cannot reject the submitted command because it is not a checker
    When "checker" rejects the submitted command
    Then Field "status.value" of "loans/{loanId}" is "Submitted and pending approval"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a rejected savings withdrawal leaves the balance unchanged
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 January 2025" submitted on date
    And Approve EUR savings account on "1 January 2025" date
    And Activate EUR savings account on "1 January 2025" date
    When Admin sends POST "savingsaccounts/{savingsId}/transactions" with command "deposit" and body '{"transactionDate":"1 January 2025","transactionAmount":100,"paymentTypeId":2,"locale":"en","dateFormat":"d MMMM yyyy"}'
    When Admin creates user "maker" holding only the permissions "WITHDRAWAL_SAVINGSACCOUNT"
    When Admin creates user "checker" holding only the permissions "WITHDRAWAL_SAVINGSACCOUNT_CHECKER"
    Given Maker-checker approval is required for permission "WITHDRAWAL_SAVINGSACCOUNT"
    When "maker" submits POST "savingsaccounts/{savingsId}/transactions" with command "withdrawal" and body '{"transactionDate":"1 January 2025","transactionAmount":40,"paymentTypeId":2,"locale":"en","dateFormat":"d MMMM yyyy"}'
    Then The submitted command awaits approval
    Then "maker" cannot reject the submitted command because it is not a checker
    When "checker" rejects the submitted command
    Then Field "summary.accountBalance" of "savingsaccounts/{savingsId}" is "100"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled an account transfer from savings to a loan is posted only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 January 2025" submitted on date
    And Approve EUR savings account on "1 January 2025" date
    And Activate EUR savings account on "1 January 2025" date
    When Admin sends POST "savingsaccounts/{savingsId}/transactions" with command "deposit" and body '{"transactionDate":"1 January 2025","transactionAmount":100,"paymentTypeId":2,"locale":"en","dateFormat":"d MMMM yyyy"}'
    When Admin creates a new default Loan with date: "1 January 2025"
    And Admin successfully approves the loan on "1 January 2025" with "1000" amount and expected disbursement date on "1 January 2025"
    When Admin successfully disburse the loan on "1 January 2025" with "1000" EUR transaction amount
    When Admin creates user "maker" holding only the permissions "CREATE_ACCOUNTTRANSFER"
    When Admin creates user "checker" holding only the permissions "CREATE_ACCOUNTTRANSFER_CHECKER"
    Given Maker-checker approval is required for permission "CREATE_ACCOUNTTRANSFER"
    When "maker" submits POST "accounttransfers" with command "" and body '{"fromOfficeId":1,"fromClientId":{clientId},"fromAccountType":2,"fromAccountId":{savingsId},"toOfficeId":1,"toClientId":{clientId},"toAccountType":1,"toAccountId":{loanId},"transferDate":"1 January 2025","transferAmount":50,"transferDescription":"maker-checker","locale":"en","dateFormat":"d MMMM yyyy"}'
    Then The submitted command awaits approval
    Then Field "summary.accountBalance" of "savingsaccounts/{savingsId}" is "100"
    Then Field "summary.totalRepayment" of "loans/{loanId}" is not "50"
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then Field "summary.accountBalance" of "savingsaccounts/{savingsId}" is "50"
    Then Field "summary.totalRepayment" of "loans/{loanId}" is "50"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a rejected account transfer moves no money
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 January 2025" submitted on date
    And Approve EUR savings account on "1 January 2025" date
    And Activate EUR savings account on "1 January 2025" date
    When Admin sends POST "savingsaccounts/{savingsId}/transactions" with command "deposit" and body '{"transactionDate":"1 January 2025","transactionAmount":100,"paymentTypeId":2,"locale":"en","dateFormat":"d MMMM yyyy"}'
    When Admin creates a new default Loan with date: "1 January 2025"
    And Admin successfully approves the loan on "1 January 2025" with "1000" amount and expected disbursement date on "1 January 2025"
    When Admin successfully disburse the loan on "1 January 2025" with "1000" EUR transaction amount
    When Admin creates user "maker" holding only the permissions "CREATE_ACCOUNTTRANSFER"
    When Admin creates user "checker" holding only the permissions "CREATE_ACCOUNTTRANSFER_CHECKER"
    Given Maker-checker approval is required for permission "CREATE_ACCOUNTTRANSFER"
    When "maker" submits POST "accounttransfers" with command "" and body '{"fromOfficeId":1,"fromClientId":{clientId},"fromAccountType":2,"fromAccountId":{savingsId},"toOfficeId":1,"toClientId":{clientId},"toAccountType":1,"toAccountId":{loanId},"transferDate":"1 January 2025","transferAmount":50,"transferDescription":"maker-checker","locale":"en","dateFormat":"d MMMM yyyy"}'
    Then The submitted command awaits approval
    Then "maker" cannot reject the submitted command because it is not a checker
    When "checker" rejects the submitted command
    Then Field "summary.accountBalance" of "savingsaccounts/{savingsId}" is "100"
    Then Field "summary.totalRepayment" of "loans/{loanId}" is not "50"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a manual journal entry is posted only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin sends POST "glaccounts" with command "" and body '{"name":"{unique} debit","glCode":"{unique}D","manualEntriesAllowed":true,"type":1,"usage":1}' and remembers the resource as "debit"
    When Admin sends POST "glaccounts" with command "" and body '{"name":"{unique} credit","glCode":"{unique}C","manualEntriesAllowed":true,"type":1,"usage":1}' and remembers the resource as "credit"
    When Admin creates user "maker" holding only the permissions "CREATE_JOURNALENTRY"
    When Admin creates user "checker" holding only the permissions "CREATE_JOURNALENTRY_CHECKER"
    Given Maker-checker approval is required for permission "CREATE_JOURNALENTRY"
    When "maker" submits POST "journalentries" with command "" and body '{"officeId":1,"transactionDate":"1 January 2025","currencyCode":"EUR","debits":[{"glAccountId":{debit},"amount":10}],"credits":[{"glAccountId":{credit},"amount":10}],"locale":"en","dateFormat":"d MMMM yyyy"}'
    Then The submitted command awaits approval
    Then Field "totalFilteredRecords" of "journalentries?glAccountId={debit}" is "0"
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then Field "totalFilteredRecords" of "journalentries?glAccountId={debit}" is "1"
    Then Field "pageItems.0.amount" of "journalentries?glAccountId={debit}" is "10"
    Then Field "totalFilteredRecords" of "journalentries?glAccountId={credit}" is "1"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a rejected manual journal entry is never posted
    When Admin sets the business date to "1 January 2025"
    When Admin sends POST "glaccounts" with command "" and body '{"name":"{unique} debit","glCode":"{unique}D","manualEntriesAllowed":true,"type":1,"usage":1}' and remembers the resource as "debit"
    When Admin sends POST "glaccounts" with command "" and body '{"name":"{unique} credit","glCode":"{unique}C","manualEntriesAllowed":true,"type":1,"usage":1}' and remembers the resource as "credit"
    When Admin creates user "maker" holding only the permissions "CREATE_JOURNALENTRY"
    When Admin creates user "checker" holding only the permissions "CREATE_JOURNALENTRY_CHECKER"
    Given Maker-checker approval is required for permission "CREATE_JOURNALENTRY"
    When "maker" submits POST "journalentries" with command "" and body '{"officeId":1,"transactionDate":"1 January 2025","currencyCode":"EUR","debits":[{"glAccountId":{debit},"amount":10}],"credits":[{"glAccountId":{credit},"amount":10}],"locale":"en","dateFormat":"d MMMM yyyy"}'
    Then The submitted command awaits approval
    Then "maker" cannot reject the submitted command because it is not a checker
    When "checker" rejects the submitted command
    Then Field "totalFilteredRecords" of "journalentries?glAccountId={debit}" is "0"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a loan charge is waived only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    And Admin successfully approves the loan on "1 January 2025" with "1000" amount and expected disbursement date on "1 January 2025"
    When Admin successfully disburse the loan on "1 January 2025" with "1000" EUR transaction amount
    When Admin sends POST "charges" with command "" and body '{"chargeAppliesTo":1,"chargeTimeType":2,"chargeCalculationType":1,"chargePaymentMode":0,"name":"{unique}","amount":10,"active":true,"penalty":false,"currencyCode":"EUR","locale":"en"}' and remembers the resource as "charge"
    When Admin sends POST "loans/{loanId}/charges" with command "" and body '{"chargeId":{charge},"amount":10,"dueDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}' and remembers the resource as "loanCharge"
    When Admin creates user "maker" holding only the permissions "WAIVE_LOANCHARGE"
    When Admin creates user "checker" holding only the permissions "WAIVE_LOANCHARGE_CHECKER"
    Given Maker-checker approval is required for permission "WAIVE_LOANCHARGE"
    When "maker" submits POST "loans/{loanId}/charges/{loanCharge}" with command "waive" and body '{}'
    Then The submitted command awaits approval
    Then Field "summary.feeChargesWaived" of "loans/{loanId}" is not "10"
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then Field "summary.feeChargesWaived" of "loans/{loanId}" is "10"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a loan charge is deleted only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    When Admin sends POST "charges" with command "" and body '{"chargeAppliesTo":1,"chargeTimeType":2,"chargeCalculationType":1,"chargePaymentMode":0,"name":"{unique}","amount":10,"active":true,"penalty":false,"currencyCode":"EUR","locale":"en"}' and remembers the resource as "charge"
    When Admin sends POST "loans/{loanId}/charges" with command "" and body '{"chargeId":{charge},"amount":10,"dueDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}' and remembers the resource as "loanCharge"
    When Admin creates user "maker" holding only the permissions "DELETE_LOANCHARGE"
    When Admin creates user "checker" holding only the permissions "DELETE_LOANCHARGE_CHECKER"
    Given Maker-checker approval is required for permission "DELETE_LOANCHARGE"
    When "maker" submits DELETE "loans/{loanId}/charges/{loanCharge}" with command "" and body '{}'
    Then The submitted command awaits approval
    Then "loans/{loanId}/charges/{loanCharge}" can be read
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then "loans/{loanId}/charges/{loanCharge}" cannot be read

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a loan guarantor is added only once a checker approves it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    When Admin creates user "maker" holding only the permissions "CREATE_GUARANTOR"
    When Admin creates user "checker" holding only the permissions "CREATE_GUARANTOR_CHECKER"
    Given Maker-checker approval is required for permission "CREATE_GUARANTOR"
    When "maker" submits POST "loans/{loanId}/guarantors" with command "" and body '{"guarantorTypeId":3,"firstname":"Maker","lastname":"{unique}"}'
    Then The submitted command awaits approval
    Then "maker" cannot approve the submitted command because it is not a checker
    When "checker" approves the submitted command
    Then The entity whose resourceId the approval returned can be read at "loans/{loanId}/guarantors"

# --- Role rules of maker-checker, shown on a client update ---

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a user without the permission cannot submit the request at all
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates user "reader" holding only the permissions "READ_CLIENT"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    Then "reader" cannot submit PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Refused{unique}"}', with the message "UPDATE_CLIENT"
    Then Field "lastname" of "clients/{clientId}" is not "Refused{unique}"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled only the checker permission of the same action lets a user approve
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates user "maker" holding only the permissions "UPDATE_CLIENT"
    When Admin creates user "reader" holding only the permissions "READ_CLIENT"
    When Admin creates user "checker of another action" holding only the permissions "DELETE_CLIENT_CHECKER, ACTIVATE_CLIENT_CHECKER"
    When Admin creates user "checker" holding only the permissions "UPDATE_CLIENT_CHECKER"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    When "maker" submits PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Approved{unique}"}'
    Then The submitted command awaits approval
    Then "reader" cannot approve the submitted command because it is not a checker
    Then "checker of another action" cannot approve the submitted command because it is not a checker
    Then "checker of another action" cannot reject the submitted command because it is not a checker
    Then Field "lastname" of "clients/{clientId}" is not "Approved{unique}"
    When "checker" approves the submitted command
    Then Field "lastname" of "clients/{clientId}" is "Approved{unique}"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a user holding both the maker and the checker permission cannot approve its own request
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates user "maker and checker" holding only the permissions "UPDATE_CLIENT, UPDATE_CLIENT_CHECKER"
    When Admin creates user "checker" holding only the permissions "UPDATE_CLIENT_CHECKER"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    When "maker and checker" submits PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Approved{unique}"}'
    Then The submitted command awaits approval
    Then "maker and checker" cannot approve its own submitted command
    Then Field "lastname" of "clients/{clientId}" is not "Approved{unique}"
    When "checker" approves the submitted command
    Then Field "lastname" of "clients/{clientId}" is "Approved{unique}"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a checker super user approves a request without the action's checker permission
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates user "maker" holding only the permissions "UPDATE_CLIENT"
    When Admin creates user "checker super user" holding only the permissions "CHECKER_SUPER_USER"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    When "maker" submits PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Approved{unique}"}'
    Then The submitted command awaits approval
    When "checker super user" approves the submitted command
    Then Field "lastname" of "clients/{clientId}" is "Approved{unique}"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled the maker cannot queue the same request twice
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates user "maker" holding only the permissions "UPDATE_CLIENT"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    When "maker" submits PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Approved{unique}"}'
    Then The submitted command awaits approval
    Then "maker" cannot resubmit the submitted request, with the message "already pending checker approval"
    Then The submitted command awaits approval

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a user holding only the checker permission approves a waiting request by sending it, but cannot start one
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates user "maker" holding only the permissions "UPDATE_CLIENT"
    When Admin creates user "checker" holding only the permissions "UPDATE_CLIENT_CHECKER"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    Then "checker" cannot submit PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Approved{unique}"}', with the message "checker-only permission"
    When "maker" submits PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Approved{unique}"}'
    Then The submitted command awaits approval
    When "checker" resubmits the submitted request
    Then The submitted command is processed
    Then Field "lastname" of "clients/{clientId}" is "Approved{unique}"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a checked request cannot be checked again
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates user "maker" holding only the permissions "UPDATE_CLIENT"
    When Admin creates user "checker" holding only the permissions "UPDATE_CLIENT_CHECKER"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    When "maker" submits PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Rejected{unique}"}'
    When "checker" rejects the submitted command
    Then "checker" cannot approve the submitted command, with the message "is Not Awaiting Approval"
    Then "checker" cannot reject the submitted command, with the message "is Not Awaiting Approval"
    Then Field "lastname" of "clients/{clientId}" is not "Rejected{unique}"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled only a checker can delete a waiting request
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates user "maker" holding only the permissions "UPDATE_CLIENT"
    When Admin creates user "checker" holding only the permissions "UPDATE_CLIENT_CHECKER"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    When "maker" submits PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Deleted{unique}"}'
    Then The submitted command awaits approval
    Then "maker" cannot delete the submitted command because it is not a checker
    When "checker" deletes the submitted command
    Then The submitted command no longer exists
    Then Field "lastname" of "clients/{clientId}" is not "Deleted{unique}"

# --- Office hierarchy: a checker only checks requests made in its own office or an office below it ---

  @MakerCheckerCoverage
  Scenario Outline: With maker-checker enabled a <permission> request of a branch is checked only from that branch or above it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a new office
    When Admin remembers the last created office as "branch"
    When Admin creates a client with random data in the last created office
    When Admin creates a new default Loan with date: "1 January 2025"
    And Admin successfully approves the loan on "1 January 2025" with "1000" amount and expected disbursement date on "1 January 2025"
    When Admin successfully disburse the loan on "1 January 2025" with "1000" EUR transaction amount
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 January 2025" submitted on date
    And Approve EUR savings account on "1 January 2025" date
    And Activate EUR savings account on "1 January 2025" date
    When Admin sends POST "savingsaccounts/{savingsId}/transactions" with command "deposit" and body '{"transactionDate":"1 January 2025","transactionAmount":100,"paymentTypeId":2,"locale":"en","dateFormat":"d MMMM yyyy"}'
    When Admin sends POST "glaccounts" with command "" and body '{"name":"{unique} debit","glCode":"{unique}D","manualEntriesAllowed":true,"type":1,"usage":1}' and remembers the resource as "debit"
    When Admin sends POST "glaccounts" with command "" and body '{"name":"{unique} credit","glCode":"{unique}C","manualEntriesAllowed":true,"type":1,"usage":1}' and remembers the resource as "credit"
    When Admin creates a new office
    When Admin remembers the last created office as "sibling branch"
    When Admin creates user "maker" in office "branch" holding only the permissions "<permission>"
    When Admin creates user "checker of the sibling branch" in office "sibling branch" holding only the permissions "<permission>_CHECKER"
    When Admin creates user "checker of the branch" in office "branch" holding only the permissions "<permission>_CHECKER"
    Given Maker-checker approval is required for permission "<permission>"
    When "maker" submits <method> "<path>" with command "<command>" and body '<body>'
    Then The submitted command awaits approval
    Then The maker-checker list of "checker of the branch" contains the submitted command
    Then The maker-checker list of "checker of the sibling branch" does not contain the submitted command
    Then "checker of the sibling branch" cannot approve the submitted command because the maker's office is outside its own
    Then "checker of the sibling branch" cannot reject the submitted command because the maker's office is outside its own
    Then "checker of the sibling branch" cannot delete the submitted command because the maker's office is outside its own
    Then Field "<field>" of "<read path>" is not "<value>"
    When "checker of the branch" approves the submitted command
    Then Field "<field>" of "<read path>" is "<value>"

    Examples:
      | permission             | method | path                                     | command   | body                                                                                                                                                                                                                                                                                                                          | read path                          | field                  | value            |
      | UPDATE_CLIENT          | PUT    | clients/{clientId}                       |           | {"firstname":"Maker","lastname":"Approved{unique}"}                                                                                                                                                                                                                                                                           | clients/{clientId}                 | lastname               | Approved{unique} |
      | REPAYMENT_LOAN         | POST   | loans/{loanId}/transactions              | repayment | {"transactionDate":"1 January 2025","transactionAmount":100,"locale":"en","dateFormat":"d MMMM yyyy"}                                                                                                                                                                                                                         | loans/{loanId}                     | summary.totalRepayment | 100              |
      | DEPOSIT_SAVINGSACCOUNT | POST   | savingsaccounts/{savingsId}/transactions | deposit   | {"transactionDate":"1 January 2025","transactionAmount":50,"paymentTypeId":2,"locale":"en","dateFormat":"d MMMM yyyy"}                                                                                                                                                                                                        | savingsaccounts/{savingsId}        | summary.accountBalance | 150              |
      | CREATE_ACCOUNTTRANSFER | POST   | accounttransfers                         |           | {"fromOfficeId":{branch},"fromClientId":{clientId},"fromAccountType":2,"fromAccountId":{savingsId},"toOfficeId":{branch},"toClientId":{clientId},"toAccountType":1,"toAccountId":{loanId},"transferDate":"1 January 2025","transferAmount":50,"transferDescription":"maker-checker","locale":"en","dateFormat":"d MMMM yyyy"} | loans/{loanId}                     | summary.totalRepayment | 50               |
      | CREATE_JOURNALENTRY    | POST   | journalentries                           |           | {"officeId":{branch},"transactionDate":"1 January 2025","currencyCode":"EUR","debits":[{"glAccountId":{debit},"amount":10}],"credits":[{"glAccountId":{credit},"amount":10}],"locale":"en","dateFormat":"d MMMM yyyy"}                                                                                                        | journalentries?glAccountId={debit} | totalFilteredRecords   | 1                |

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a checker of the head office approves a request of a branch
    When Admin sets the business date to "1 January 2025"
    When Admin creates a new office
    When Admin remembers the last created office as "branch"
    When Admin creates a client with random data in the last created office
    When Admin creates user "maker" in office "branch" holding only the permissions "UPDATE_CLIENT"
    When Admin creates user "checker of the head office" holding only the permissions "UPDATE_CLIENT_CHECKER"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    When "maker" submits PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Approved{unique}"}'
    Then The submitted command awaits approval
    Then The maker-checker list of "checker of the head office" contains the submitted command
    When "checker of the head office" approves the submitted command
    Then Field "lastname" of "clients/{clientId}" is "Approved{unique}"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a checker of a branch cannot check a request made in the head office
    When Admin sets the business date to "1 January 2025"
    When Admin creates a new office
    When Admin remembers the last created office as "branch"
    When Admin creates a client with random data in the last created office
    When Admin creates user "maker of the head office" holding only the permissions "UPDATE_CLIENT"
    When Admin creates user "checker of the branch" in office "branch" holding only the permissions "UPDATE_CLIENT_CHECKER"
    When Admin creates user "checker of the head office" holding only the permissions "UPDATE_CLIENT_CHECKER"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    When "maker of the head office" submits PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Approved{unique}"}'
    Then The submitted command awaits approval
    Then The maker-checker list of "checker of the branch" does not contain the submitted command
    Then "checker of the branch" cannot approve the submitted command because the maker's office is outside its own
    Then "checker of the branch" cannot reject the submitted command because the maker's office is outside its own
    Then Field "lastname" of "clients/{clientId}" is not "Approved{unique}"
    When "checker of the head office" approves the submitted command
    Then Field "lastname" of "clients/{clientId}" is "Approved{unique}"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a checker-only user of a sibling branch cannot approve a request by sending it again
    When Admin sets the business date to "1 January 2025"
    When Admin creates a new office
    When Admin remembers the last created office as "branch"
    When Admin creates a client with random data in the last created office
    When Admin creates a new office
    When Admin remembers the last created office as "sibling branch"
    When Admin creates user "maker" in office "branch" holding only the permissions "UPDATE_CLIENT"
    When Admin creates user "checker of the sibling branch" in office "sibling branch" holding only the permissions "UPDATE_CLIENT_CHECKER"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    When "maker" submits PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Approved{unique}"}'
    Then The submitted command awaits approval
    Then "checker of the sibling branch" cannot resubmit the submitted request, with the message "doesn't have enough permissions"
    Then The submitted command awaits approval
    Then Field "lastname" of "clients/{clientId}" is not "Approved{unique}"

  @MakerCheckerCoverage
  Scenario: With maker-checker enabled a maker of a sibling branch cannot queue a change to a client of another branch
    When Admin sets the business date to "1 January 2025"
    When Admin creates a new office
    When Admin creates a client with random data in the last created office
    When Admin creates a new office
    When Admin remembers the last created office as "sibling branch"
    When Admin creates user "maker of the sibling branch" in office "sibling branch" holding only the permissions "UPDATE_CLIENT"
    Given Maker-checker approval is required for permission "UPDATE_CLIENT"
    Then "maker of the sibling branch" cannot submit PUT "clients/{clientId}" with command "" and body '{"firstname":"Maker","lastname":"Refused{unique}"}', with the message "doesn't have enough permissions"
    Then Field "lastname" of "clients/{clientId}" is not "Refused{unique}"
