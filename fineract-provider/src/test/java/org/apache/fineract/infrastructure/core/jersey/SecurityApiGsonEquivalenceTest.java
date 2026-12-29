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
package org.apache.fineract.infrastructure.core.jersey;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.TenantOidcConfig;
import org.apache.fineract.infrastructure.core.jersey.serializer.JacksonLocalDateBeanSerializerModifier;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.infrastructure.security.data.AccessTokenData;
import org.apache.fineract.infrastructure.security.data.AuthenticatedOauthUserData;
import org.apache.fineract.infrastructure.security.data.AuthenticatedUserData;
import org.apache.fineract.infrastructure.security.data.OTPDeliveryMethod;
import org.apache.fineract.infrastructure.security.data.OTPMetadata;
import org.apache.fineract.infrastructure.security.data.TenantOidcConfigData;
import org.apache.fineract.infrastructure.security.domain.OidcFederationType;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.staff.data.StaffData;
import org.apache.fineract.useradministration.data.AppUserData;
import org.apache.fineract.useradministration.data.PasswordValidationPolicyData;
import org.apache.fineract.useradministration.data.PermissionData;
import org.apache.fineract.useradministration.data.RoleData;
import org.junit.jupiter.api.Test;

/**
 * Pins that the typed user administration and security responses serialize to the same JSON tree as the legacy Gson
 * serializer did. The users resource writes its dates as arrays through {@code @JsonLocalDateArrayFormat}, which
 * {@link JacksonLocalDateBeanSerializerModifier#withLocalDateArrayFormat} stands in for here.
 */
class SecurityApiGsonEquivalenceTest {

    private final ObjectMapper mapper = SecurityApiSerializationTestSupport.newObjectMapper();
    private final Gson gson = GoogleGsonSerializerHelper.createSimpleGson();

    private JsonNode viaGson(Object o) throws Exception {
        return mapper.readTree(gson.toJson(o));
    }

    private JsonNode viaJackson(Object o) throws Exception {
        return mapper.readTree(mapper.writeValueAsString(o));
    }

    private JsonNode viaJacksonWithDateArrays(Object o) throws Exception {
        return mapper.readTree(JacksonLocalDateBeanSerializerModifier.withLocalDateArrayFormat(() -> mapper.writeValueAsString(o)));
    }

    private static RoleData role() {
        return new RoleData(7L, "Officer", "Office role", false);
    }

    private static PermissionData permission() {
        return PermissionData.instance("administration", "READ_USER", "USER", "READ", true);
    }

    @Test
    void rolesAndPermissionsMatchGson() throws Exception {
        assertThat(viaJackson(role())).isEqualTo(viaGson(role()));
        assertThat(viaJackson(List.of(role()))).isEqualTo(viaGson(List.of(role())));
        assertThat(viaJackson(List.of(permission()))).isEqualTo(viaGson(List.of(permission())));
        assertThat(viaJackson(role().toRolePermissionData(List.of(permission()))))
                .isEqualTo(viaGson(role().toRolePermissionData(List.of(permission()))));
    }

    @Test
    void passwordPreferencesMatchGson() throws Exception {
        PasswordValidationPolicyData policy = new PasswordValidationPolicyData(1L, true, "Strong", "password-policy");
        assertThat(viaJackson(policy)).isEqualTo(viaGson(policy));
        assertThat(viaJackson(List.of(policy))).isEqualTo(viaGson(List.of(policy)));
    }

    @Test
    void userWithStaffAndTemplateMatchesGson() throws Exception {
        StaffData staff = StaffData.builder().id(3L).firstname("Jane").lastname("Doe").displayName("Doe, Jane").officeId(2L)
                .officeName("Branch").isLoanOfficer(true).isActive(true).externalId("external-staff").mobileNo("123")
                .joiningDate(LocalDate.of(2011, 9, 20)).build();
        AppUserData user = AppUserData.instance(12L, "officer", "officer@example.org", 2L, "Branch", "First", "Last", List.of(role()),
                List.of(role()), staff, false, true);
        OfficeData office = new OfficeData(2L, "Branch", "Branch", new ExternalId("branch-id"), LocalDate.of(2026, 11, 9), ".1.2.", 1L,
                "Head office", null);
        AppUserData template = AppUserData.template(user, List.of(office));

        assertThat(viaJacksonWithDateArrays(user)).isEqualTo(viaGson(user));
        assertThat(viaJacksonWithDateArrays(List.of(user))).isEqualTo(viaGson(List.of(user)));
        assertThat(viaJacksonWithDateArrays(template)).isEqualTo(viaGson(template));
        assertThat(viaJacksonWithDateArrays(user).path("staff").path("joiningDate").toString()).isEqualTo("[2011,9,20]");
    }

    @Test
    void userTemplateWithDropdownOfficesMatchesGson() throws Exception {
        // the users resource takes its allowed offices from OfficeReadPlatformService.retrieveAllOfficesForDropdown
        AppUserData user = AppUserData.instance(12L, "officer", "officer@example.org", 2L, "Branch", "First", "Last", List.of(role()),
                List.of(role()), null, false, false);
        AppUserData template = AppUserData.template(user,
                List.of(OfficeData.dropdown(1L, "Head Office", "Head Office"), OfficeData.dropdown(2L, "Branch", "....Branch")));
        assertThat(viaJacksonWithDateArrays(template)).isEqualTo(viaGson(template));
    }

    @Test
    void userDropdownsInExistingTypedAuditTemplatesKeepTheirShape() throws Exception {
        // AuditSearchData already returns these dropdowns through the shared mapper
        assertThat(viaJackson(List.of(AppUserData.dropdown(1L, "mifos"), AppUserData.dropdown(2L, "checker"))))
                .isEqualTo(mapper.readTree("[{\"id\":1,\"username\":\"mifos\"},{\"id\":2,\"username\":\"checker\"}]"));
    }

    @Test
    void authenticatedUsersMatchGson() throws Exception {
        AuthenticatedUserData basic = new AuthenticatedUserData().setUsername("officer").setUserId(12L).setAuthenticated(true)
                .setTwoFactorAuthenticationRequired(true).setRoles(List.of(role())).setPermissions(List.of("READ_USER"))
                .setOrganisationalRole(new EnumOptionData(1L, "role", "Officer"));
        AuthenticatedOauthUserData oauth = new AuthenticatedOauthUserData().setUsername("officer").setAuthenticated(true)
                .setTwoFactorAuthenticationRequired(true).setAccessToken("access-token").setRoles(List.of(role()));

        assertThat(viaJackson(basic)).isEqualTo(viaGson(basic));
        assertThat(viaJackson(oauth)).isEqualTo(viaGson(oauth));
        assertThat(viaJackson(basic).path("isTwoFactorAuthenticationRequired").asBoolean()).isTrue();
    }

    @Test
    void twoFactorResponsesMatchGson() throws Exception {
        ZonedDateTime time = ZonedDateTime.of(2026, 11, 9, 10, 11, 12, 123000000, ZoneId.of("Asia/Kolkata"));
        OTPDeliveryMethod delivery = new OTPDeliveryMethod().setName("email").setTarget("o***@example.org");
        OTPMetadata metadata = new OTPMetadata().setDeliveryMethod(delivery).setRequestTime(time).setTokenLiveTimeInSec(300)
                .setExtendedAccessToken(true);
        AccessTokenData token = new AccessTokenData().setToken("token").setValidFrom(time).setValidTo(time.plusMinutes(5));

        assertThat(viaJackson(List.of(delivery))).isEqualTo(viaGson(List.of(delivery)));
        assertThat(viaJackson(metadata)).isEqualTo(viaGson(metadata));
        assertThat(viaJackson(token)).isEqualTo(viaGson(token));
        assertThat(viaJackson(token).path("validFrom").asLong()).isEqualTo(time.toInstant().toEpochMilli());
    }

    @Test
    void twoFactorConfigurationMatchesGson() throws Exception {
        Map<String, Object> configuration = new HashMap<>();
        configuration.put("otp-delivery-email-enable", true);
        configuration.put("otp-token-length", 5);
        configuration.put("otp-delivery-sms-provider", null);
        assertThat(viaJackson(configuration)).isEqualTo(viaGson(configuration));
    }

    @Test
    void tenantOidcConfigurationMatchesGsonAndHidesTheSecret() throws Exception {
        TenantOidcConfig config = TenantOidcConfig.builder().tenantId("default").clientSecret("encrypted-secret")
                .providerType(OidcFederationType.GENERIC).issuerUri("https://issuer.example.org").clientId("client").enabled(true).build();
        TenantOidcConfigData data = TenantOidcConfigData.from(config);

        assertThat(viaJackson(data)).isEqualTo(viaGson(data));
        assertThat(mapper.writeValueAsString(data)).doesNotContain("clientSecret").doesNotContain("encrypted-secret");
        assertThat(viaJackson(Map.of())).isEqualTo(viaGson(Map.of()));
    }
}
