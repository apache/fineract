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
package org.apache.fineract.infrastructure.dataqueries.service;

import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.ExternalId;

/** The response of a datatable entry write, with the same fields and value shapes as Gson wrote. */
public final class DatatableWriteResponseMapper {

    private DatatableWriteResponseMapper() {}

    public static Map<String, Object> toResponse(final CommandProcessingResult result) {
        final Map<String, Object> response = new LinkedHashMap<>();
        put(response, "commandId", result.getCommandId());
        put(response, "officeId", result.getOfficeId());
        put(response, "groupId", result.getGroupId());
        put(response, "clientId", result.getClientId());
        put(response, "loanId", result.getLoanId());
        put(response, "savingsId", result.getSavingsId());
        put(response, "resourceId", result.getResourceId());
        put(response, "subResourceId", result.getSubResourceId());
        put(response, "transactionId", result.getTransactionId());
        put(response, "changes", toChanges(result.rawChanges()));
        put(response, "creditBureauReportData", result.getCreditBureauReportData());
        put(response, "resourceIdentifier", result.getResourceIdentifier());
        put(response, "productId", result.getProductId());
        put(response, "gsimId", result.getGsimId());
        put(response, "glimId", result.getGlimId());
        put(response, "rollbackTransaction", result.getRollbackTransaction());
        put(response, "resourceExternalId", toValue(result.getResourceExternalId()));
        put(response, "subResourceExternalId", toValue(result.getSubResourceExternalId()));
        put(response, "loanExternalId", toValue(result.getLoanExternalId()));
        put(response, "subResources", result.getSubResources());
        return response;
    }

    private static Map<String, Object> toChanges(final Map<String, Object> changes) {
        if (changes == null) {
            return null;
        }
        final Map<String, Object> converted = new LinkedHashMap<>();
        changes.forEach((column, value) -> put(converted, column, GenericResultsetMapper.toGenericValue(value)));
        return converted;
    }

    private static String toValue(final ExternalId externalId) {
        return externalId == null || externalId.isEmpty() ? null : externalId.getValue();
    }

    private static void put(final Map<String, Object> target, final String key, final Object value) {
        if (value != null) {
            target.put(key, value);
        }
    }
}
