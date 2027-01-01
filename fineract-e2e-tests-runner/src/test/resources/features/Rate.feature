@RateFeature
Feature: Rate

# The rate manager holds only the permissions that creating and updating a rate need.

  Scenario: A user holding only CREATE_RATE and UPDATE_RATE sets the approve user of a rate
    When Admin creates user "approver" holding only the permissions "READ_RATE"
    When Admin remembers the id of user "approver" as "approver"
    When Admin creates user "rate manager" holding only the permissions "CREATE_RATE, UPDATE_RATE"
    When "rate manager" sends POST "rates" with command "" and body '{"name":"Rate {unique}","percentage":5,"productApply":1,"active":true,"locale":"en","approveUserId":{approver}}' and remembers the resource as "rate"
    When "rate manager" sends PUT "rates/{rate}" with command "" and body '{"approveUserId":{approver},"locale":"en"}'
    Then "approver" is forbidden to send POST "rates" with command "" and body '{"name":"Rate {unique} 2","percentage":5,"productApply":1,"active":true,"locale":"en"}'

  Scenario: Creating or updating a rate with an approve user that does not exist is refused
    When Admin creates user "rate manager" holding only the permissions "CREATE_RATE, UPDATE_RATE"
    When "rate manager" sends POST "rates" with command "" and body '{"name":"Rate {unique}","percentage":5,"productApply":1,"active":true,"locale":"en"}' and remembers the resource as "rate"
    Then "rate manager" cannot send POST "rates" with command "" and body '{"name":"Rate {unique} 2","percentage":5,"productApply":1,"active":true,"locale":"en","approveUserId":99999999}', with status 404 and the message "User with ID 99999999 does not exist"
    Then "rate manager" cannot send PUT "rates/{rate}" with command "" and body '{"approveUserId":99999999,"locale":"en"}', with status 404 and the message "User with ID 99999999 does not exist"
