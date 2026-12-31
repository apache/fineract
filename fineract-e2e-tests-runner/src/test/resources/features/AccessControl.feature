@AccessControlFeature
Feature: Access control

# Every user holds only the permissions that a scenario names. Nothing is under maker-checker, so a request that a user
# may send is applied at once, and one that it may not send is refused before it changes anything.

  @AccessControlCoverage
  Scenario Outline: Reading <path> needs <permission>, and another read permission does not give it
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    And Admin creates a EUR savings product
    And Client creates a new EUR savings account with "1 January 2025" submitted on date
    When Admin creates user "reader" holding only the permissions "<permission>"
    When Admin creates user "reader of something else" holding only the permissions "READ_HOLIDAY"
    Then "reader" can read "<path>"
    Then "reader of something else" cannot read "<path>", with the message "User has no authority to READ <resources>"

    Examples:
      | permission          | path                        | resources       |
      | READ_CLIENT         | clients/{clientId}          | clients         |
      | READ_LOAN           | loans/{loanId}              | loans           |
      | READ_SAVINGSACCOUNT | savingsaccounts/{savingsId} | savingsaccounts |
      | READ_USER           | users                       | users           |
      | READ_ROLE           | roles                       | roles           |
      | READ_PERMISSION     | permissions                 | permissions     |
      | READ_CONFIGURATION  | configurations              | configurations  |
      | READ_AUDIT          | audits?paged=true&limit=1   | audits          |
      | READ_JOURNALENTRY   | journalentries?limit=1      | journalentrys   |
      | READ_FUND           | funds                       | funds           |
      | READ_CODE           | codes                       | codes           |

  @AccessControlCoverage
  Scenario: A user holding ALL_FUNCTIONS_READ reads everything but cannot change anything
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    When Admin creates user "auditor" holding only the permissions "ALL_FUNCTIONS_READ"
    Then "auditor" can read "clients/{clientId}"
    Then "auditor" can read "loans/{loanId}"
    Then "auditor" can read "users"
    Then "auditor" can read "configurations"
    Then "auditor" cannot send PUT "clients/{clientId}" with command "" and body '{"firstname":"Access","lastname":"Changed{unique}"}', with status 403 and the message "UPDATE_CLIENT"
    Then "auditor" cannot send POST "loans/{loanId}" with command "approve" and body '{"approvedOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}', with status 403 and the message "APPROVE_LOAN"
    Then "auditor" cannot send POST "users" with command "" and body '{"username":"{unique}"}', with status 403 and the message "CREATE_USER"
    Then "auditor" cannot send PUT "permissions" with command "" and body '{"permissions":{"CREATE_FUND":true}}', with status 403 and the message "UPDATE_PERMISSION"
    Then "auditor" cannot send PUT "configurations/name/maker-checker" with command "" and body '{"enabled":false}', with status 403 and the message "UPDATE_CONFIGURATION"
# The resource lets a reader of everything through its own create check, so the command's own permission refuses it
    Then "auditor" cannot send POST "delinquency/ranges" with command "" and body '{"classification":"{unique}","minimumAgeDays":1,"maximumAgeDays":3,"locale":"en"}', with status 403 and the message "CREATE_DELINQUENCY_RANGE"
    Then Field "lastname" of "clients/{clientId}" is not "Changed{unique}"
    Then Field "status.value" of "loans/{loanId}" is "Submitted and pending approval"

  @AccessControlCoverage
  Scenario Outline: Only a holder of <permission> can change a submitted loan with it; reading the loan is not enough
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    When Admin creates user "reader" holding only the permissions "READ_CLIENT, READ_LOAN"
    When Admin creates user "holder" holding only the permissions "<permission>"
    Then "reader" cannot send POST "loans/{loanId}" with command "<command>" and body '<body>', with status 403 and the message "<permission>"
    Then Field "status.value" of "loans/{loanId}" is "Submitted and pending approval"
    When "holder" sends POST "loans/{loanId}" with command "<command>" and body '<body>'
    Then Field "status.value" of "loans/{loanId}" is "<status>"

    Examples:
      | permission   | command | body                                                                         | status   |
      | APPROVE_LOAN | approve | {"approvedOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"} | Approved |
      | REJECT_LOAN  | reject  | {"rejectedOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"} | Rejected |

  @AccessControlCoverage
  Scenario: Only a holder of DISBURSE_LOAN can disburse an approved loan
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates a new default Loan with date: "1 January 2025"
    And Admin successfully approves the loan on "1 January 2025" with "1000" amount and expected disbursement date on "1 January 2025"
    When Admin creates user "approver" holding only the permissions "READ_LOAN, APPROVE_LOAN"
    When Admin creates user "disburser" holding only the permissions "DISBURSE_LOAN"
    Then "approver" cannot send POST "loans/{loanId}" with command "disburse" and body '{"actualDisbursementDate":"1 January 2025","transactionAmount":1000,"locale":"en","dateFormat":"d MMMM yyyy"}', with status 403 and the message "DISBURSE_LOAN"
    Then Field "status.value" of "loans/{loanId}" is "Approved"
    When "disburser" sends POST "loans/{loanId}" with command "disburse" and body '{"actualDisbursementDate":"1 January 2025","transactionAmount":1000,"locale":"en","dateFormat":"d MMMM yyyy"}'
    Then Field "status.value" of "loans/{loanId}" is "Active"

  @AccessControlCoverage
  Scenario Outline: Only a holder of <permission> can move money with it; reading the accounts is not enough
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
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
    When Admin creates user "reader" holding only the permissions "READ_CLIENT, READ_LOAN, READ_SAVINGSACCOUNT, READ_JOURNALENTRY"
    When Admin creates user "holder" holding only the permissions "<permission>"
    Then "reader" cannot send <method> "<path>" with command "<command>" and body '<body>', with status 403 and the message "<permission>"
    Then Field "<field>" of "<read path>" is not "<value>"
    When "holder" sends <method> "<path>" with command "<command>" and body '<body>'
    Then Field "<field>" of "<read path>" is "<value>"

    Examples:
      | permission                | method | path                                     | command    | body                                                                                                                                                                                                                                                                                                             | read path                          | field                  | value           |
      | UPDATE_CLIENT             | PUT    | clients/{clientId}                       |            | {"firstname":"Access","lastname":"Changed{unique}"}                                                                                                                                                                                                                                                               | clients/{clientId}                 | lastname               | Changed{unique} |
      | REPAYMENT_LOAN            | POST   | loans/{loanId}/transactions              | repayment  | {"transactionDate":"1 January 2025","transactionAmount":100,"locale":"en","dateFormat":"d MMMM yyyy"}                                                                                                                                                                                                            | loans/{loanId}                     | summary.totalRepayment | 100             |
      | DEPOSIT_SAVINGSACCOUNT    | POST   | savingsaccounts/{savingsId}/transactions | deposit    | {"transactionDate":"1 January 2025","transactionAmount":50,"paymentTypeId":2,"locale":"en","dateFormat":"d MMMM yyyy"}                                                                                                                                                                                           | savingsaccounts/{savingsId}        | summary.accountBalance | 150             |
      | WITHDRAWAL_SAVINGSACCOUNT | POST   | savingsaccounts/{savingsId}/transactions | withdrawal | {"transactionDate":"1 January 2025","transactionAmount":40,"paymentTypeId":2,"locale":"en","dateFormat":"d MMMM yyyy"}                                                                                                                                                                                           | savingsaccounts/{savingsId}        | summary.accountBalance | 60              |
      | CREATE_ACCOUNTTRANSFER    | POST   | accounttransfers                         |            | {"fromOfficeId":1,"fromClientId":{clientId},"fromAccountType":2,"fromAccountId":{savingsId},"toOfficeId":1,"toClientId":{clientId},"toAccountType":1,"toAccountId":{loanId},"transferDate":"1 January 2025","transferAmount":50,"transferDescription":"access control","locale":"en","dateFormat":"d MMMM yyyy"} | loans/{loanId}                     | summary.totalRepayment | 50              |
      | CREATE_JOURNALENTRY       | POST   | journalentries                           |            | {"officeId":1,"transactionDate":"1 January 2025","currencyCode":"EUR","debits":[{"glAccountId":{debit},"amount":10}],"credits":[{"glAccountId":{credit},"amount":10}],"locale":"en","dateFormat":"d MMMM yyyy"}                                                                                                  | journalentries?glAccountId={debit} | totalFilteredRecords   | 1               |

  @AccessControlCoverage
  Scenario: A user reads the clients of its own office and of the offices below it, but not those of another branch
    When Admin sets the business date to "1 January 2025"
    When Admin creates a new office
    When Admin remembers the last created office as "branch"
    When Admin creates a client with random data in the last created office
    When Admin creates a new office
    When Admin remembers the last created office as "sibling branch"
    When Admin creates user "clerk of the branch" in office "branch" holding only the permissions "READ_CLIENT"
    When Admin creates user "clerk of the sibling branch" in office "sibling branch" holding only the permissions "READ_CLIENT"
    When Admin creates user "clerk of the head office" holding only the permissions "READ_CLIENT"
    Then "clerk of the branch" can read "clients/{clientId}"
    Then "clerk of the head office" can read "clients/{clientId}"
    Then "clerk of the sibling branch" cannot find "clients/{clientId}"

# --- User administration ---

  @AccessControlCoverage
  Scenario: A user without UPDATE_USER reads its own details and changes its own password, but nothing else
    When Admin creates user "clerk" holding only the permissions "READ_CLIENT"
    When Admin remembers the id of user "clerk" as "clerk"
    Then "clerk" can read "users/{clerk}"
    Then "clerk" cannot read "users", with the message "User has no authority to READ users"
    Then "clerk" cannot send PUT "users/{clerk}" with command "" and body '{"firstname":"Renamed{unique}"}', with status 400 and the message "not.enough.permission.to.update.fields"
    Then Field "firstname" of "users/{clerk}" is not "Renamed{unique}"
    When "clerk" sends PUT "users/{clerk}" with command "" and body '{"password":"1234567890Bb!","repeatPassword":"1234567890Bb!"}'

  @AccessControlCoverage
  Scenario: A holder of UPDATE_USER cannot give itself another role or move itself to another office
    When Admin creates a new office
    When Admin remembers the last created office as "branch"
    When Admin creates user "user manager" holding only the permissions "UPDATE_USER, READ_USER"
    When Admin remembers the id of user "user manager" as "manager"
    When Admin creates user "loan officer" holding only the permissions "CREATE_LOAN"
    When Admin remembers the role of user "loan officer" as "loanOfficerRole"
    Then "user manager" cannot send PUT "users/{manager}" with command "" and body '{"roles":[{loanOfficerRole}]}', with status 403 and the message "change their own roles or office"
    Then "user manager" cannot send PUT "users/{manager}" with command "" and body '{"officeId":{branch}}', with status 403 and the message "change their own roles or office"
    Then Field "officeId" of "users/{manager}" is "1"
    Then Field "selectedRoles.0.id" of "users/{manager}" is not "{loanOfficerRole}"

  @AccessControlCoverage
  Scenario: A holder of UPDATE_USER changes the sign-in details only of users whose permissions it holds
    When Admin creates user "user manager" holding only the permissions "UPDATE_USER, READ_CLIENT"
    When Admin creates user "loan officer" holding only the permissions "CREATE_LOAN"
    When Admin remembers the id of user "loan officer" as "loanOfficer"
    When Admin creates user "client reader" holding only the permissions "READ_CLIENT"
    When Admin remembers the id of user "client reader" as "clientReader"
    Then "user manager" cannot send PUT "users/{loanOfficer}" with command "" and body '{"password":"1234567890Bb!","repeatPassword":"1234567890Bb!"}', with status 403 and the message "change the sign-in details"
    Then "user manager" cannot send PUT "users/{loanOfficer}" with command "" and body '{"email":"changed{unique}@example.com"}', with status 403 and the message "change the sign-in details"
    Then Field "email" of "users/{loanOfficer}" is not "changed{unique}@example.com"
# --- Other details of the same user are not sign-in details ---
    When "user manager" sends PUT "users/{loanOfficer}" with command "" and body '{"firstname":"Renamed{unique}"}'
    Then Field "firstname" of "users/{loanOfficer}" is "Renamed{unique}"
# --- A user whose permissions the manager holds can be given a new password ---
    When "user manager" sends PUT "users/{clientReader}" with command "" and body '{"password":"1234567890Bb!","repeatPassword":"1234567890Bb!"}'

  @AccessControlCoverage
  Scenario: Only a holder of ALL_FUNCTIONS can change or delete a user who holds ALL_FUNCTIONS
    When Admin creates user "super user" holding only the permissions "ALL_FUNCTIONS"
    When Admin remembers the id of user "super user" as "superUser"
    When Admin creates user "user manager" holding only the permissions "UPDATE_USER, DELETE_USER"
    Then "user manager" cannot send PUT "users/{superUser}" with command "" and body '{"firstname":"Renamed{unique}"}', with status 403 and the message "modify a user that holds ALL_FUNCTIONS"
    Then "user manager" cannot send DELETE "users/{superUser}" with command "" and body '{}', with status 403 and the message "modify a user that holds ALL_FUNCTIONS"
    Then "users/{superUser}" can be read
    Then Field "firstname" of "users/{superUser}" is not "Renamed{unique}"

# --- Roles, permissions and the maker-checker settings ---

  @AccessControlCoverage
  Scenario: Changing a role needs UPDATE_ROLE, but changing its permissions needs PERMISSIONS_ROLE
    When Admin creates user "role editor" holding only the permissions "UPDATE_ROLE, READ_ROLE, CREATE_LOAN"
    When Admin creates user "loan officer" holding only the permissions "CREATE_LOAN"
    When Admin remembers the role of user "loan officer" as "loanOfficerRole"
    Then "role editor" cannot send PUT "roles/{loanOfficerRole}/permissions" with command "" and body '{"permissions":{"CREATE_LOAN":false}}', with status 403 and the message "PERMISSIONS_ROLE"
    When "role editor" sends PUT "roles/{loanOfficerRole}" with command "" and body '{"description":"Renamed{unique}"}'
    Then Field "description" of "roles/{loanOfficerRole}" is "Renamed{unique}"

  @AccessControlCoverage
  Scenario: Turning maker-checker on or off needs UPDATE_PERMISSION and UPDATE_CONFIGURATION, which an administrator of users and roles does not hold
    When Admin creates user "administrator" holding only the permissions "CREATE_USER, UPDATE_USER, CREATE_ROLE, UPDATE_ROLE, PERMISSIONS_ROLE, READ_PERMISSION, READ_CONFIGURATION"
    Then "administrator" cannot send PUT "permissions" with command "" and body '{"permissions":{"CREATE_FUND":true}}', with status 403 and the message "UPDATE_PERMISSION"
    Then "administrator" cannot send PUT "configurations/name/maker-checker" with command "" and body '{"enabled":false}', with status 403 and the message "UPDATE_CONFIGURATION"
    Then Field "enabled" of "configurations/name/maker-checker" is "false"

# --- Endpoints of the command framework, which are authorized by request matchers before the resource runs ---

  @AccessControlCoverage
  Scenario: Payment types are created, read, changed and deleted only by holders of the matching permission
    When Admin creates user "creator" holding only the permissions "CREATE_PAYMENTTYPE"
    When Admin creates user "reader" holding only the permissions "READ_PAYMENTTYPE"
    When Admin creates user "updater" holding only the permissions "UPDATE_PAYMENTTYPE"
    When Admin creates user "deleter" holding only the permissions "DELETE_PAYMENTTYPE"
    Then "reader" is forbidden to send POST "paymenttypes" with command "" and body '{"name":"{unique}","description":"access control","isCashPayment":false,"position":1}'
    When "creator" sends POST "paymenttypes" with command "" and body '{"name":"{unique}","description":"access control","isCashPayment":false,"position":1}' and remembers the resource as "paymentType"
    Then "creator" is forbidden to read "paymenttypes/{paymentType}"
    Then "reader" can read "paymenttypes/{paymentType}"
    Then "creator" is forbidden to send PUT "paymenttypes/{paymentType}" with command "" and body '{"name":"Renamed{unique}"}'
    Then "deleter" is forbidden to send PUT "paymenttypes/{paymentType}" with command "" and body '{"name":"Renamed{unique}"}'
    When "updater" sends PUT "paymenttypes/{paymentType}" with command "" and body '{"name":"Renamed{unique}"}'
    Then Field "name" of "paymenttypes/{paymentType}" is "Renamed{unique}"
    Then "updater" is forbidden to send DELETE "paymenttypes/{paymentType}" with command "" and body '{}'
    Then "paymenttypes/{paymentType}" can be read
    When "deleter" sends DELETE "paymenttypes/{paymentType}" with command "" and body '{}'
    Then "paymenttypes/{paymentType}" cannot be read

  @AccessControlCoverage
  Scenario: Staff are created, read and changed only by holders of the matching permission
    When Admin creates user "creator" holding only the permissions "CREATE_STAFF"
    When Admin creates user "reader" holding only the permissions "READ_STAFF"
    When Admin creates user "updater" holding only the permissions "UPDATE_STAFF"
    Then "reader" is forbidden to send POST "staff" with command "" and body '{"officeId":1,"firstname":"Access","lastname":"{unique}","isLoanOfficer":false,"isActive":true,"joiningDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}'
    When "creator" sends POST "staff" with command "" and body '{"officeId":1,"firstname":"Access","lastname":"{unique}","isLoanOfficer":false,"isActive":true,"joiningDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}' and remembers the resource as "staff"
    Then "creator" is forbidden to read "staff/{staff}"
    Then "reader" can read "staff/{staff}"
    Then "reader" is forbidden to send PUT "staff/{staff}" with command "" and body '{"lastname":"Renamed{unique}"}'
    When "updater" sends PUT "staff/{staff}" with command "" and body '{"lastname":"Renamed{unique}"}'
    Then Field "lastname" of "staff/{staff}" is "Renamed{unique}"

  @AccessControlCoverage
  Scenario: Notes of a client are written and read only by holders of the client note permissions
    When Admin sets the business date to "1 January 2025"
    When Admin creates a client with random data
    When Admin creates user "note taker" holding only the permissions "CREATE_CLIENTNOTE"
    When Admin creates user "note reader" holding only the permissions "READ_CLIENTNOTE"
    When Admin creates user "loan note taker" holding only the permissions "CREATE_LOANNOTE"
    Then "note reader" is forbidden to send POST "clients/{clientId}/notes" with command "" and body '{"note":"Access {unique}"}'
    Then "loan note taker" is forbidden to send POST "clients/{clientId}/notes" with command "" and body '{"note":"Access {unique}"}'
    When "note taker" sends POST "clients/{clientId}/notes" with command "" and body '{"note":"Access {unique}"}' and remembers the resource as "note"
    Then "note taker" is forbidden to read "clients/{clientId}/notes"
    Then "note reader" can read "clients/{clientId}/notes/{note}"
    Then Field "note" of "clients/{clientId}/notes/{note}" is "Access {unique}"

  @AccessControlCoverage
  Scenario: Reading the system settings does not allow changing them or running jobs
# --- The date keeper's request sets the same date, so whether it is applied changes nothing ---
    When Admin sets the business date to "1 January 2025"
    When Admin creates user "operator" holding only the permissions "READ_BUSINESS_DATE, READ_CURRENCY, READ_CACHE, READ_SCHEDULER, UPDATE_SCHEDULER"
    When Admin creates user "date keeper" holding only the permissions "UPDATE_BUSINESS_DATE"
    When Admin creates user "job runner" holding only the permissions "EXECUTEJOB_SCHEDULER"
    Then "operator" can read "businessdate/BUSINESS_DATE"
    Then "operator" can read "currencies"
    Then "operator" can read "caches"
    Then "operator" can read "jobs"
    Then "date keeper" is forbidden to read "businessdate/BUSINESS_DATE"
    Then "operator" is forbidden to send POST "businessdate" with command "" and body '{"type":"BUSINESS_DATE","date":"1 January 2025","dateFormat":"d MMMM yyyy","locale":"en"}'
    Then "operator" is forbidden to send PUT "currencies" with command "" and body '{"currencies":[]}'
    Then "operator" is forbidden to send PUT "caches" with command "" and body '{"cacheType":99}'
# --- Running a job needs its own permission; changing jobs does not give it. The job does not exist, so nothing runs ---
    Then "operator" is forbidden to send POST "jobs/999999" with command "executeJob" and body '{}'
    Then "job runner" passes the permission check of POST "jobs/999999" with command "executeJob" and body '{}'
    Then "date keeper" passes the permission check of POST "businessdate" with command "" and body '{"type":"BUSINESS_DATE","date":"1 January 2025","dateFormat":"d MMMM yyyy","locale":"en"}'

  @AccessControlCoverage
  Scenario: A standing instruction is changed only with UPDATE_STANDINGINSTRUCTION and deleted only with DELETE_STANDINGINSTRUCTION
    When Admin creates user "updater" holding only the permissions "UPDATE_STANDINGINSTRUCTION"
    When Admin creates user "deleter" holding only the permissions "DELETE_STANDINGINSTRUCTION"
    When Admin creates user "reader" holding only the permissions "READ_STANDINGINSTRUCTION"
# --- Both requests go to the same path and differ only in the command; the instruction does not exist, so nothing changes ---
    Then "updater" is forbidden to send PUT "standinginstructions/999999" with command "delete" and body '{}'
    Then "deleter" is forbidden to send PUT "standinginstructions/999999" with command "update" and body '{"name":"Access"}'
    Then "reader" is forbidden to send PUT "standinginstructions/999999" with command "update" and body '{"name":"Access"}'
    Then "updater" passes the permission check of PUT "standinginstructions/999999" with command "update" and body '{"name":"Access"}'
    Then "deleter" passes the permission check of PUT "standinginstructions/999999" with command "delete" and body '{}'
