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
package org.apache.fineract.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.core.domain.FineractContext;
import org.apache.fineract.infrastructure.hooks.event.HookEvent;
import org.apache.fineract.infrastructure.hooks.event.HookPayloadRedactor;
import org.apache.fineract.infrastructure.security.data.TenantAuthenticationDetails;
import org.apache.fineract.infrastructure.security.filter.TenantAwareAuthenticationFilter;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Conventions for request credentials and tokens.
 */
class RequestCredentialConventionTest {

    private static final String BASE = "org.apache.fineract";
    private static final String CONTEXT_UTIL = "org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil";

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS).importPackages(BASE);
    }

    // The imported classes use much heap. All the test classes of this module run in one JVM, thus release them.
    @AfterAll
    static void releaseClasses() {
        classes = null;
    }

    @Test
    void callerCredentialsAreUsedOnlyWhereTheyAreAllowed() {
        ArchRuleDefinition.noClasses() //
                .that().doNotHaveFullyQualifiedName(CONTEXT_UTIL) //
                .and()
                .doNotHaveFullyQualifiedName("org.apache.fineract.infrastructure.security.filter.TenantAwareBasicAuthenticationFilter") //
                .and().doNotHaveFullyQualifiedName("org.apache.fineract.template.service.TemplateMergeServiceImpl") //
                .should().callMethodWhere(methodOf(CONTEXT_UTIL, Set.of("getAuthToken", "setAuthToken"))) //
                .because("request credentials are only read where they are needed") //
                .check(classes);
    }

    @Test
    void tokensAreParsedOnlyForIssuerResolution() {
        ArchRuleDefinition.noClasses() //
                .that().doNotHaveFullyQualifiedName("org.apache.fineract.infrastructure.security.filter.OidcTenantAwareFilter") //
                .and()
                .doNotHaveFullyQualifiedName(
                        "org.apache.fineract.infrastructure.security.config.DynamicJwtIssuerAuthenticationManagerResolver") //
                .should().callMethodWhere(methodOf("com.nimbusds.jwt.JWTParser", Set.of("parse"))) //
                .orShould().callMethodWhere(methodOf("com.nimbusds.jwt.SignedJWT", Set.of("parse", "getJWTClaimsSet"))) //
                .because("tokens are read through a JwtDecoder") //
                .check(classes);
    }

    @Test
    void noJvmWideAuthenticatorIsSet() {
        ArchRuleDefinition.noClasses() //
                .should().callMethodWhere(methodOf("java.net.Authenticator", Set.of("setDefault"))) //
                .because("authentication is set per connection") //
                .check(classes);
    }

    @Test
    void sharedContextHasNoCredentialFields() {
        assertThat(fieldNames(FineractContext.class)).noneMatch(RequestCredentialConventionTest::isCredentialName);
    }

    @Test
    void authenticationDetailsHaveNoCredentialFields() {
        assertThat(fieldNames(TenantAuthenticationDetails.class)).noneMatch(RequestCredentialConventionTest::isCredentialName);
    }

    @Test
    void tenantFilterReadsOnlyDecodedTokens() {
        ArchRuleDefinition.noClasses() //
                .that().areAssignableTo(TenantAwareAuthenticationFilter.class) //
                .should().dependOnClassesThat().haveFullyQualifiedName("com.nimbusds.jwt.JWTParser") //
                .because("the tenant of a bearer token is taken from the token decoded by the JwtDecoder") //
                .check(classes);
    }

    @Test
    void hookEventsMaskTheirPayload() {
        assertThat(classes.get(HookEvent.class).getMethodCallsFromSelf())
                .anyMatch(call -> call.getTargetOwner().isEquivalentTo(HookPayloadRedactor.class) && "redact".equals(call.getName()));
    }

    private static Stream<String> fieldNames(final Class<?> type) {
        return Arrays.stream(type.getDeclaredFields()).map(Field::getName).map(n -> n.toLowerCase(Locale.ROOT));
    }

    private static boolean isCredentialName(final String name) {
        return name.contains("auth") || name.contains("token") || name.contains("password") || name.contains("credential");
    }

    private static DescribedPredicate<JavaMethodCall> methodOf(final String owner, final Set<String> names) {
        return new DescribedPredicate<>("method " + names + " of " + owner) {

            @Override
            public boolean test(final JavaMethodCall call) {
                return owner.equals(call.getTargetOwner().getName()) && names.contains(call.getName());
            }
        };
    }
}
