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
package org.apache.fineract.integrationtests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetup;
import com.icegreen.greenmail.util.ServerSetupTest;
import feign.FeignException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.PasswordManagementApi;
import org.apache.fineract.client.models.ApiResponse;
import org.apache.fineract.client.models.ChangePwdUsersUserIdRequest;
import org.apache.fineract.client.models.ChangePwdUsersUserIdResponse;
import org.apache.fineract.client.models.ExternalServicesPropertiesData;
import org.apache.fineract.client.models.ForgotPasswordRequest;
import org.apache.fineract.client.models.PostAuthenticationRequest;
import org.apache.fineract.client.models.PostAuthenticationResponse;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignExternalServicesHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignUserHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * Forgot-password flow end to end: Fineract sends the reset mail to a GreenMail server that this test runs, and the
 * test logs in with the temporary password from that mail.
 */
@Tag("exclusive")
public class ForgotPasswordIntegrationTest extends FeignIntegrationTest {

    private static final String SMTP = "SMTP";
    private static final String SMTP_HOST = "host";
    private static final String SMTP_PORT = "port";
    private static final ServerSetup SMTP_SETUP = ServerSetupTest.SMTP.createCopy("0.0.0.0");
    private static final Pattern TEMPORARY_PASSWORD = Pattern.compile("Your temporary password is: (\\S+)");
    private static final String PASSWORD = "Abcdef1#2$3%XYZ";
    private static final String NEW_PASSWORD = "Abcdef1#2$3%XYZ_NEW";

    // Fineract signs in to the mail server with the seeded SMTP account
    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(SMTP_SETUP)
            .withConfiguration(GreenMailConfiguration.aConfig().withUser("support@cloudmicrofinance.com", "support81"))
            .withPerMethodLifecycle(true);

    private FeignExternalServicesHelper externalServicesHelper;
    private String originalSmtpHost;
    private String originalSmtpPort;
    private final List<Long> transientUsers = new ArrayList<>();

    @BeforeAll
    public void pointSmtpAtGreenMail() {
        externalServicesHelper = new FeignExternalServicesHelper(fineractClient());
        originalSmtpHost = smtpProperty(SMTP_HOST);
        originalSmtpPort = smtpProperty(SMTP_PORT);
        // Fineract may run in a container: ConfigProperties gives the address at which it reaches this test's host
        externalServicesHelper.updateProperty(SMTP, SMTP_HOST, ConfigProperties.ExternalServices.HOST);
        externalServicesHelper.updateProperty(SMTP, SMTP_PORT, String.valueOf(SMTP_SETUP.getPort()));
    }

    @AfterEach
    public void deleteUsers() {
        for (Long userId : transientUsers) {
            FeignUserHelper.deleteUser(userId);
        }
        transientUsers.clear();
    }

    @AfterAll
    public void restoreSmtp() {
        externalServicesHelper.updateProperty(SMTP, SMTP_HOST, originalSmtpHost);
        externalServicesHelper.updateProperty(SMTP, SMTP_PORT, originalSmtpPort);
    }

    @Test
    public void loginWithTemporaryPasswordRequiresPasswordChange() throws Exception {
        PostUsersRequest user = createUserAllowedToResetPassword();
        String username = user.getUsername();
        Long userId = FeignUserHelper.getUserIdByUsername(username);

        String temporaryPassword = requestPasswordReset(user.getEmail());

        FeignException.Forbidden renew = assertThrows(FeignException.Forbidden.class, () -> login(username, temporaryPassword),
                "Login with the temporary password must require a password change");
        assertTrue(renew.contentUTF8().contains("\"shouldRenewPassword\":true"), renew.contentUTF8());

        org.apache.fineract.client.feign.FeignException refused = assertThrows(org.apache.fineract.client.feign.FeignException.class,
                () -> clientFor(username, temporaryPassword).users().retrieveOneUser(userId, Map.of()),
                "The temporary password must not give access to anything but the password change");
        assertEquals(400, refused.status());
        assertTrue(refused.responseBodyAsString().contains("error.msg.password.outdated"), refused.responseBodyAsString());

        assertEquals(403, loginStatus(username, PASSWORD), "The old password must also require a password change until a new one is set");

        assertEquals(200, ok(() -> changePassword(username, temporaryPassword, userId)).getStatusCode());

        assertEquals(200, loginStatus(username, NEW_PASSWORD), "The new password must work");
        assertEquals(401, loginStatus(username, temporaryPassword),
                "The temporary password must stop working once the password is changed");
        assertEquals(401, loginStatus(username, PASSWORD), "The old password must stop working once the password is changed");
    }

    @Test
    public void passwordResetRequestAloneDoesNotAffectTheUser() throws Exception {
        PostUsersRequest user = createUserAllowedToResetPassword();

        requestPasswordReset(user.getEmail());

        assertEquals(200, loginStatus(user.getUsername(), PASSWORD),
                "A reset request that the user does not act on must not lock them out");
    }

    private PostUsersRequest createUserAllowedToResetPassword() {
        // every user gets its own address: a reset request for an address that several users share fails
        String email = Utils.uniqueRandomStringGenerator("reset", 8).toLowerCase(Locale.ROOT) + "@example.com";
        PostUsersRequest request = FeignUserHelper.buildUserRequest(PASSWORD).email(email).isPasswordResetAllowed(true);
        Long userId = FeignUserHelper.createUser(request).getResourceId();
        assertNotNull(userId, "User creation failed to return an ID");
        transientUsers.add(userId);
        return request;
    }

    private String requestPasswordReset(String email) throws IOException, MessagingException, InterruptedException {
        executeVoid(() -> fineractClient().create(PasswordManagementApi.class).forgotPassword(new ForgotPasswordRequest().email(email)));
        assertTrue(greenMail.waitForIncomingEmail(10_000, 1), "No password reset mail was sent");
        MimeMessage[] messages = greenMail.getReceivedMessages();
        assertEquals(1, messages.length);
        assertEquals(email, ((InternetAddress) messages[0].getAllRecipients()[0]).getAddress());
        Matcher matcher = TEMPORARY_PASSWORD.matcher((CharSequence) messages[0].getContent());
        assertTrue(matcher.find(), "No temporary password in the reset mail");
        return matcher.group(1);
    }

    private String smtpProperty(String name) {
        return externalServicesHelper.retrieveProperties(SMTP).stream().filter(property -> name.equals(property.getName()))
                .map(ExternalServicesPropertiesData::getValue).findFirst()
                .orElseThrow(() -> new IllegalStateException("No SMTP property " + name));
    }

    private ApiResponse<PostAuthenticationResponse> login(String username, String password) {
        return fineractClient().authenticationHttpBasic()
                .authenticateWithHttpInfo(new PostAuthenticationRequest().username(username).password(password), Map.of());
    }

    // the client reports a 403 and a 401 from the login with different exception types
    private int loginStatus(String username, String password) {
        try {
            return login(username, password).getStatusCode();
        } catch (FeignException e) {
            return e.status();
        } catch (org.apache.fineract.client.feign.FeignException e) {
            return e.status();
        }
    }

    private static FineractFeignClient clientFor(String username, String password) {
        return FineractFeignClientHelper.createNewFineractFeignClient(username, password);
    }

    private static ApiResponse<ChangePwdUsersUserIdResponse> changePassword(String username, String password, Long userId) {
        return clientFor(username, password).users().changePasswordUserWithHttpInfo(userId,
                new ChangePwdUsersUserIdRequest().password(NEW_PASSWORD).repeatPassword(NEW_PASSWORD), Map.of());
    }
}
