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

import jakarta.ws.rs.core.UriInfo;
import java.util.Collection;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.portfolio.loanaccount.data.LoanChargeData;

public interface LoanChargesApi {

    Collection<LoanChargeData> retrieveAllLoanCharges(Long loanId, UriInfo uriInfo);

    Collection<LoanChargeData> retrieveAllLoanCharges(String loanExternalId, UriInfo uriInfo);

    LoanChargeData retrieveLoanCharge(Long loanId, Long loanChargeId, UriInfo uriInfo);

    LoanChargeData retrieveLoanCharge(Long loanId, String loanChargeExternalId, UriInfo uriInfo);

    LoanChargeData retrieveLoanCharge(String loanExternalId, Long loanChargeId, UriInfo uriInfo);

    LoanChargeData retrieveLoanCharge(String loanExternalId, String loanChargeExternalId, UriInfo uriInfo);

    CommandProcessingResult executeLoanCharge(Long loanId, String commandParam, String apiRequestBodyAsJson);

    CommandProcessingResult executeLoanCharge(String loanExternalId, String commandParam, String apiRequestBodyAsJson);

    CommandProcessingResult executeLoanCharge(Long loanId, Long loanChargeId, String commandParam, String apiRequestBodyAsJson);

    CommandProcessingResult executeLoanCharge(Long loanId, String loanChargeExternalId, String commandParam, String apiRequestBodyAsJson);

    CommandProcessingResult executeLoanCharge(String loanExternalId, Long loanChargeId, String commandParam, String apiRequestBodyAsJson);

    CommandProcessingResult executeLoanCharge(String loanExternalId, String loanChargeExternalId, String commandParam,
            String apiRequestBodyAsJson);
}
