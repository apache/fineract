@RequestValidationFeature
Feature: Request validation

# The requests go through the same path as those of a client, so the scenarios cover the validation together with the
# command that follows it.

  Scenario: A client transfer is proposed, rejected and proposed again
    When Admin sets the business date to "1 January 2025"
    When Admin creates a new office
    When Admin remembers the last created office as "branch"
    When Admin creates a client with random data
    When Admin creates user "transfer clerk" holding only the permissions "PROPOSETRANSFER_CLIENT, REJECTTRANSFER_CLIENT"
    Then "transfer clerk" cannot send POST "clients/{clientId}" with command "rejectTransfer" and body '{"note":"no transfer"}', with status 403 and the message "error.msg.client.not.awaiting.transfer.approval.exception"
    Then Field "status.code" of "clients/{clientId}" is "clientStatusType.active"
    When "transfer clerk" sends POST "clients/{clientId}" with command "proposeTransfer" and body '{"destinationOfficeId":{branch},"transferDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}'
    Then Field "status.code" of "clients/{clientId}" is "clientStatusType.transfer.in.progress"
    When "transfer clerk" sends POST "clients/{clientId}" with command "rejectTransfer" and body '{"note":"rejected"}'
    Then Field "status.code" of "clients/{clientId}" is "clientStatusType.transfer.on.hold"
    When "transfer clerk" sends POST "clients/{clientId}" with command "proposeTransfer" and body '{"destinationOfficeId":{branch},"transferDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}'
    Then Field "status.code" of "clients/{clientId}" is "clientStatusType.transfer.in.progress"

  Scenario: A client is activated before it is transferred
    When Admin sets the business date to "1 January 2025"
    When Admin creates a new office
    When Admin remembers the last created office as "branch"
    When Admin sends POST "clients" with command "" and body '{"officeId":1,"legalFormId":1,"firstname":"Pending","lastname":"{unique}","active":false,"submittedOnDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}' and remembers the resource as "pendingClient"
    When Admin creates user "transfer clerk" holding only the permissions "PROPOSETRANSFER_CLIENT, PROPOSEANDACCEPTTRANSFER_CLIENT"
    Then "transfer clerk" cannot send POST "clients/{pendingClient}" with command "proposeTransfer" and body '{"destinationOfficeId":{branch},"transferDate":"1 January 2025","locale":"en","dateFormat":"d MMMM yyyy"}', with status 403 and the message "error.msg.client.not.active.exception"
    Then "transfer clerk" cannot send POST "clients/{pendingClient}" with command "proposeAndAcceptTransfer" and body '{"destinationOfficeId":{branch},"locale":"en","dateFormat":"d MMMM yyyy"}', with status 403 and the message "error.msg.client.not.active.exception"
    Then Field "status.code" of "clients/{pendingClient}" is "clientStatusType.pending"
    Then Field "officeId" of "clients/{pendingClient}" is "1"

  Scenario: The position of a new datatable column is the name of a column
    When Admin sends POST "datatables" with command "" and body '{"datatableName":"dt_{unique}","apptableName":"m_office","multiRow":false,"columns":[{"name":"first_column","type":"Number","mandatory":false}]}'
    When Admin creates user "table editor" holding only the permissions "UPDATE_DATATABLE"
    Then "table editor" cannot send PUT "datatables/dt_{unique}" with command "" and body '{"addColumns":[{"name":"second_column","type":"Number","mandatory":false,"after":"first.column"}]}', with status 400 and the message "validation.msg.datatable.after.does.not.match.regexp"
    When "table editor" sends PUT "datatables/dt_{unique}" with command "" and body '{"addColumns":[{"name":"second_column","type":"Number","mandatory":false}]}'
    Then Field "columnHeaderData.4.columnName" of "datatables/dt_{unique}" is "second_column"
    When Admin sends DELETE "datatables/dt_{unique}" with command "" and body '{}'

  Scenario: Only a registered datatable is updated
    When Admin creates user "table editor" holding only the permissions "UPDATE_DATATABLE"
    Then "table editor" cannot send PUT "datatables/dt_{unique}" with command "" and body '{"addColumns":[{"name":"new_column","type":"Number","mandatory":false}]}', with status 404 and the message "error.msg.datatable.not.found"

  @ExternalServicePropertiesRestore
  Scenario: The audit entry of an external service update masks the key
    When Admin sends PUT "externalservice/S3" with command "" and body '{"s3_secret_key":"{unique}"}'
    When Admin remembers field "pageItems.0.id" of "audits?actionName=UPDATE&entityName=EXTERNALSERVICES&orderBy=id&sortOrder=DESC&limit=1&paged=true" as "update"
    Then Field "commandAsJson" of "audits/{update}" is '{"s3_secret_key":"***"}'
