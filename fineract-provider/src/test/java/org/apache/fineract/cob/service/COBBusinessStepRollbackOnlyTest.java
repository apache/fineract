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
package org.apache.fineract.cob.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.TreeMap;
import org.apache.fineract.cob.COBBusinessStep;
import org.apache.fineract.cob.COBBusinessStepService;
import org.apache.fineract.cob.COBBusinessStepServiceImpl;
import org.apache.fineract.cob.domain.BatchBusinessStepRepository;
import org.apache.fineract.cob.exceptions.BusinessStepException;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.SmartTransactionObject;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A business step that catches the failure of a nested transactional call leaves the chunk transaction rollback-only.
 * The step has to fail then, or the account is counted as written and silently rolled back.
 */
class COBBusinessStepRollbackOnlyTest {

    private final InMemoryTransactionManager transactionManager = new InMemoryTransactionManager();
    private final ApplicationContext applicationContext = mock(ApplicationContext.class);
    private final ReloaderService reloaderService = mock(ReloaderService.class);
    private final ConfigurationDomainService configurationDomainService = mock(ConfigurationDomainService.class);
    @SuppressWarnings("unchecked")
    private final COBBusinessStep<Loan> businessStep = mock(COBBusinessStep.class);
    private final Loan loan = mock(Loan.class);
    private COBBusinessStepService service;

    @BeforeEach
    void setUp() {
        COBBusinessStepServiceImpl target = new COBBusinessStepServiceImpl(mock(BatchBusinessStepRepository.class), applicationContext,
                mock(ListableBeanFactory.class), mock(BusinessEventNotifierService.class), configurationDomainService, reloaderService);
        ProxyFactory proxyFactory = new ProxyFactory(target);
        TransactionInterceptor transactionInterceptor = new TransactionInterceptor();
        transactionInterceptor.setTransactionManager(transactionManager);
        transactionInterceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        proxyFactory.addAdvice(transactionInterceptor);
        service = (COBBusinessStepService) proxyFactory.getProxy();
        when(configurationDomainService.isCOBBulkEventEnabled()).thenReturn(false);
        when(reloaderService.reload(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(applicationContext.getBean("swallowingStep")).thenReturn(businessStep);
        when(businessStep.getEnumStyledName()).thenReturn("SWALLOWING_STEP");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aStepThatSwallowsANestedTransactionalFailureFails() {
        when(businessStep.execute(loan)).thenAnswer(invocation -> {
            try {
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    throw new IllegalStateException("nested failure");
                });
            } catch (IllegalStateException swallowed) {
                // the step logs and carries on
            }
            return loan;
        });

        assertThatThrownBy(() -> service.run(executionMap(), loan)).isInstanceOf(BusinessStepException.class)
                .rootCause().hasMessageContaining("SWALLOWING_STEP").hasMessageContaining("marked the transaction for rollback");
        assertThat(transactionManager.rolledBack).isTrue();
    }

    @Test
    void aStepThatLeavesTheTransactionUsableSucceeds() {
        when(businessStep.execute(loan)).thenReturn(loan);

        assertThat(service.run(executionMap(), loan)).isSameAs(loan);
        assertThat(transactionManager.rolledBack).isFalse();
    }

    @Test
    void aStepRunWithoutATransactionIsNotChecked() {
        COBBusinessStepServiceImpl withoutProxy = new COBBusinessStepServiceImpl(mock(BatchBusinessStepRepository.class),
                applicationContext, mock(ListableBeanFactory.class), mock(BusinessEventNotifierService.class), configurationDomainService,
                reloaderService);
        when(businessStep.execute(loan)).thenReturn(loan);

        assertThat(withoutProxy.run(executionMap(), loan)).isSameAs(loan);
    }

    private static TreeMap<Long, String> executionMap() {
        TreeMap<Long, String> executionMap = new TreeMap<>();
        executionMap.put(1L, "swallowingStep");
        return executionMap;
    }

    /** One transaction at a time, which a failing participant marks rollback-only like a real JPA transaction. */
    private static final class InMemoryTransactionManager extends AbstractPlatformTransactionManager {

        private static final long serialVersionUID = 1L;

        private transient Transaction current;
        private boolean rolledBack;

        @Override
        protected Object doGetTransaction() {
            return current == null ? new Transaction() : current;
        }

        @Override
        protected boolean isExistingTransaction(Object transaction) {
            return transaction == current;
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            current = (Transaction) transaction;
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            current = null;
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            rolledBack = true;
            current = null;
        }

        @Override
        protected void doSetRollbackOnly(DefaultTransactionStatus status) {
            ((Transaction) status.getTransaction()).rollbackOnly = true;
        }

        private static final class Transaction implements SmartTransactionObject {

            private boolean rollbackOnly;

            @Override
            public boolean isRollbackOnly() {
                return rollbackOnly;
            }

            @Override
            public void flush() {}
        }
    }
}
