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

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaFieldAccess;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.properties.HasAnnotations;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The SQLQueryFactory bean (JdbcConfig) gets its connections from SpringConnectionProvider, which refuses to hand out a
 * connection outside a Spring managed transaction. A public method that reaches a SQLQueryFactory field, directly or
 * through other methods of the same class, must therefore be transactional itself: calls inside the same class do not
 * go through the Spring proxy, so an annotation on a helper does not help.
 */
class SqlQueryFactoryTransactionalConventionTest {

    private static final String BASE = "org.apache.fineract";

    private static final String SQL_QUERY_FACTORY = "com.querydsl.sql.SQLQueryFactory";

    private static final List<String> TRANSACTIONAL = List.of("org.springframework.transaction.annotation.Transactional",
            "jakarta.transaction.Transactional");

    /**
     * Spring calls these on the bean itself, not through the transactional proxy, so an annotation would have no
     * effect. They have to open a transaction programmatically, for example with a TransactionTemplate.
     */
    private static final List<String> LIFECYCLE_ANNOTATIONS = List.of("org.springframework.context.annotation.Bean",
            "jakarta.annotation.PostConstruct");

    private static final String INITIALIZING_BEAN = "org.springframework.beans.factory.InitializingBean";

    /**
     * A row mapper runs inside the query of the method that uses it, so that method is the one that needs the
     * transaction.
     */
    private static final String ROW_MAPPER = "org.springframework.jdbc.core.RowMapper";

    /**
     * Known exceptions. Their callers may catch the exception they throw and keep using the transaction, which a
     * participating @Transactional would mark rollback-only. Each one is pinned by a database test:
     * GlobalConfigurationProductExistenceDatabaseTest and LoanArrearsAgeingUpdateHandlerDatabaseTest.
     */
    private static final Set<String> RUN_IN_THE_CALLERS_TRANSACTION = Set.of(
            "org.apache.fineract.infrastructure.configuration.service.GlobalConfigurationPropertyUpdateService.update",
            "org.apache.fineract.portfolio.loanaccount.jobs.updateloanarrearsageing.LoanArrearsAgeingUpdateHandler.updateLoanArrearsAgeingDetails");

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS).importPackages(BASE);
    }

    @Test
    void publicMethodsUsingSqlQueryFactoryMustBeTransactional() {
        ArchRuleDefinition.classes().that(readASqlQueryFactoryField()).should(runSqlQueryFactoryQueriesInATransaction()).check(classes);
    }

    private static DescribedPredicate<JavaClass> readASqlQueryFactoryField() {
        return new DescribedPredicate<>("read a SQLQueryFactory field") {

            @Override
            public boolean test(JavaClass javaClass) {
                return javaClass.getFieldAccessesFromSelf().stream()
                        .anyMatch(SqlQueryFactoryTransactionalConventionTest::readsQueryFactory);
            }
        };
    }

    private static ArchCondition<JavaClass> runSqlQueryFactoryQueriesInATransaction() {
        return new ArchCondition<>("run their SQLQueryFactory queries in a transaction") {

            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                if (isTransactional(javaClass) || javaClass.isAssignableTo(ROW_MAPPER)) {
                    return;
                }
                for (JavaMethod method : javaClass.getMethods()) {
                    if (isEntryPoint(method) && reachesQueryFactory(method) && !isTransactional(method)) {
                        events.add(SimpleConditionEvent.violated(method,
                                method.getFullName() + " uses SQLQueryFactory but is not annotated with @Transactional"));
                    }
                }
            }
        };
    }

    private static boolean readsQueryFactory(JavaFieldAccess access) {
        return access.getAccessType() == JavaFieldAccess.AccessType.GET
                && SQL_QUERY_FACTORY.equals(access.getTarget().getRawType().getName());
    }

    private static boolean isEntryPoint(JavaMethod method) {
        Set<JavaModifier> modifiers = method.getModifiers();
        return modifiers.contains(JavaModifier.PUBLIC) && !modifiers.contains(JavaModifier.STATIC)
                && !modifiers.contains(JavaModifier.SYNTHETIC) && !modifiers.contains(JavaModifier.BRIDGE) && !isLifecycleCallback(method)
                && !RUN_IN_THE_CALLERS_TRANSACTION.contains(method.getOwner().getName() + "." + method.getName());
    }

    private static boolean isLifecycleCallback(JavaMethod method) {
        if (LIFECYCLE_ANNOTATIONS.stream().anyMatch(method::isAnnotatedWith)) {
            return true;
        }
        return "afterPropertiesSet".equals(method.getName()) && method.getRawParameterTypes().isEmpty()
                && method.getOwner().isAssignableTo(INITIALIZING_BEAN);
    }

    /**
     * Follows calls to methods of the same class, as those run in whatever transaction the entry point has.
     */
    private static boolean reachesQueryFactory(JavaMethod entryPoint) {
        JavaClass owner = entryPoint.getOwner();
        Set<JavaCodeUnit> visited = new HashSet<>();
        Deque<JavaCodeUnit> toVisit = new ArrayDeque<>(List.of(entryPoint));
        while (!toVisit.isEmpty()) {
            JavaCodeUnit codeUnit = toVisit.pop();
            if (!visited.add(codeUnit)) {
                continue;
            }
            if (codeUnit.getFieldAccesses().stream().anyMatch(SqlQueryFactoryTransactionalConventionTest::readsQueryFactory)) {
                return true;
            }
            for (JavaMethodCall call : codeUnit.getMethodCallsFromSelf()) {
                if (call.getTargetOwner().equals(owner)) {
                    call.getTarget().resolveMember().ifPresent(toVisit::push);
                }
            }
        }
        return false;
    }

    private static boolean isTransactional(JavaMethod method) {
        if (isAnnotatedTransactional(method)) {
            return true;
        }
        // An annotation on the interface method also applies to the implementation
        String[] parameterTypes = method.getRawParameterTypes().stream().map(JavaClass::getName).toArray(String[]::new);
        for (JavaClass type : method.getOwner().getAllRawInterfaces()) {
            Optional<JavaMethod> declared = type.tryGetMethod(method.getName(), parameterTypes);
            if (declared.isPresent() && isAnnotatedTransactional(declared.get())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isTransactional(JavaClass javaClass) {
        if (isAnnotatedTransactional(javaClass)) {
            return true;
        }
        for (JavaClass type : javaClass.getAllRawSuperclasses()) {
            if (isAnnotatedTransactional(type)) {
                return true;
            }
        }
        for (JavaClass type : javaClass.getAllRawInterfaces()) {
            if (isAnnotatedTransactional(type)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAnnotatedTransactional(HasAnnotations<?> element) {
        return TRANSACTIONAL.stream().anyMatch(name -> element.isAnnotatedWith(name) || element.isMetaAnnotatedWith(name));
    }
}
