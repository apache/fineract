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
package org.apache.fineract.batch.command.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.core.UriInfo;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.RandomUtils;
import org.apache.fineract.batch.domain.BatchRequest;
import org.apache.fineract.batch.domain.BatchResponse;
import org.apache.fineract.infrastructure.dataqueries.api.DatatablesApiResource;
import org.apache.http.HttpStatus;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/**
 * Tests {GetDatatableEntryByQueryCommandStrategy}.
 */
public class GetDatatableEntryByQueryCommandStrategyTest {

    @Mock
    private UriInfo uriInfo;

    @Mock
    private DatatablesApiResource dataTableApiResource;

    @Test
    public void testExecuteWritesTheQueryResultAsJson() {
        MockitoAnnotations.openMocks(this);
        final GetDatatableEntryByQueryCommandStrategy subjectToTest = new GetDatatableEntryByQueryCommandStrategy(dataTableApiResource,
                new ObjectMapper());

        final BatchRequest request = new BatchRequest();
        request.setRequestId(RandomUtils.secure().randomLong());
        request.setRelativeUrl("datatables/dt_loan_xyz/query?columnFilter=a&valueFilter=b&resultColumns=c");
        request.setMethod(HttpMethod.GET);
        request.setReference(RandomUtils.secure().randomLong());
        request.setBody("{}");

        final Map<String, Object> row = new LinkedHashMap<>();
        row.put("c", "x");
        given(dataTableApiResource.queryValues(eq("dt_loan_xyz"), eq("a"), eq("b"), eq("c"), any(UriInfo.class))).willReturn(List.of(row));

        final BatchResponse response = subjectToTest.execute(request, uriInfo);

        assertEquals(HttpStatus.SC_OK, response.getStatusCode());
        assertEquals(request.getRequestId(), response.getRequestId());
        assertEquals("[{\"c\":\"x\"}]", response.getBody());
    }
}
