/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.test.stepdef.common;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.Headers;
import feign.Param;
import feign.QueryMap;
import feign.RequestLine;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FeignException;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.ObjectMapperFactory;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.client.models.PostOfficesResponse;
import org.apache.fineract.client.models.PutPermissionsRequest;
import org.apache.fineract.test.api.FineractClientConfiguration;
import org.apache.fineract.test.helper.GlobalConfigurationHelper;
import org.apache.fineract.test.helper.Utils;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

/**
 * Steps that send any write request through maker-checker and check who may approve or reject it. Requests are sent as
 * plain JSON, so one scenario outline can cover commands of many modules. In paths, bodies and expected values the
 * placeholders {clientId}, {loanId} and {savingsId} name the scenario's fixtures, {unique} a random text of the
 * scenario, and {name} the id of a resource the admin created and remembered as name. The same users also send requests
 * and reads directly, to check which permission each of them needs.
 */
@RequiredArgsConstructor
public class MakerCheckerStepDef extends AbstractStepDef {

    private static final ObjectMapper MAPPER = ObjectMapperFactory.getShared();
    private static final TypeReference<Map<String, Object>> JSON_OBJECT = new TypeReference<>() {};
    private static final String PASSWORD = "1234567890Aa!";
    private static final String USER_PREFIX = "makerCheckerUser.";
    private static final String USER_ID_PREFIX = "makerCheckerUserId.";
    private static final String ROLE_ID_PREFIX = "makerCheckerRoleId.";
    private static final String PERMISSION = "makerCheckerPermission";
    private static final String COMMAND_ID = "makerCheckerCommandId";
    private static final String APPROVAL_RESULT = "makerCheckerApprovalResult";
    private static final String UNIQUE = "makerCheckerUnique";
    private static final String REFERENCE_PREFIX = "makerCheckerReference.";
    private static final String LAST_REQUEST = "makerCheckerLastRequest";
    private static final Long HEAD_OFFICE_ID = 1L;
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

    private final FineractFeignClient fineractClient;
    private final FineractClientConfiguration fineractClientConfiguration;
    private final GlobalConfigurationHelper globalConfigurationHelper;

    @Headers({ "Accept: application/json", "Content-Type: application/json" })
    public interface JsonApi {

        @RequestLine("POST /v1/{path}")
        JsonNode post(@Param("path") String path, @QueryMap Map<String, Object> query, Map<String, Object> body);

        @RequestLine("PUT /v1/{path}")
        JsonNode put(@Param("path") String path, @QueryMap Map<String, Object> query, Map<String, Object> body);

        @RequestLine("DELETE /v1/{path}")
        JsonNode delete(@Param("path") String path);

        @RequestLine("GET /v1/{path}")
        JsonNode get(@Param("path") String path, @QueryMap Map<String, Object> query);

        @RequestLine("POST /v1/makercheckers/{auditId}?command={command}")
        JsonNode check(@Param("auditId") Long auditId, @Param("command") String command);

        @RequestLine("DELETE /v1/makercheckers/{auditId}")
        JsonNode deleteEntry(@Param("auditId") Long auditId);
    }

    // a scenario that fails mid-way must not leave maker-checker on for the next one; the higher order runs this
    // before the test context is reset
    @After(value = "@MakerCheckerCoverage", order = 20000)
    public void restoreMakerChecker() {
        final Long commandId = testContext().get(COMMAND_ID);
        if (commandId != null && isAwaitingApproval(commandId)) {
            ok(() -> admin().check(commandId, "reject"));
        }
        final String permission = testContext().get(PERMISSION);
        if (permission != null) {
            ok(() -> fineractClient.permissions().updatePermissions(new PutPermissionsRequest().putPermissionsItem(permission, false)));
        }
        globalConfigurationHelper.disableGlobalConfiguration("maker-checker", 0L);
    }

    @When("Admin creates user {string} holding only the permissions {string}")
    public void createUserWithOnlyPermissions(final String alias, final String permissions) {
        createUser(alias, HEAD_OFFICE_ID, permissions);
    }

    @When("Admin creates user {string} in office {string} holding only the permissions {string}")
    public void createUserInOffice(final String alias, final String office, final String permissions) {
        // looked up by name, not as a {placeholder}, so that the name may contain spaces
        final String officeId = testContext().get(REFERENCE_PREFIX + office);
        assertThat(officeId).as("No office was remembered as %s", office).isNotNull();
        createUser(alias, Long.valueOf(officeId), permissions);
    }

    @When("Admin remembers the last created office as {string}")
    public void rememberLastCreatedOffice(final String name) {
        final PostOfficesResponse office = testContext().get(TestContextKey.OFFICE_CREATE_RESPONSE);
        assertThat(office).as("No office was created").isNotNull();
        testContext().set(REFERENCE_PREFIX + name, String.valueOf(office.getOfficeId()));
    }

    /** Office scoping is refused before the request runs, so a request that was waiting keeps waiting. */
    @Then("{string} cannot {word} the submitted command because the maker's office is outside its own")
    public void cannotCheckOutsideOffice(final String alias, final String action) {
        final CallFailedRuntimeException exception = fail(
                () -> "delete".equals(action) ? user(alias).deleteEntry(commandId()) : user(alias).check(commandId(), action));
        assertThat(exception.getStatus()).isEqualTo(403);
        assertThat(exception.getMessage()).contains("doesn't have enough permissions");
        awaitsApproval();
    }

    @Then("The maker-checker list of {string} contains the submitted command")
    public void listContainsCommand(final String alias) {
        assertThat(idsToCheck(alias)).contains(commandId());
    }

    @Then("The maker-checker list of {string} does not contain the submitted command")
    public void listDoesNotContainCommand(final String alias) {
        assertThat(idsToCheck(alias)).doesNotContain(commandId());
    }

    private List<Long> idsToCheck(final String alias) {
        final List<Long> ids = new ArrayList<>();
        ok(() -> user(alias).get("makercheckers", Map.of())).forEach(entry -> ids.add(entry.get("id").asLong()));
        return ids;
    }

    private void createUser(final String alias, final Long officeId, final String permissions) {
        final Map<String, Boolean> granted = new HashMap<>();
        Arrays.stream(permissions.split(",")).map(String::trim).forEach(permission -> granted.put(permission, true));

        final JsonNode role = ok(() -> admin().post("roles", Map.of(),
                Map.of("name", Utils.randomStringGenerator("MC_ROLE_", 8), "description", "maker-checker " + alias)));
        final long roleId = role.get("resourceId").asLong();
        ok(() -> admin().put("roles/" + roleId + "/permissions", Map.of(), Map.of("permissions", granted)));

        final String username = Utils.randomStringGenerator("MC_USER_", 8);
        final Map<String, Object> user = new HashMap<>();
        user.put("username", username);
        user.put("email", "test@test.com");
        user.put("firstname", Utils.randomFirstNameGenerator());
        user.put("lastname", Utils.randomLastNameGenerator());
        user.put("sendPasswordToEmail", false);
        user.put("officeId", officeId);
        user.put("password", PASSWORD);
        user.put("repeatPassword", PASSWORD);
        user.put("roles", List.of(roleId));
        final JsonNode created = ok(() -> admin().post("users", Map.of(), user));

        testContext().set(USER_ID_PREFIX + alias, created.get("resourceId").asText());
        testContext().set(ROLE_ID_PREFIX + alias, String.valueOf(roleId));
        testContext().set(USER_PREFIX + alias,
                fineractClientConfiguration.fineractFeignClientForUser(username, PASSWORD).create(JsonApi.class));
    }

    @Given("Maker-checker approval is required for permission {string}")
    public void requireApproval(final String permission) {
        testContext().set(PERMISSION, permission);
        globalConfigurationHelper.enableGlobalConfiguration("maker-checker", 0L);
        ok(() -> fineractClient.permissions().updatePermissions(new PutPermissionsRequest().putPermissionsItem(permission, true)));
    }

    @When("{string} submits {word} {string} with command {string} and body {string}")
    public void submit(final String alias, final String method, final String path, final String command, final String body) {
        testContext().set(LAST_REQUEST, List.of(method, path, command, body));
        final JsonNode response = send(user(alias), method, path, command, body);
        assertThat(response.path("commandId").isMissingNode()).as("Response to the submission has a commandId: %s", response).isFalse();
        testContext().set(COMMAND_ID, response.get("commandId").asLong());
    }

    @When("Admin sends {word} {string} with command {string} and body {string}")
    public void adminSends(final String method, final String path, final String command, final String body) {
        send(admin(), method, path, command, body);
    }

    @When("Admin sends {word} {string} with command {string} and body {string} and remembers the resource as {string}")
    public void adminCreates(final String method, final String path, final String command, final String body, final String name) {
        adminCreates(method, path, command, body, "resourceId", name);
    }

    @When("Admin sends {word} {string} with command {string} and body {string} and remembers its {word} as {string}")
    public void adminCreates(final String method, final String path, final String command, final String body, final String field,
            final String name) {
        final JsonNode response = send(admin(), method, path, command, body);
        final JsonNode value = response.path(field);
        assertThat(value.isValueNode() && !value.isNull()).as("Response of the admin's request has a %s: %s", field, response).isTrue();
        testContext().set(REFERENCE_PREFIX + name, value.asText());
    }

    @When("Admin remembers field {string} of {string} as {string}")
    public void rememberField(final String field, final String path, final String name) {
        final JsonNode value = fieldOf(path, field);
        assertThat(value.isValueNode() && !value.isNull()).as("%s has a field %s", path, field).isTrue();
        testContext().set(REFERENCE_PREFIX + name, value.asText());
    }

    @Then("{string} can be read")
    public void canBeRead(final String path) {
        read(path);
    }

    @Then("{string} cannot be read")
    public void cannotBeRead(final String path) {
        final CallFailedRuntimeException exception = fail(() -> readUnchecked(path));
        assertThat(exception.getStatus()).as("Status of reading %s", path).isEqualTo(404);
    }

    @Then("The submitted command awaits approval")
    public void awaitsApproval() {
        assertThat(processingResult(commandId())).isEqualTo("Awaiting Approval");
    }

    @Then("{string} cannot approve the submitted command because it is not a checker")
    public void cannotApprove(final String alias) {
        assertNotAChecker(alias, "approve");
    }

    @Then("{string} cannot reject the submitted command because it is not a checker")
    public void cannotReject(final String alias) {
        assertNotAChecker(alias, "reject");
    }

    @When("{string} approves the submitted command")
    public void approve(final String alias) {
        final JsonNode result = ok(() -> user(alias).check(commandId(), "approve"));
        testContext().set(APPROVAL_RESULT, result);
        assertThat(processingResult(commandId())).isEqualTo("Processed");
    }

    @When("{string} rejects the submitted command")
    public void reject(final String alias) {
        ok(() -> user(alias).check(commandId(), "reject"));
        assertThat(processingResult(commandId())).isEqualTo("Rejected");
    }

    /** A child resource such as a code value has its own id in subResourceId, and that of its parent in resourceId. */
    @Then("The entity whose {word} the approval returned can be read at {string}")
    public void createdEntityReadable(final String idField, final String path) {
        final JsonNode result = testContext().get(APPROVAL_RESULT);
        assertThat(result).as("No command was approved").isNotNull();
        assertThat(result.hasNonNull(idField)).as("The approval returned the %s of the created entity: %s", idField, result).isTrue();
        final long id = result.get(idField).asLong();
        assertThat(read(path + "/" + id).path("id").asLong()).isEqualTo(id);
    }

    @Then("Field {string} of {string} is not {string}")
    public void fieldIsNot(final String field, final String path, final String value) {
        assertThat(matches(fieldOf(path, field), resolve(value))).as("Field %s of %s is %s before the approval", field, path, value)
                .isFalse();
    }

    @Then("Field {string} of {string} is {string}")
    public void fieldIs(final String field, final String path, final String value) {
        final JsonNode actual = fieldOf(path, field);
        assertThat(matches(actual, resolve(value))).as("Field %s of %s is %s, expected %s", field, path, actual, value).isTrue();
    }

    @Then("{string} cannot submit {word} {string} with command {string} and body {string}, with the message {string}")
    public void cannotSubmit(final String alias, final String method, final String path, final String command, final String body,
            final String message) {
        final CallFailedRuntimeException exception = fail(() -> sendUnchecked(user(alias), method, path, command, body));
        assertThat(exception.getStatus()).isEqualTo(403);
        assertThat(exception.getMessage()).contains(message);
    }

    /** A user who holds only the checker permission approves a waiting request by sending it again. */
    @When("{string} resubmits the submitted request")
    public void resubmit(final String alias) {
        final List<String> request = lastRequest();
        ok(() -> send(user(alias), request.get(0), request.get(1), request.get(2), request.get(3)));
    }

    @Then("{string} cannot resubmit the submitted request, with the message {string}")
    public void cannotResubmit(final String alias, final String message) {
        final List<String> request = lastRequest();
        final CallFailedRuntimeException exception = fail(
                () -> sendUnchecked(user(alias), request.get(0), request.get(1), request.get(2), request.get(3)));
        assertThat(exception.getStatus()).isEqualTo(403);
        assertThat(exception.getMessage()).contains(message);
    }

    @Then("{string} cannot approve its own submitted command")
    public void cannotApproveOwn(final String alias) {
        final CallFailedRuntimeException exception = fail(() -> user(alias).check(commandId(), "approve"));
        assertThat(exception.getMessage()).contains("Can not be checked by the same user");
        awaitsApproval();
    }

    @Then("{string} cannot {word} the submitted command, with the message {string}")
    public void cannotCheck(final String alias, final String command, final String message) {
        final CallFailedRuntimeException exception = fail(() -> user(alias).check(commandId(), command));
        assertThat(exception.getMessage()).contains(message);
    }

    @Then("The submitted command is processed")
    public void isProcessed() {
        assertThat(processingResult(commandId())).isEqualTo("Processed");
    }

    @When("{string} deletes the submitted command")
    public void deleteEntry(final String alias) {
        ok(() -> user(alias).deleteEntry(commandId()));
    }

    @Then("{string} cannot delete the submitted command because it is not a checker")
    public void cannotDeleteEntry(final String alias) {
        final CallFailedRuntimeException exception = fail(() -> user(alias).deleteEntry(commandId()));
        assertThat(exception.getStatus()).isEqualTo(403);
        assertThat(exception.getMessage()).contains("User has no authority to be a checker for: " + testContext().<String>get(PERMISSION));
        awaitsApproval();
    }

    @Then("The submitted command no longer exists")
    public void noLongerExists() {
        final CallFailedRuntimeException exception = fail(() -> readUnchecked("audits/" + commandId()));
        assertThat(exception.getStatus()).isEqualTo(404);
    }

    @When("Admin remembers the id of user {string} as {string}")
    public void rememberUserId(final String alias, final String name) {
        testContext().set(REFERENCE_PREFIX + name, created(USER_ID_PREFIX, alias));
    }

    @When("Admin remembers the role of user {string} as {string}")
    public void rememberRoleId(final String alias, final String name) {
        testContext().set(REFERENCE_PREFIX + name, created(ROLE_ID_PREFIX, alias));
    }

    /** Without maker-checker the request is applied at once. */
    @When("{string} sends {word} {string} with command {string} and body {string}")
    public void sendDirectly(final String alias, final String method, final String path, final String command, final String body) {
        send(user(alias), method, path, command, body);
    }

    @When("{string} sends {word} {string} with command {string} and body {string} and remembers the resource as {string}")
    public void sendDirectlyAndRemember(final String alias, final String method, final String path, final String command, final String body,
            final String name) {
        final JsonNode response = send(user(alias), method, path, command, body);
        final JsonNode id = response.path("resourceId");
        assertThat(id.isValueNode() && !id.isNull()).as("Response of the request of %s has a resourceId: %s", alias, response).isTrue();
        testContext().set(REFERENCE_PREFIX + name, id.asText());
    }

    /**
     * Endpoints of the command framework are authorized by request matchers before the resource runs, so a refusal
     * carries no message of the resource; only its status says why.
     */
    @Then("{string} is forbidden to send {word} {string} with command {string} and body {string}")
    public void forbiddenToSend(final String alias, final String method, final String path, final String command, final String body) {
        final int status = statusOf(() -> sendUnchecked(user(alias), method, path, command, body));
        assertThat(status).as("Status of %s %s sent by %s", method, path, alias).isEqualTo(403);
    }

    @Then("{string} is forbidden to read {string}")
    public void forbiddenToRead(final String alias, final String path) {
        assertThat(statusOf(() -> readUnchecked(user(alias), path))).as("Status of %s reading %s", alias, path).isEqualTo(403);
    }

    /**
     * The request is let through the permission check; what the resource then makes of it, for example of an id that
     * does not exist, does not matter here.
     */
    @Then("{string} passes the permission check of {word} {string} with command {string} and body {string}")
    public void passesPermissionCheck(final String alias, final String method, final String path, final String command, final String body) {
        final int status = statusOf(() -> sendUnchecked(user(alias), method, path, command, body));
        assertThat(status).as("Status of %s %s sent by %s", method, path, alias).isNotIn(401, 403);
    }

    @Then("{string} cannot send {word} {string} with command {string} and body {string}, with status {int} and the message {string}")
    public void cannotSend(final String alias, final String method, final String path, final String command, final String body,
            final int status, final String message) {
        final CallFailedRuntimeException exception = fail(() -> sendUnchecked(user(alias), method, path, command, body));
        assertThat(exception.getStatus()).as("Status of %s %s sent by %s", method, path, alias).isEqualTo(status);
        assertThat(exception.getMessage()).contains(message);
    }

    @Then("{string} can read {string}")
    public void userCanRead(final String alias, final String path) {
        ok(() -> readUnchecked(user(alias), path));
    }

    @Then("{string} cannot read {string}, with the message {string}")
    public void userCannotRead(final String alias, final String path, final String message) {
        final CallFailedRuntimeException exception = fail(() -> readUnchecked(user(alias), path));
        assertThat(exception.getStatus()).as("Status of %s reading %s", alias, path).isEqualTo(403);
        assertThat(exception.getMessage()).contains(message);
    }

    /** Data of an office outside the user's own is hidden, so it looks as if it does not exist. */
    @Then("{string} cannot find {string}")
    public void userCannotFind(final String alias, final String path) {
        final CallFailedRuntimeException exception = fail(() -> readUnchecked(user(alias), path));
        assertThat(exception.getStatus()).as("Status of %s reading %s", alias, path).isEqualTo(404);
    }

    private String created(final String prefix, final String alias) {
        final String id = testContext().get(prefix + alias);
        assertThat(id).as("No user %s was created", alias).isNotNull();
        return id;
    }

    /** Checking is refused before the command runs, so the request keeps waiting. */
    private void assertNotAChecker(final String alias, final String command) {
        final CallFailedRuntimeException exception = fail(() -> user(alias).check(commandId(), command));
        assertThat(exception.getStatus()).isEqualTo(403);
        assertThat(exception.getMessage()).contains("User has no authority to be a checker for: " + testContext().<String>get(PERMISSION));
        awaitsApproval();
    }

    /**
     * The status of a call, 200 if it succeeds. The client decodes only errors in the format of the API into its own
     * exception; the refusal of a request matcher is not one of them and arrives as the exception of Feign itself.
     */
    private static int statusOf(final Supplier<JsonNode> call) {
        try {
            call.get();
            return 200;
        } catch (FeignException e) {
            return e.status();
        } catch (feign.FeignException e) {
            return e.status();
        }
    }

    private JsonNode send(final JsonApi api, final String method, final String path, final String command, final String body) {
        return ok(() -> sendUnchecked(api, method, path, command, body));
    }

    /** Sends a request and lets a failure through as a FeignException, for steps that expect it to be refused. */
    private JsonNode sendUnchecked(final JsonApi api, final String method, final String path, final String command, final String body) {
        final String resolvedPath = resolve(path);
        final Map<String, Object> query = command.isBlank() ? Map.of() : Map.of("command", command);
        final Map<String, Object> request = parse(resolve(body));
        return switch (method) {
            case "POST" -> api.post(resolvedPath, query, request);
            case "PUT" -> api.put(resolvedPath, query, request);
            case "DELETE" -> api.delete(resolvedPath);
            default -> throw new IllegalArgumentException("Unsupported method " + method);
        };
    }

    private JsonNode fieldOf(final String path, final String field) {
        JsonNode node = read(path);
        for (final String name : field.split("\\.", -1)) {
            node = node.isArray() ? node.path(Integer.parseInt(name)) : node.path(name);
        }
        return node;
    }

    private static boolean matches(final JsonNode actual, final String expected) {
        if (actual.isNumber()) {
            return actual.decimalValue().compareTo(new BigDecimal(expected)) == 0;
        }
        return !actual.isMissingNode() && !actual.isNull() && expected.equals(actual.asText());
    }

    /** A request that a checker deleted is gone, so it no longer waits. */
    private boolean isAwaitingApproval(final Long commandId) {
        try {
            return "Awaiting Approval".equals(readUnchecked("audits/" + commandId).path("processingResult").asText());
        } catch (FeignException e) {
            if (e.status() == 404) {
                return false;
            }
            throw e;
        }
    }

    private String processingResult(final Long commandId) {
        return read("audits/" + commandId).path("processingResult").asText();
    }

    private String resolve(final String template) {
        String resolved = template;
        if (resolved.contains("{unique}")) {
            String unique = testContext().get(UNIQUE);
            if (unique == null) {
                unique = Utils.randomStringGenerator("MC", 8);
                testContext().set(UNIQUE, unique);
            }
            resolved = resolved.replace("{unique}", unique);
        }
        if (resolved.contains("{clientId}")) {
            final PostClientsResponse client = testContext().get(TestContextKey.CLIENT_CREATE_RESPONSE);
            resolved = resolved.replace("{clientId}", String.valueOf(client.getClientId()));
        }
        if (resolved.contains("{loanId}")) {
            final PostLoansResponse loan = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
            resolved = resolved.replace("{loanId}", String.valueOf(loan.getLoanId()));
        }
        if (resolved.contains("{savingsId}")) {
            final Long savingsId = testContext().get(TestContextKey.LAST_SAVINGS_ACCOUNT_ID);
            resolved = resolved.replace("{savingsId}", String.valueOf(savingsId));
        }
        final Matcher matcher = PLACEHOLDER.matcher(resolved);
        final StringBuilder withReferences = new StringBuilder();
        while (matcher.find()) {
            final String reference = testContext().get(REFERENCE_PREFIX + matcher.group(1));
            assertThat(reference).as("No resource was remembered as %s", matcher.group(1)).isNotNull();
            matcher.appendReplacement(withReferences, Matcher.quoteReplacement(reference));
        }
        matcher.appendTail(withReferences);
        return withReferences.toString();
    }

    private static Map<String, Object> parse(final String json) {
        try {
            return MAPPER.readValue(json, JSON_OBJECT);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Request body is not a JSON object: " + json, e);
        }
    }

    private JsonNode read(final String path) {
        return ok(() -> readUnchecked(path));
    }

    /** Reads a path as the admin; a query string in the path is sent as query parameters. */
    private JsonNode readUnchecked(final String path) {
        return readUnchecked(admin(), path);
    }

    private JsonNode readUnchecked(final JsonApi api, final String path) {
        final String resolved = resolve(path);
        final int queryStart = resolved.indexOf('?');
        if (queryStart < 0) {
            return api.get(resolved, Map.of());
        }
        final Map<String, Object> query = new HashMap<>();
        for (final String parameter : resolved.substring(queryStart + 1).split("&", -1)) {
            final String[] nameAndValue = parameter.split("=", 2);
            query.put(nameAndValue[0], nameAndValue.length > 1 ? nameAndValue[1] : "");
        }
        return api.get(resolved.substring(0, queryStart), query);
    }

    private List<String> lastRequest() {
        final List<String> request = testContext().get(LAST_REQUEST);
        assertThat(request).as("No request was submitted").isNotNull();
        return request;
    }

    private Long commandId() {
        final Long commandId = testContext().get(COMMAND_ID);
        assertThat(commandId).as("No command was submitted").isNotNull();
        return commandId;
    }

    private JsonApi user(final String alias) {
        final JsonApi api = testContext().get(USER_PREFIX + alias);
        assertThat(api).as("No user %s was created", alias).isNotNull();
        return api;
    }

    private JsonApi admin() {
        return fineractClient.create(JsonApi.class);
    }
}
