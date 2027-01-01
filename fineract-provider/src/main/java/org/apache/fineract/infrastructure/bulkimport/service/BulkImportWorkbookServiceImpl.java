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

import static org.apache.fineract.query.QMDocument.mDocument;
import static org.apache.fineract.query.QMImportDocument.mImportDocument;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.bulkimport.data.BulkImportEvent;
import org.apache.fineract.infrastructure.bulkimport.data.GlobalEntityType;
import org.apache.fineract.infrastructure.bulkimport.data.ImportData;
import org.apache.fineract.infrastructure.bulkimport.domain.ImportDocument;
import org.apache.fineract.infrastructure.bulkimport.domain.ImportDocumentRepository;
import org.apache.fineract.infrastructure.bulkimport.importhandler.BulkImportTemplateLayout;
import org.apache.fineract.infrastructure.bulkimport.mapping.ImportDocumentMapper;
import org.apache.fineract.infrastructure.contentstore.util.ContentPipe;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.TransactionBoundApplicationEventPublisher;
import org.apache.fineract.infrastructure.documentmanagement.data.DocumentCreateRequest;
import org.apache.fineract.infrastructure.documentmanagement.data.DocumentCreateResponse;
import org.apache.fineract.infrastructure.documentmanagement.service.DocumentWritePlatformService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.poi.openxml4j.util.ZipArchiveFakeEntry;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.tika.Tika;
import org.apache.tika.io.TikaInputStream;
import org.glassfish.jersey.media.multipart.FormDataContentDisposition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
@Service
public class BulkImportWorkbookServiceImpl implements BulkImportWorkbookService {

    static final int MAX_FILE_NAME_LENGTH = 250;
    private static final Set<String> ACCEPTED_EXTENSIONS = Set.of("xls", "xlsx");
    private static final String FILE_PARAMETER = "file";

    private final TransactionBoundApplicationEventPublisher eventPublisher;
    private final PlatformSecurityContext securityContext;
    private final ImportDocumentRepository importDocumentRepository;
    private final DocumentWritePlatformService writePlatformService;
    private final SQLQueryFactory queryFactory;
    private final ContentPipe pipe;
    private final ImportDocumentMapper mapper;

    @Override
    public Long importWorkbook(String entity, InputStream inputStream, FormDataContentDisposition fileDetail, final String locale,
            final String dateFormat) {
        try {
            if (entity != null && inputStream != null && fileDetail != null && locale != null && dateFormat != null) {
                validateFileName(fileDetail.getFileName());
                final ByteArrayOutputStream baos = new ByteArrayOutputStream();
                inputStream.transferTo(baos);
                final byte[] bytes = baos.toByteArray();
                if (bytes.length == 0) {
                    throw invalidFile("error.msg.bulk.import.file.is.empty", "The file is empty.");
                }
                final InputStream clonedInputStream = new ByteArrayInputStream(bytes);
                final String fileType = detectFileType(bytes);
                if (!fileType.contains("msoffice") && !fileType.contains("application/vnd.ms-excel")
                        && !fileType.contains("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) {
                    throw unreadableWorkbook(null);
                }
                BulkImportFileSizeCheck.requireReadablePartSizes(bytes, ZipArchiveFakeEntry.getMaxEntrySize());
                final Workbook workbook = readWorkbook(clonedInputStream);
                // The workbook goes to BulkImportEventListener with the event, and that is what closes it once the
                // import is done. Until the event is away this method still owns it, so every way out of here closes
                // it: a POI workbook holds an OPC package or a POIFS file system, and the zip parts of a large .xlsx
                // are spooled to temporary files. Only two of these ways out used to close it.
                boolean handedOver = false;
                try {
                    final GlobalEntityType entityType = BulkImportTemplateLayout.findEntityType(entity).orElse(null);
                    if (entityType == null) {
                        throw new GeneralPlatformDomainRuleException("error.msg.unable.to.find.resource",
                                "Unable to find requested resource");
                    }
                    final BulkImportTemplateLayout layout = BulkImportTemplateLayout.of(entityType);
                    layout.validate(workbook);
                    final int totalRecords = layout.countRecords(workbook);
                    if (totalRecords == 0) {
                        throw invalidFile("error.msg.bulk.import.file.has.no.data.rows", "The file contains no data rows.");
                    }
                    final Long importId = publishEvent(totalRecords, fileDetail, fileType, entityType, workbook, locale, dateFormat);
                    handedOver = true;
                    return importId;
                } finally {
                    if (!handedOver) {
                        closeQuietly(workbook, fileDetail.getFileName());
                    }
                }
            }
            throw new GeneralPlatformDomainRuleException("error.msg.null", "One or more of the given parameters not found");
        } catch (IOException e) {
            log.error("Problem occurred in importWorkbook function", e);
            throw new GeneralPlatformDomainRuleException("error.msg.io.exception",
                    "IO exception occurred with " + fileDetail.getFileName() + " " + e.getMessage(), e);

        }
    }

    private static void validateFileName(final String fileName) {
        if (StringUtils.isBlank(fileName)) {
            throw invalidFile("error.msg.bulk.import.file.name.missing", "File name is required");
        }
        if (fileName.length() > MAX_FILE_NAME_LENGTH) {
            throw invalidFile("error.msg.bulk.import.file.name.too.long",
                    "File name is too long (max " + MAX_FILE_NAME_LENGTH + " characters)");
        }
        final String extension = FilenameUtils.getExtension(fileName);
        if (StringUtils.isBlank(extension)) {
            throw invalidFile("error.msg.bulk.import.file.extension.missing", "File has no extension - only .xls and .xlsx are accepted");
        }
        if (!ACCEPTED_EXTENSIONS.contains(extension.toLowerCase(Locale.ROOT))) {
            throw invalidFile("error.msg.bulk.import.file.extension.invalid",
                    "File extension ." + extension + " is not supported - only .xls and .xlsx are accepted");
        }
    }

    /**
     * A workbook that will not close must not replace the error on its way out: the caller needs to hear why the upload
     * was rejected, not that POI could not let go of the file.
     */
    private static void closeQuietly(final Workbook workbook, final String fileName) {
        try {
            workbook.close();
        } catch (final IOException | RuntimeException e) {
            log.warn("Could not close the workbook of the rejected bulk import file {}", fileName, e);
        }
    }

    /**
     * The media type Tika detects for the upload. The {@link TikaInputStream} has to be closed: Tika spools a stream it
     * cannot mark to a temporary file, and close() is what deletes it again.
     */
    private static String detectFileType(final byte[] bytes) throws IOException {
        try (TikaInputStream tikaInputStream = TikaInputStream.get(new BufferedInputStream(new ByteArrayInputStream(bytes)))) {
            return new Tika().detect(tikaInputStream);
        }
    }

    private static Workbook readWorkbook(final InputStream inputStream) {
        try {
            return WorkbookFactory.create(inputStream);
        } catch (IOException | RuntimeException e) {
            log.warn("Uploaded bulk import file could not be read as a workbook", e);
            throw unreadableWorkbook(e);
        }
    }

    private static PlatformApiDataValidationException unreadableWorkbook(final Throwable cause) {
        return new PlatformApiDataValidationException("error.msg.bulk.import.file.unreadable",
                "File could not be read as an Excel workbook", FILE_PARAMETER, cause);
    }

    private static PlatformApiDataValidationException invalidFile(final String messageCode, final String message) {
        return new PlatformApiDataValidationException(messageCode, message, FILE_PARAMETER);
    }

    private DocumentCreateResponse createDocument(final Workbook workbook, final FormDataContentDisposition fileDetail,
            final String fileType) {
        final var pipedInputStream = pipe.pipe(output -> {
            workbook.write(output);
        });

        // TODO: does it really make sense to use the current user's ID?
        // TODO: wouldn't it be better to use "entityType.name()" as entity name?
        return writePlatformService
                .createDocument(DocumentCreateRequest.builder().entityId(this.securityContext.authenticatedUser().getId())
                        .entityType("IMPORT").name(fileDetail.getFileName()).description(fileDetail.getFileName())
                        .fileName(fileDetail.getFileName()).size(fileDetail.getSize()).type(fileType).stream(pipedInputStream).build());
    }

    private Long publishEvent(final int totalRecords, final FormDataContentDisposition fileDetail, final String fileType,
            final GlobalEntityType entityType, final Workbook workbook, final String locale, final String dateFormat) {

        final var importDocument = ImportDocument.instance(null, DateUtils.getLocalDateTimeOfTenant(), entityType.getValue(),
                securityContext.authenticatedUser(), totalRecords);

        final var response = createDocument(workbook, fileDetail, fileType);

        importDocument.setDocumentId(response.getResourceId());

        // TODO: should we mark as "not yet processed by import handler"?
        importDocumentRepository.saveAndFlush(importDocument);

        final var event = new BulkImportEvent(this, workbook, fileDetail.getFileName(), fileType, importDocument, locale, dateFormat,
                ThreadLocalContextUtil.getContext(), this.securityContext.authenticatedUser().getId());

        eventPublisher.publishEvent(event);

        return importDocument.getId();
    }

    @Override
    @Transactional(readOnly = true)
    public Collection<ImportData> getImports(GlobalEntityType type) {
        this.securityContext.authenticatedUser();

        final List<Tuple> rows = this.queryFactory
                .select(mImportDocument.id, mImportDocument.documentId, mDocument.name, mImportDocument.importTime, mImportDocument.endTime,
                        mImportDocument.completed, mImportDocument.totalRecords, mImportDocument.successCount, mImportDocument.failureCount,
                        mImportDocument.createdbyId)
                .from(mImportDocument).innerJoin(mDocument).on(mImportDocument.documentId.eq(mDocument.id))
                .where(mImportDocument.entityType.eq(type.getValue())).orderBy(mImportDocument.id.desc()).fetch();

        return rows.stream().map(BulkImportWorkbookServiceImpl::toImportData).toList();
    }

    private static ImportData toImportData(final Tuple row) {
        return ImportData.instance(row.get(mImportDocument.id), toLong(row.get(mImportDocument.documentId)),
                toLocalDate(row.get(mImportDocument.importTime)), toLocalDate(row.get(mImportDocument.endTime)),
                Boolean.TRUE.equals(row.get(mImportDocument.completed)), row.get(mDocument.name),
                Objects.requireNonNullElse(row.get(mImportDocument.createdbyId), 0L), toInteger(row.get(mImportDocument.totalRecords)),
                toInteger(row.get(mImportDocument.successCount)), toInteger(row.get(mImportDocument.failureCount)));
    }

    private static LocalDate toLocalDate(final Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime().toLocalDate();
    }

    private static Long toLong(final Integer value) {
        return value == null ? null : value.longValue();
    }

    private static Integer toInteger(final Long value) {
        return value == null ? null : value.intValue();
    }

    @Override
    public ImportData getImport(Long id) {
        return importDocumentRepository.findById(id).map(mapper::map).orElse(null);
    }

}
