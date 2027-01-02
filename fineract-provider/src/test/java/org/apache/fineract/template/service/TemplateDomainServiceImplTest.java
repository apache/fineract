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
package org.apache.fineract.template.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.template.data.TemplateCreateRequest;
import org.apache.fineract.template.data.TemplateData;
import org.apache.fineract.template.data.TemplateMapperData;
import org.apache.fineract.template.data.TemplateUpdateRequest;
import org.apache.fineract.template.domain.Template;
import org.apache.fineract.template.domain.TemplateEntity;
import org.apache.fineract.template.domain.TemplateRepository;
import org.apache.fineract.template.domain.TemplateType;
import org.apache.fineract.template.exception.TemplateTypeInvalidException;
import org.apache.fineract.template.mapper.TemplateMapper;
import org.apache.fineract.template.mapper.TemplateMapperDataMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TemplateDomainServiceImplTest {

    @Mock
    private TemplateRepository templateRepository;

    @Mock
    private TemplateMapper templateMapper;

    @Mock
    private TemplateMapperDataMapper templateMapperDataMapper;

    @InjectMocks
    private TemplateDomainServiceImpl service;

    @Test
    void getAllReturnsFullTemplateDataFromMapper() {
        Template template = new Template().setName("anvay");
        List<Template> templates = List.of(template);
        List<TemplateData> mappedTemplates = List.of(templateData());
        when(templateRepository.findAll()).thenReturn(templates);
        when(templateMapper.map(templates)).thenReturn(mappedTemplates);

        List<TemplateData> response = service.getAll();

        assertThat(response).isSameAs(mappedTemplates);
        assertThat(response.getFirst().getName()).isEqualTo("anvay");
        assertThat(response.getFirst().getEntity()).isEqualTo("loan");
        assertThat(response.getFirst().getType()).isEqualTo("Document");
        assertThat(response.getFirst().getText()).isEqualTo("<p>anything</p>");
        assertThat(response.getFirst().getMappers()).hasSize(1);
    }

    @Test
    void getAllByEntityAndTypeReturnsFullTemplateDataFromMapper() {
        Template template = new Template().setName("anvay");
        List<Template> templates = List.of(template);
        List<TemplateData> mappedTemplates = List.of(templateData());
        when(templateRepository.findByEntityAndType(TemplateEntity.LOAN, TemplateType.DOCUMENT)).thenReturn(templates);
        when(templateMapper.map(templates)).thenReturn(mappedTemplates);

        List<TemplateData> response = service.getAllByEntityAndType(TemplateEntity.LOAN, TemplateType.DOCUMENT);

        assertThat(response).isSameAs(mappedTemplates);
        assertThat(response.getFirst().getName()).isEqualTo("anvay");
        assertThat(response.getFirst().getEntity()).isEqualTo("loan");
        assertThat(response.getFirst().getType()).isEqualTo("Document");
    }

    @Test
    void createTemplateResolvesSmsByApiTypeId() {
        TemplateCreateRequest request = TemplateCreateRequest.builder().name("sms-template").entity(0).type(2).text("Hello").build();
        ArgumentCaptor<Template> templateCaptor = ArgumentCaptor.forClass(Template.class);

        service.createTemplate(request);

        verify(templateRepository).saveAndFlush(templateCaptor.capture());
        assertThat(templateCaptor.getValue().getType()).isEqualTo(TemplateType.SMS);
    }

    @Test
    void createTemplateResolvesDocumentByApiTypeId() {
        TemplateCreateRequest request = TemplateCreateRequest.builder().name("document-template").entity(0).type(0).text("Hello").build();
        ArgumentCaptor<Template> templateCaptor = ArgumentCaptor.forClass(Template.class);

        service.createTemplate(request);

        verify(templateRepository).saveAndFlush(templateCaptor.capture());
        assertThat(templateCaptor.getValue().getType()).isEqualTo(TemplateType.DOCUMENT);
    }

    @Test
    void createTemplateStoresMappers() {
        List<TemplateMapperData> mappers = List
                .of(TemplateMapperData.builder().mapperorder(0).mapperkey("client").mappervalue("clients/{{clientId}}").build());
        List<org.apache.fineract.template.domain.TemplateMapper> mapped = List
                .of(new org.apache.fineract.template.domain.TemplateMapper(0, "client", "clients/{{clientId}}"));
        when(templateMapperDataMapper.map(mappers)).thenReturn(mapped);
        TemplateCreateRequest request = TemplateCreateRequest.builder().name("template-with-mappers").entity(0).type(0)
                .text("Hello {{client.displayName}}").mappers(mappers).build();
        ArgumentCaptor<Template> templateCaptor = ArgumentCaptor.forClass(Template.class);

        service.createTemplate(request);

        verify(templateRepository).saveAndFlush(templateCaptor.capture());
        assertThat(templateCaptor.getValue().getMappers()).isSameAs(mapped);
    }

    @Test
    void createTemplateRejectsUnsupportedTypeId() {
        TemplateCreateRequest request = TemplateCreateRequest.builder().name("unsupported-template").entity(0).type(1).text("Hello")
                .build();

        assertThatThrownBy(() -> service.createTemplate(request)).isInstanceOf(TemplateTypeInvalidException.class);
    }

    @Test
    void createTemplateThrowsIllegalArgumentExceptionForUnknownEntityId() {
        TemplateCreateRequest request = TemplateCreateRequest.builder().name("unknown-entity-template").entity(99).type(2).text("Hello")
                .build();

        assertThatThrownBy(() -> service.createTemplate(request)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown template entity id: 99");
    }

    @Test
    void updateTemplateThrowsIllegalArgumentExceptionForUnknownEntityId() {
        Template template = new Template().setName("existing");
        when(templateRepository.findById(1L)).thenReturn(java.util.Optional.of(template));
        TemplateUpdateRequest request = TemplateUpdateRequest.builder().id(1L).name("updated").entity(99).type(2).text("Hello")
                .mappers(List.of()).build();

        assertThatThrownBy(() -> service.updateTemplate(request)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown template entity id: 99");
    }

    private TemplateData templateData() {
        return TemplateData.builder().id(2L).name("anvay").entity("loan").type("Document").text("<p>anything</p>")
                .mappers(List.of(TemplateMapperData.builder().mapperorder(0).mapperkey("loan")
                        .mappervalue("loans/{{loanId}}?associations=all&tenantIdentifier=default").build()))
                .build();
    }
}
