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
package org.apache.fineract.infrastructure.core.exceptionmapper;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.springframework.context.annotation.Scope;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.stereotype.Component;

/**
 * A sort property that the queried entity does not have is a mistake in the request, not a server error.
 */
@Provider
@Component
@Scope("singleton")
@Slf4j
public class PropertyReferenceExceptionMapper implements FineractExceptionMapper, ExceptionMapper<PropertyReferenceException> {

    @Override
    public Response toResponse(final PropertyReferenceException exception) {
        log.warn("Exception occurred", exception);
        final String code = "error.msg.input.validation";
        final String message = "Input validation error: sort property is not supported";
        return Response.status(Status.BAD_REQUEST)
                .entity(ApiGlobalErrorResponse.badClientRequest(code, message, List.of(ApiParameterError.generalError(code, message))))
                .type(MediaType.APPLICATION_JSON).build();
    }

    @Override
    public int errorCode() {
        return 2003;
    }
}
