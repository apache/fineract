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
package org.apache.fineract.cob.api;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import org.apache.fineract.cob.data.IsCatchUpRunningDTO;
import org.apache.fineract.cob.data.OldestCOBProcessedLoanDTO;
import org.apache.fineract.cob.service.COBCatchUpService;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;

public final class COBCatchUpExecutorHelper {

    static final String CATCH_UP_ALREADY_RUNNING_CODE = "error.msg.cob.catch.up.already.running";
    static final String CATCH_UP_ALREADY_RUNNING_MESSAGE = "A COB catch-up is already running%s. Wait for it to finish before starting another one.";

    private COBCatchUpExecutorHelper() {}

    public static Response executeLoanCOBCatchUp(COBCatchUpService loanCOBCatchUpService) {
        IsCatchUpRunningDTO catchUpRunning = loanCOBCatchUpService.isCatchUpRunning();
        if (catchUpRunning.isCatchUpRunning()) {
            return catchUpAlreadyRunning(catchUpRunning);
        }
        loanCOBCatchUpService.unlockHardLockedLoans();
        OldestCOBProcessedLoanDTO oldestCOBProcessedLoan = loanCOBCatchUpService.getOldestCOBProcessedLoan();

        if (oldestCOBProcessedLoan.getCobProcessedDate().equals(oldestCOBProcessedLoan.getCobBusinessDate())) {
            return Response.status(Response.Status.OK).build();
        }
        loanCOBCatchUpService.executeLoanCOBCatchUp();
        return Response.status(Response.Status.ACCEPTED).build();
    }

    private static Response catchUpAlreadyRunning(IsCatchUpRunningDTO catchUpRunning) {
        String processing = catchUpRunning.getProcessingDate() == null ? "" : " (processing " + catchUpRunning.getProcessingDate() + ")";
        String message = String.format(CATCH_UP_ALREADY_RUNNING_MESSAGE, processing);
        ApiGlobalErrorResponse body = ApiGlobalErrorResponse.badClientRequest(CATCH_UP_ALREADY_RUNNING_CODE, message,
                List.of(ApiParameterError.generalError(CATCH_UP_ALREADY_RUNNING_CODE, message)));
        return Response.status(Response.Status.BAD_REQUEST).entity(body).type(MediaType.APPLICATION_JSON).build();
    }
}
