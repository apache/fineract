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
package org.apache.fineract.infrastructure.documentmanagement.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.ws.rs.core.MediaType;
import java.io.ByteArrayInputStream;
import org.apache.fineract.command.core.CommandDispatcher;
import org.apache.fineract.infrastructure.contentstore.detector.ContentDetectorManager;
import org.apache.fineract.infrastructure.documentmanagement.command.DocumentUpdateCommand;
import org.apache.fineract.infrastructure.documentmanagement.data.DocumentUpdateRequest;
import org.apache.fineract.infrastructure.documentmanagement.data.DocumentUpdateResponse;
import org.apache.fineract.infrastructure.documentmanagement.service.DocumentReadPlatformService;
import org.glassfish.jersey.media.multipart.FormDataBodyPart;
import org.glassfish.jersey.media.multipart.FormDataContentDisposition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DocumentApiResourceTest {

    @Mock
    private DocumentReadPlatformService documentReadPlatformService;
    @Mock
    private FileUploadValidator fileUploadValidator;
    @Mock
    private ContentDetectorManager contentDetectorManager;
    @Mock
    private CommandDispatcher dispatcher;
    @Captor
    private ArgumentCaptor<DocumentUpdateCommand> commandCaptor;

    private DocumentApiResource underTest;

    @BeforeEach
    void setUp() {
        underTest = new DocumentApiResource(documentReadPlatformService, fileUploadValidator, contentDetectorManager, dispatcher);
        when(dispatcher.dispatch(any(DocumentUpdateCommand.class)))
                .thenReturn(() -> DocumentUpdateResponse.builder().resourceId(5L).build());
    }

    @Test
    void updateDocumentSendsTheNameTypeAndSizeOfTheNewFile() {
        final var fileDetails = FormDataContentDisposition.name("file").fileName("new.pdf").build();
        final var filePart = new FormDataBodyPart("file", "content", MediaType.valueOf("application/pdf"));

        underTest.updateDocument("clients", 7L, 5L, 123L, new ByteArrayInputStream(new byte[] { 1 }), fileDetails, filePart, null, null,
                null, null);

        final var request = dispatchedRequest();
        assertEquals("new.pdf", request.getFileName());
        assertEquals("application/pdf", request.getType());
        assertEquals(123L, request.getSize());
    }

    @Test
    void updateDocumentWithoutAFileSendsNoFileDetails() {
        underTest.updateDocument("clients", 7L, 5L, 123L, null, null, null, null, "new description", null, null);

        final var request = dispatchedRequest();
        assertEquals("new description", request.getDescription());
        assertNull(request.getFileName());
        assertNull(request.getType());
        assertNull(request.getSize());
    }

    private DocumentUpdateRequest dispatchedRequest() {
        verify(dispatcher).dispatch(commandCaptor.capture());
        return commandCaptor.getValue().getPayload();
    }
}
