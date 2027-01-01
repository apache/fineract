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

import static org.apache.http.HttpStatus.SC_INTERNAL_SERVER_ERROR;

import jakarta.persistence.PersistenceException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.sql.SQLException;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;

class DefaultExceptionMapperTest {

    @Test
    public void testDefaultExceptionMapper() {
        DefaultExceptionMapper defaultExceptionMapper = new DefaultExceptionMapper();
        Response response = defaultExceptionMapper.toResponse(new RuntimeException("error happened"));
        Assertions.assertEquals(9999, defaultExceptionMapper.errorCode());

        Assertions.assertEquals(Map.of("Exception", "error happened"), response.getEntity());
        Assertions.assertEquals(SC_INTERNAL_SERVER_ERROR, response.getStatus());
        Assertions.assertEquals(MediaType.APPLICATION_JSON, response.getMediaType().toString());
    }

    @ParameterizedTest
    @MethodSource("databaseErrors")
    void databaseErrorsHaveAFixedText(final RuntimeException exception) {
        final Response response = new DefaultExceptionMapper().toResponse(exception);

        Assertions.assertEquals(Map.of("Exception", DefaultExceptionMapper.DATABASE_ERROR), response.getEntity());
        Assertions.assertEquals(SC_INTERNAL_SERVER_ERROR, response.getStatus());
    }

    static Stream<RuntimeException> databaseErrors() {
        final SQLException cause = new SQLException("value too long: stored value");
        return Stream.of(new DataIntegrityViolationException("could not execute: stored value", cause),
                new JpaSystemException(new PersistenceException("stored value", cause)), new PersistenceException("stored value", cause),
                new IllegalStateException(cause), new RuntimeException(new IllegalStateException(cause)));
    }
}
