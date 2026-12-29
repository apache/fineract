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
package org.apache.fineract.portfolio.loanaccount.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.charge.exception.LoanChargeNotFoundException;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeAmortizationSchedule;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeCombinedAmortizationSchedule;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeDetails;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanReadPlatformService;
import org.springframework.stereotype.Component;

@Path("/v1/loans")
@Component
@Tag(name = "Loan Deferred Charges", description = "Deferred charge balances and amortization schedules")
@RequiredArgsConstructor
public class LoanDeferredChargeApiResource {

    private static final String RESOURCE_NAME_FOR_PERMISSIONS = "LOAN";
    private final PlatformSecurityContext context;
    private final LoanDeferredChargeReadPlatformService loanDeferredChargeReadPlatformService;
    private final LoanReadPlatformService loanReadPlatformService;
    private final LoanChargeReadPlatformService loanChargeReadPlatformService;

    @Path("/{loanId}/deferred-charges")
    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Fetch deferred charge balances for a loan", operationId = "fetchDeferredChargeDetails")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(array = @ArraySchema(schema = @Schema(implementation = LoanDeferredChargeDetails.class))))
    public List<LoanDeferredChargeDetails> fetchDeferredChargeDetails(
            @PathParam("loanId") @Parameter(description = "loanId") final Long loanId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME_FOR_PERMISSIONS);
        return loanDeferredChargeReadPlatformService.retrieveDeferredCharges(loanId);
    }

    @GET
    @Path("/external-id/{loanExternalId}/deferred-charges")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Fetch deferred charge balances for a loan by external ID", operationId = "fetchDeferredChargeDetailsByExternalId")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(array = @ArraySchema(schema = @Schema(implementation = LoanDeferredChargeDetails.class))))
    public List<LoanDeferredChargeDetails> fetchDeferredChargeDetailsByExternalId(
            @PathParam("loanExternalId") @Parameter(description = "loanExternalId", required = true) final String loanExternalId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME_FOR_PERMISSIONS);
        return loanDeferredChargeReadPlatformService.retrieveDeferredCharges(resolveLoanId(loanExternalId));
    }

    @Path("/{loanId}/deferred-charges/amortization-schedule")
    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Fetch the combined deferred charge amortization schedule for a loan", operationId = "fetchCombinedDeferredChargeAmortizationSchedule")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = LoanDeferredChargeCombinedAmortizationSchedule.class)))
    public LoanDeferredChargeCombinedAmortizationSchedule fetchCombinedDeferredChargeAmortizationSchedule(
            @PathParam("loanId") @Parameter(description = "loanId") final Long loanId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME_FOR_PERMISSIONS);
        return loanDeferredChargeReadPlatformService.retrieveCombinedAmortizationSchedule(loanId);
    }

    @GET
    @Path("/external-id/{loanExternalId}/deferred-charges/amortization-schedule")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Fetch the combined deferred charge amortization schedule for a loan by external ID", operationId = "fetchCombinedDeferredChargeAmortizationScheduleByExternalId")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = LoanDeferredChargeCombinedAmortizationSchedule.class)))
    public LoanDeferredChargeCombinedAmortizationSchedule fetchCombinedDeferredChargeAmortizationScheduleByExternalId(
            @PathParam("loanExternalId") @Parameter(description = "loanExternalId", required = true) final String loanExternalId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME_FOR_PERMISSIONS);
        return loanDeferredChargeReadPlatformService.retrieveCombinedAmortizationSchedule(resolveLoanId(loanExternalId));
    }

    @Path("/{loanId}/deferred-charges/{loanChargeId}/amortization-schedule")
    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Fetch the deferred charge amortization schedule for one loan charge", operationId = "fetchDeferredChargeAmortizationSchedule")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = LoanDeferredChargeAmortizationSchedule.class)))
    public LoanDeferredChargeAmortizationSchedule fetchDeferredChargeAmortizationSchedule(
            @PathParam("loanId") @Parameter(description = "loanId") final Long loanId,
            @PathParam("loanChargeId") @Parameter(description = "loanChargeId") final Long loanChargeId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME_FOR_PERMISSIONS);
        return loanDeferredChargeReadPlatformService.retrieveAmortizationSchedule(loanId, loanChargeId);
    }

    @GET
    @Path("/external-id/{loanExternalId}/deferred-charges/{loanChargeId}/amortization-schedule")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Fetch the deferred charge amortization schedule for one loan charge by loan external ID", operationId = "fetchDeferredChargeAmortizationScheduleByLoanExternalId")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = LoanDeferredChargeAmortizationSchedule.class)))
    public LoanDeferredChargeAmortizationSchedule fetchDeferredChargeAmortizationScheduleByLoanExternalId(
            @PathParam("loanExternalId") @Parameter(description = "loanExternalId", required = true) final String loanExternalId,
            @PathParam("loanChargeId") @Parameter(description = "loanChargeId") final Long loanChargeId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME_FOR_PERMISSIONS);
        return loanDeferredChargeReadPlatformService.retrieveAmortizationSchedule(resolveLoanId(loanExternalId), loanChargeId);
    }

    @Path("/{loanId}/deferred-charges/external-id/{loanChargeExternalId}/amortization-schedule")
    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Fetch the deferred charge amortization schedule for one loan charge by charge external ID", operationId = "fetchDeferredChargeAmortizationScheduleByChargeExternalId")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = LoanDeferredChargeAmortizationSchedule.class)))
    public LoanDeferredChargeAmortizationSchedule fetchDeferredChargeAmortizationScheduleByChargeExternalId(
            @PathParam("loanId") @Parameter(description = "loanId") final Long loanId,
            @PathParam("loanChargeExternalId") @Parameter(description = "loanChargeExternalId") final String loanChargeExternalId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME_FOR_PERMISSIONS);
        return loanDeferredChargeReadPlatformService.retrieveAmortizationSchedule(loanId, resolveLoanChargeId(loanChargeExternalId));
    }

    @GET
    @Path("/external-id/{loanExternalId}/deferred-charges/external-id/{loanChargeExternalId}/amortization-schedule")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Fetch the deferred charge amortization schedule by loan and charge external IDs", operationId = "fetchDeferredChargeAmortizationScheduleByExternalIds")
    @ApiResponse(responseCode = "200", description = "OK", content = @Content(schema = @Schema(implementation = LoanDeferredChargeAmortizationSchedule.class)))
    public LoanDeferredChargeAmortizationSchedule fetchDeferredChargeAmortizationScheduleByExternalIds(
            @PathParam("loanExternalId") @Parameter(description = "loanExternalId", required = true) final String loanExternalId,
            @PathParam("loanChargeExternalId") @Parameter(description = "loanChargeExternalId", required = true) final String loanChargeExternalId) {
        this.context.authenticatedUser().validateHasReadPermission(RESOURCE_NAME_FOR_PERMISSIONS);
        return loanDeferredChargeReadPlatformService.retrieveAmortizationSchedule(resolveLoanId(loanExternalId),
                resolveLoanChargeId(loanChargeExternalId));
    }

    private Long resolveLoanId(final String loanExternalId) {
        return loanReadPlatformService.getResolvedLoanId(ExternalIdFactory.produce(loanExternalId));
    }

    private Long resolveLoanChargeId(final String loanChargeExternalId) {
        final ExternalId externalId = ExternalIdFactory.produce(loanChargeExternalId);
        externalId.throwExceptionIfEmpty();
        final Long loanChargeId = loanChargeReadPlatformService.retrieveLoanChargeIdByExternalId(externalId);
        if (loanChargeId == null) {
            throw new LoanChargeNotFoundException(externalId);
        }
        return loanChargeId;
    }
}
