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
package org.apache.fineract.infrastructure.bulkimport.service;

import jakarta.ws.rs.core.Response;
import org.apache.fineract.infrastructure.bulkimport.data.LookupMode;

public interface BulkImportWorkbookPopulatorService {

    /**
     * Returns the bulk import template of the given entity type.
     *
     * @param lookupMode
     *            controls whether tenant-wide lookup sheets (clients, offices) and their in-sheet dropdown/VLOOKUP
     *            machinery are embedded in the template (see {@link LookupMode}). Honoured by templates that opt in
     *            (loan repayment); ignored by the rest.
     */
    Response getTemplate(String entityType, Long officeId, Long staffId, String dateFormat, LookupMode lookupMode);

    default Response getTemplate(String entityType, Long officeId, Long staffId, String dateFormat) {
        return getTemplate(entityType, officeId, staffId, dateFormat, LookupMode.INCLUDE);
    }
}
