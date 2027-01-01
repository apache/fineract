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

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.cache.annotation.AnnotationCacheOperationSource;
import org.springframework.cache.interceptor.CacheEvictOperation;
import org.springframework.cache.interceptor.CacheOperation;

/**
 * Coding conventions for the keys of the caches, which all tenants share.
 */
class CacheKeyConventionTest {

    private static final String BASE = "org.apache.fineract";

    /** The caches of the tenants themselves. */
    private static final Set<String> TENANT_CACHES = Set.of("tenantsById");

    /** The value after the tenant is an office hierarchy, which always starts with a dot. */
    private static final Set<String> HIERARCHY_CACHES = Set.of("offices", "officesForDropdown");

    private static final Pattern VALUE_JOINED_TO_TENANT = Pattern
            .compile("getTenantIdentifier\\(\\)\\s*(\\.\\s*concat\\s*\\(|\\+)\\s*[^'\\s]");

    /** A key that a method builds in code. The method must return the elements of the key and not a joined text. */
    private static final Pattern KEY_METHOD = Pattern.compile("^T\\(([\\w.$]+)\\)\\.(\\w+)\\(#\\w+\\)$");

    @Test
    void cacheKeysKeepTheTenantApartFromTheValue() {
        final JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(BASE);
        final AnnotationCacheOperationSource source = new AnnotationCacheOperationSource(false);
        final List<String> violations = new ArrayList<>();
        int checked = 0;
        for (JavaClass javaClass : classes) {
            if (javaClass.getMethods().stream().noneMatch(CacheKeyConventionTest::hasCacheAnnotation)) {
                continue;
            }
            final Class<?> type = javaClass.reflect();
            for (Method method : type.getDeclaredMethods()) {
                final var operations = source.getCacheOperations(method, type);
                if (operations == null) {
                    continue;
                }
                for (CacheOperation operation : operations) {
                    if (operation instanceof CacheEvictOperation evict && evict.isCacheWide()) {
                        continue;
                    }
                    checked++;
                    if (TENANT_CACHES.containsAll(operation.getCacheNames()) || HIERARCHY_CACHES.containsAll(operation.getCacheNames())) {
                        continue;
                    }
                    if (!isTenantSafe(operation.getKey())) {
                        violations.add(method + ": " + operation.getKey());
                    }
                }
            }
        }
        assertThat(checked).as("number of cache keys found").isGreaterThan(50);
        assertThat(violations).as("cache keys must hold the tenant and the value as separate elements, such as {tenant, #id}").isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "#id", "T(x.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat(#username+'ubu')",
            "T(x.ThreadLocalContextUtil).getTenant().getTenantIdentifier() + #id",
            "T(x.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat(T(x.Y).z(#id))",
            "T(org.apache.fineract.architecture.CacheKeyConventionTest$JoinedKey).cacheKey(#id)", "T(x.Unknown).cacheKey(#id)" })
    void rejectsKeysThatTwoTenantsCanShare(final String key) {
        assertThat(isTenantSafe(key)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "{T(x.ThreadLocalContextUtil).getTenant().getTenantIdentifier(), #username}",
            "T(x.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat('ch')",
            "T(x.ThreadLocalContextUtil).getTenant().getTenantIdentifier()+'|otpTime'",
            "T(org.apache.fineract.infrastructure.security.utils.TableColumnReader).cacheKey(#tableName)" })
    void acceptsKeysOfOneTenant(final String key) {
        assertThat(isTenantSafe(key)).isTrue();
    }

    private static boolean isTenantSafe(final String key) {
        final Matcher keyMethod = KEY_METHOD.matcher(key);
        if (keyMethod.matches()) {
            return returnsAList(keyMethod.group(1), keyMethod.group(2));
        }
        return key.contains("getTenantIdentifier()") && !VALUE_JOINED_TO_TENANT.matcher(key).find();
    }

    private static boolean returnsAList(final String type, final String name) {
        try {
            final List<Method> methods = Arrays.stream(Class.forName(type).getDeclaredMethods())
                    .filter(method -> method.getName().equals(name)).toList();
            return !methods.isEmpty() && methods.stream().allMatch(method -> List.class.isAssignableFrom(method.getReturnType()));
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    static final class JoinedKey {

        private JoinedKey() {}

        static String cacheKey(final String id) {
            return "tenant_" + id;
        }
    }

    private static boolean hasCacheAnnotation(final JavaMethod method) {
        return method.getAnnotations().stream()
                .anyMatch(annotation -> annotation.getRawType().getPackageName().equals("org.springframework.cache.annotation"));
    }
}
