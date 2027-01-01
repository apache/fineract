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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings({ "unchecked", "rawtypes" })
public class WorkingCapitalLoanApplicationReadPlatformServiceImplFiltersTest {

    private static final Pageable PAGEABLE = PageRequest.of(0, 20);

    @Mock
    private WorkingCapitalLoanRepository repository;

    @InjectMocks
    private WorkingCapitalLoanApplicationReadPlatformServiceImpl service;

    private final Root<WorkingCapitalLoan> root = mock(Root.class);
    private final CriteriaQuery<?> query = mock(CriteriaQuery.class);
    private final CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class);
    private final Path<Object> externalIdPath = mock(Path.class);
    private final Path<Object> loanStatusPath = mock(Path.class);

    @BeforeEach
    void setUp() {
        lenient().when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        lenient().when(root.get("externalId")).thenReturn(externalIdPath);
        lenient().when(root.get("loanStatus")).thenReturn(loanStatusPath);
    }

    @Test
    public void listByExternalId_comparesTheExternalIdAttributeWithAnExternalIdValue() {
        buildSpecification(null, "WL-1", null).toPredicate(root, query, criteriaBuilder);

        verify(criteriaBuilder).equal(externalIdPath, new ExternalId("WL-1"));
    }

    @ParameterizedTest
    @CsvSource({ "ACTIVE, ACTIVE", "active, ACTIVE", "' Active ', ACTIVE", "submitted_and_pending_approval, SUBMITTED_AND_PENDING_APPROVAL",
            "Closed_Obligations_Met, CLOSED_OBLIGATIONS_MET" })
    public void listByStatus_comparesTheLoanStatusAttributeWithTheEnum_whateverTheCase(final String requested, final LoanStatus expected) {
        buildSpecification(null, null, requested).toPredicate(root, query, criteriaBuilder);

        verify(criteriaBuilder).equal(loanStatusPath, expected);
    }

    @Test
    public void listByExternalIdAndStatus_addsBothPredicates() {
        buildSpecification(null, "WL-1", "ACTIVE").toPredicate(root, query, criteriaBuilder);

        verify(criteriaBuilder).equal(externalIdPath, new ExternalId("WL-1"));
        verify(criteriaBuilder).equal(loanStatusPath, LoanStatus.ACTIVE);
        verify(criteriaBuilder).and(any(Predicate[].class));
    }

    @ParameterizedTest
    @CsvSource(value = { "NULL, NULL", "'', ''", "'  ', '  '" }, nullValues = "NULL")
    public void listWithBlankFilters_addsNoExternalIdOrStatusPredicate(final String externalId, final String status) {
        buildSpecification(null, externalId, status).toPredicate(root, query, criteriaBuilder);

        verifyNoInteractions(root);
        verify(criteriaBuilder, never()).equal(any(), any(Object.class));
    }

    @ParameterizedTest
    @CsvSource({ "NOT_A_STATUS", "ACTIV", "100" })
    public void listByUnknownStatus_isABadRequestOnTheStatusParameter(final String status) {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> service.retrieveAllPaged(PAGEABLE, null, null, status, null));

        assertThat(exception.getErrors()).hasSize(1);
        assertThat(exception.getErrors().get(0).getParameterName()).isEqualTo("status");
        assertThat(exception.getErrors().get(0).getUserMessageGlobalisationCode()).isEqualTo("validation.msg.wc.loan.status.invalid");
        verifyNoInteractions(repository);
    }

    private Specification<WorkingCapitalLoan> buildSpecification(final Long clientId, final String externalId, final String status) {
        when(criteriaBuilder.and(any(Predicate[].class))).thenReturn(mock(Predicate.class));
        service.retrieveAllPaged(PAGEABLE, clientId, externalId, status, null);
        final ArgumentCaptor<Specification<WorkingCapitalLoan>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(repository).findAll(captor.capture(), any(Pageable.class));
        return captor.getValue();
    }
}
