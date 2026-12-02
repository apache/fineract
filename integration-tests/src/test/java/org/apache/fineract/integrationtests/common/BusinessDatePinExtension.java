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
package org.apache.fineract.integrationtests.common;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestInstanceFactoryContext;
import org.junit.jupiter.api.extension.TestInstancePreConstructCallback;

/**
 * Pins the business date before each top-level test class, see {@link BusinessDatePin}. Registered for every test
 * through {@code META-INF/services} and {@code junit-platform.properties}.
 * <p>
 * It pins before the test instance is built as well as before {@code @BeforeAll}, so that field initialisers of a
 * {@code PER_CLASS} test already see the new date. Nested classes share the pin of their enclosing class.
 */
public final class BusinessDatePinExtension implements TestInstancePreConstructCallback, BeforeAllCallback {

    private static final ExtensionContext.Namespace NAMESPACE = ExtensionContext.Namespace.create(BusinessDatePinExtension.class);

    @Override
    public void preConstructTestInstance(TestInstanceFactoryContext factoryContext, ExtensionContext context) {
        pinOnce(factoryContext.getTestClass(), context);
    }

    @Override
    public void beforeAll(ExtensionContext context) {
        pinOnce(context.getRequiredTestClass(), context);
    }

    private static void pinOnce(Class<?> testClass, ExtensionContext context) {
        Class<?> topLevelClass = testClass;
        while (topLevelClass.getEnclosingClass() != null) {
            topLevelClass = topLevelClass.getEnclosingClass();
        }
        context.getRoot().getStore(NAMESPACE).computeIfAbsent(topLevelClass.getName(), className -> {
            BusinessDatePin.repin();
            return Boolean.TRUE;
        });
    }
}
