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
package org.apache.fineract.infrastructure.campaigns.jobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReportOutputFilesTest {

    @TempDir
    private Path root;

    @BeforeEach
    void setTenant() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
    }

    @AfterEach
    void clearTenant() {
        ThreadLocalContextUtil.reset();
    }

    private Path tenantFolder() {
        return root.resolve("Default");
    }

    @Test
    void plainReportNameResolvesBelowTheTenantFolder() {
        final Path resolved = ReportOutputFiles.resolve(root, "Client Listing", "pdf");

        assertEquals(tenantFolder(), resolved.getParent());
        assertTrue(resolved.getFileName().toString().startsWith("Client Listing-"), resolved.getFileName().toString());
        assertTrue(resolved.getFileName().toString().endsWith(".pdf"), resolved.getFileName().toString());
    }

    /**
     * The content root folder is shared by every tenant in the process. Resolving on the report name alone put two
     * tenants on one path, so whichever write landed last was what the other tenant was then served or emailed.
     */
    @Test
    void differentTenantsResolveToDifferentFolders() {
        final Path forDefault = ReportOutputFiles.resolve(root, "Client Listing", "pdf");

        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(2L, "other", "Other Bank", "Asia/Kolkata", null));
        final Path forOther = ReportOutputFiles.resolve(root, "Client Listing", "pdf");

        assertEquals(root.resolve("Default"), forDefault.getParent());
        assertEquals(root.resolve("OtherBank"), forOther.getParent());
        assertNotEquals(forDefault.getParent(), forOther.getParent(), "one tenant's report output must not share a folder with another's");
    }

    /**
     * Callers generate one report per loan or savings account under a single report name and attach them all to one
     * message. When every call resolved to the same path those files overwrote each other, so every attachment was
     * really the last report generated. Concurrent exports of one report collided the same way.
     */
    @Test
    void repeatedResolutionOfTheSameReportYieldsDistinctFiles() {
        final Path first = ReportOutputFiles.resolve(root, "Client Listing", "pdf");
        final Path second = ReportOutputFiles.resolve(root, "Client Listing", "pdf");

        assertNotEquals(first, second, "each generated report needs its own file, or attachments overwrite each other");
        assertEquals(first.getParent(), second.getParent());
    }

    /**
     * Falling back to the shared root when no tenant is set would reintroduce exactly the collision the tenant segment
     * exists to prevent, so it is refused instead.
     */
    @Test
    void resolvingWithoutATenantIsRejected() {
        ThreadLocalContextUtil.reset();

        assertThrows(IllegalArgumentException.class, () -> ReportOutputFiles.resolve(root, "Client Listing", "pdf"));
    }

    @Test
    void pathSeparatorsAreReplaced() {
        final Path resolved = ReportOutputFiles.resolve(root, "../../reports/monthly/job", "csv");

        assertEquals(tenantFolder(), resolved.getParent());
        assertTrue(resolved.getFileName().toString().startsWith("_.._reports_monthly_job-"), resolved.getFileName().toString());
        assertTrue(resolved.getFileName().toString().endsWith(".csv"), resolved.getFileName().toString());
    }

    @Test
    void backslashesAreReplaced() {
        final Path resolved = ReportOutputFiles.resolve(root, "..\\..\\summary", "xls");

        assertEquals(tenantFolder(), resolved.getParent());
        assertTrue(resolved.getFileName().toString().startsWith("_.._summary-"), resolved.getFileName().toString());
        assertTrue(resolved.getFileName().toString().endsWith(".xls"), resolved.getFileName().toString());
    }

    @Test
    void leadingDotsAreStripped() {
        final Path resolved = ReportOutputFiles.resolve(root, "...hidden", "pdf");

        assertEquals(tenantFolder(), resolved.getParent());
        assertTrue(resolved.getFileName().toString().startsWith("hidden-"), resolved.getFileName().toString());
    }

    @Test
    void emptyOrNullNamesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> ReportOutputFiles.resolve(root, null, "pdf"));
        assertThrows(IllegalArgumentException.class, () -> ReportOutputFiles.resolve(root, "", "pdf"));
        assertThrows(IllegalArgumentException.class, () -> ReportOutputFiles.resolve(root, "...", "pdf"));
    }

    @Test
    void invalidExtensionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> ReportOutputFiles.resolve(root, "report", "../"));
    }
}
