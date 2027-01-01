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
package org.apache.fineract.accounting.provisioning.constant;

public interface ProvisioningEntriesApiConstants {

    String JSON_DATE_PARAM = "date";

    String JSON_DATEFORMAT_PARAM = "dateFormat";

    String JSON_LOCALE_PARAM = "locale";

    String JSON_CREATEJOURNALENTRIES_PARAM = "createjournalentries";

    String JSON_APPROVED_ON_DATE_PARAM = "approvedOnDate";

    String JSON_REJECTED_ON_DATE_PARAM = "rejectedOnDate";

    String PROVISIONINGENTRY_PARAM = "provisioningentry";

    String ENTRIES_PARAM = "entries";

    String CREATE_JOURNAL_ENTRY = "createjournalentry";
    String RECREATE_PROVISION_IN_ENTRY = "recreateprovisioningentry";
    String APPROVE_PROVISIONING_ENTRY = "approveprovisioningentry";
    String REJECT_PROVISIONING_ENTRY = "rejectprovisioningentry";
    String UNDO_APPROVAL_PROVISIONING_ENTRY = "undoapprovalprovisioningentry";

}
