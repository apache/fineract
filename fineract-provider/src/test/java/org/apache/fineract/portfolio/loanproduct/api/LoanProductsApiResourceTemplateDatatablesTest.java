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
package org.apache.fineract.portfolio.loanproduct.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.UriInfo;
import java.util.List;
import java.util.Set;
import org.apache.fineract.accounting.common.AccountingDropdownReadPlatformService;
import org.apache.fineract.accounting.producttoaccountmapping.service.ProductToGLAccountMappingReadPlatformService;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.annotation.PartialResponseParameters;
import org.apache.fineract.infrastructure.core.api.ApiRequestParameterHelper;
import org.apache.fineract.infrastructure.dataqueries.data.DatatableData;
import org.apache.fineract.infrastructure.dataqueries.data.EntityTables;
import org.apache.fineract.infrastructure.dataqueries.data.StatusEnum;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksReadService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.service.CurrencyReadPlatformService;
import org.apache.fineract.portfolio.charge.service.ChargeReadService;
import org.apache.fineract.portfolio.common.service.DropdownReadPlatformService;
import org.apache.fineract.portfolio.delinquency.service.DelinquencyReadPlatformService;
import org.apache.fineract.portfolio.floatingrates.service.FloatingRatesReadService;
import org.apache.fineract.portfolio.fund.service.FundReadPlatformService;
import org.apache.fineract.portfolio.loanproduct.data.LoanProductData;
import org.apache.fineract.portfolio.loanproduct.productmix.service.ProductMixReadPlatformService;
import org.apache.fineract.portfolio.loanproduct.service.LoanDropdownReadPlatformService;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.portfolio.paymenttype.service.PaymentTypeReadService;
import org.apache.fineract.portfolio.rate.service.RateReadService;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings("unchecked")
class LoanProductsApiResourceTemplateDatatablesTest {

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private AppUser appUser;
    @Mock
    private LoanProductReadPlatformService loanProductReadPlatformService;
    @Mock
    private EntityDatatableChecksReadService entityDatatableChecksReadService;
    @Mock
    private UriInfo uriInfo;
    @Mock
    private ContainerRequestContext requestContext;

    private LoanProductsApiResource resource;

    @BeforeEach
    void setUp() {
        resource = new LoanProductsApiResource(context, loanProductReadPlatformService, mock(ChargeReadService.class),
                mock(CurrencyReadPlatformService.class), mock(FundReadPlatformService.class), mock(ApiRequestParameterHelper.class),
                mock(LoanDropdownReadPlatformService.class), mock(PortfolioCommandSourceWritePlatformService.class),
                mock(ProductToGLAccountMappingReadPlatformService.class), mock(AccountingDropdownReadPlatformService.class),
                mock(ProductMixReadPlatformService.class), mock(DropdownReadPlatformService.class), mock(PaymentTypeReadService.class),
                mock(FloatingRatesReadService.class), mock(RateReadService.class), mock(ConfigurationDomainService.class),
                mock(DelinquencyReadPlatformService.class), mock(CodeValueReadPlatformService.class), entityDatatableChecksReadService);
    }

    private void stubDefaultTemplateContext() {
        when(context.authenticatedUser()).thenReturn(appUser);
        when(loanProductReadPlatformService.retrieveNewLoanProductDetails())
                .thenReturn(LoanProductData.sensibleDefaultsForNewLoanProductCreation());
    }

    @Test
    void templateCarriesTheLoanProductCreateCheckDatatables() {
        stubDefaultTemplateContext();
        final List<DatatableData> createCheckDatatables = List
                .of(DatatableData.create("m_product_loan", "dt_loan_product_extra", null, List.of()));
        when(entityDatatableChecksReadService.retrieveTemplates(StatusEnum.CREATE.getValue(), EntityTables.LOAN_PRODUCT.getName(), null))
                .thenReturn(createCheckDatatables);

        final LoanProductData result = (LoanProductData) resource.retrieveTemplate(uriInfo, false, requestContext);

        assertEquals(createCheckDatatables, result.getDatatables());
    }

    @Test
    void templateHasNoDatatablesWhenNoCreateCheckExists() {
        stubDefaultTemplateContext();
        when(entityDatatableChecksReadService.retrieveTemplates(StatusEnum.CREATE.getValue(), EntityTables.LOAN_PRODUCT.getName(), null))
                .thenReturn(null);

        final LoanProductData result = (LoanProductData) resource.retrieveTemplate(uriInfo, false, requestContext);

        assertNull(result.getDatatables());
    }

    @Test
    void partialResponseParametersIncludeDatatables() {
        final PartialResponseParameters annotation = LoanProductsApiResource.class.getAnnotation(PartialResponseParameters.class);
        assertNotNull(annotation);
        assertTrue(Set.of(annotation.value()).contains("datatables"));
    }
}
