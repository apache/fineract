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
package org.apache.fineract.test.stepdef.reporting;

import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.util.List;
import org.apache.fineract.client.models.PostReportMailingJobsResponse;

/**
 * The report mailing job calls for which the generated client does not match the server: its create request has no
 * {@code emailAttachmentFileFormatId}, which is mandatory, it reads the date times, which are epoch milliseconds, as
 * seconds, and its run history is a single entry instead of a page.
 */
@Headers({ "Accept: application/json", "Content-Type: application/json" })
public interface ReportMailingJobApi {

    @RequestLine("POST /v1/reportmailingjobs")
    PostReportMailingJobsResponse createReportMailingJob(CreateRequest request);

    @RequestLine("GET /v1/reportmailingjobs/{reportMailingJobId}")
    ReportMailingJob retrieveReportMailingJob(@Param("reportMailingJobId") Long reportMailingJobId);

    @RequestLine("GET /v1/reportmailingjobrunhistory?reportMailingJobId={reportMailingJobId}")
    RunHistoryPage retrieveRunHistory(@Param("reportMailingJobId") Long reportMailingJobId);

    record CreateRequest(String name, String startDateTime, String recurrence, Long stretchyReportId, String stretchyReportParamMap,
            String emailRecipients, String emailSubject, String emailMessage, Integer emailAttachmentFileFormatId, Boolean isActive,
            String dateFormat, String locale) {
    }

    record ReportMailingJob(Boolean isActive, Integer numberOfRuns, Long nextRunDateTime) {
    }

    record RunHistoryPage(List<RunHistoryEntry> pageItems) {
    }

    record RunHistoryEntry(Long reportMailingJobId, String status) {
    }
}
