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
package org.apache.fineract.portfolio.loanaccount.service;

import static io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.TRUE;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.annotation.AlternativeOperationId;
import org.apache.fineract.infrastructure.core.boot.FineractProfiles;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanConfigurationDetailsMapper;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
@Profile(FineractProfiles.TEST)
@Component
@Path("v1/internal/loan/progressive")
@Tag(name = "Progressive Loan", description = "internal loan testing API. This API should be disabled in production!!!")
public class InternalProgressiveLoanApiResource implements InitializingBean {

    private static final String OUTDATED_MODEL_VERSION = "0";

    private final LoanRepositoryWrapper loanRepository;
    private final InterestScheduleModelRepositoryWrapper writePlatformService;
    private final InterestScheduleModelRepositoryWrapper interestScheduleModelRepositoryWrapper;
    private final LoanScheduleService loanScheduleService;
    private final LoanMeetingCalendarService loanMeetingCalendarService;
    private final ProgressiveLoanInterestScheduleModelParserService modelParser;

    @Override
    @SuppressFBWarnings("SLF4J_SIGN_ONLY_FORMAT")
    public void afterPropertiesSet() throws Exception {
        log.warn("------------------------------------------------------------");
        log.warn("                                                            ");
        log.warn("DO NOT USE THIS IN PRODUCTION!");
        log.warn("Internal client services mode is enabled");
        log.warn("DO NOT USE THIS IN PRODUCTION!");
        log.warn("                                                            ");
        log.warn("------------------------------------------------------------");
    }

    @GET
    @Produces({ MediaType.APPLICATION_JSON })
    @Path("{loanId}/model")
    @Operation(summary = "Fetch ProgressiveLoanInterestScheduleModel", operationId = "retrieveOneInternalProgressiveLoan", description = "DO NOT USE THIS IN PRODUCTION!")
    @ApiResponse(responseCode = "200", description = "Progressive loan interest schedule model", content = @Content(schema = @Schema(type = "object", additionalProperties = TRUE)))
    @AlternativeOperationId("fetchModel")
    public String fetchModel(@PathParam("loanId") @Parameter(description = "loanId") final long loanId) {
        final Loan loan = loanRepository.findOneWithNotFoundDetection(loanId);
        if (!loan.isProgressiveSchedule()) {
            throw new IllegalArgumentException("The loan is not progressive.");
        }
        final ILoanConfigurationDetails loanConfigurationDetails = LoanConfigurationDetailsMapper.map(loan, loanMeetingCalendarService);
        return writePlatformService.readProgressiveLoanInterestScheduleModel(loanId, loanConfigurationDetails,
                loan.getLoanProductRelatedDetail().getInstallmentAmountInMultiplesOf()).map(modelParser::toJson).orElse(null);
    }

    private ProgressiveLoanInterestScheduleModel reprocessTransactionsAndGetModel(final Loan loan) {
        loanScheduleService.regenerateScheduleWithReprocessingTransactions(loan);
        return interestScheduleModelRepositoryWrapper.extractModel(interestScheduleModelRepositoryWrapper.findOneByLoan(loan)).get();
    }

    @POST
    @Path("{loanId}/model")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Update and Save ProgressiveLoanInterestScheduleModel", operationId = "updateInternalProgressiveLoan", description = "DO NOT USE THIS IN PRODUCTION!")
    @ApiResponse(responseCode = "200", description = "Progressive loan interest schedule model", content = @Content(schema = @Schema(type = "object", additionalProperties = TRUE)))
    @AlternativeOperationId("updateModel")
    @Transactional
    public String updateModel(@PathParam("loanId") @Parameter(description = "loanId") final long loanId) {
        final Loan loan = loanRepository.findOneWithNotFoundDetection(loanId);
        if (!loan.isProgressiveSchedule()) {
            throw new IllegalArgumentException("The loan is not progressive.");
        }
        final ProgressiveLoanInterestScheduleModel model = reprocessTransactionsAndGetModel(loan);

        return modelParser.toJson(writePlatformService.writeInterestScheduleModel(loan, model));
    }

    @POST
    @Path("{loanId}/model/outdate")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Mark the saved ProgressiveLoanInterestScheduleModel as made by an older model version", operationId = "outdateInternalProgressiveLoan", description = "DO NOT USE THIS IN PRODUCTION!")
    @Transactional
    public Long outdateModel(@PathParam("loanId") @Parameter(description = "loanId") final long loanId) {
        writePlatformService.findOneByLoanId(loanId).orElseThrow().setJsonModelVersion(OUTDATED_MODEL_VERSION);
        return loanId;
    }

    @DELETE
    @Path("{loanId}/model")
    @Produces({ MediaType.APPLICATION_JSON })
    @Operation(summary = "Delete ProgressiveLoanInterestScheduleModel By Loan ID", operationId = "deleteInternalProgressiveLoan", description = "DO NOT USE THIS IN PRODUCTION!")
    @Transactional
    public Long deleteModel(@PathParam("loanId") @Parameter(description = "loanId") long loanId) {
        return writePlatformService.removeByLoanId(loanId);
    }
}
