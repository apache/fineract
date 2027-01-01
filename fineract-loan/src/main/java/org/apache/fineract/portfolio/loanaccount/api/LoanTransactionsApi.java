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

import jakarta.validation.Valid;
import jakarta.ws.rs.core.UriInfo;
import org.apache.fineract.portfolio.loanaccount.api.request.ReAgePreviewRequest;
import org.apache.fineract.portfolio.loanaccount.data.LoanTransactionData;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.LoanScheduleData;

public interface LoanTransactionsApi {

    LoanTransactionData retrieveTransaction(Long loanId, Long transactionId, String fields, UriInfo uriInfo);

    LoanTransactionData retrieveTransactionByLoanExternalIdAndTransactionExternalId(String loanExternalId, String externalTransactionId,
            String fields, UriInfo uriInfo);

    String executeLoanTransaction(Long loanId, String commandParam, String apiRequestBodyAsJson);

    String executeLoanTransaction(String loanExternalId, String commandParam, String apiRequestBodyAsJson);

    String adjustLoanTransaction(Long loanId, Long transactionId, String apiRequestBodyAsJson, String commandParam);

    String adjustLoanTransaction(String loanExternalId, Long transactionId, String apiRequestBodyAsJson, String commandParam);

    String adjustLoanTransaction(Long loanId, String transactionExternalId, String apiRequestBodyAsJson, String commandParam);

    String adjustLoanTransaction(String loanExternalId, String transactionExternalId, String apiRequestBodyAsJson, String commandParam);

    LoanScheduleData previewReAgeSchedule(Long loanId, @Valid ReAgePreviewRequest reAgePreviewRequest);

    LoanScheduleData previewReAgeSchedule(String loanExternalId, @Valid ReAgePreviewRequest reAgePreviewRequest);
}
