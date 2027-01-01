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

import java.nio.file.Path;
import java.util.UUID;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;

public final class ReportOutputFiles {

    private ReportOutputFiles() {}

    /**
     * Resolves the output file for a generated report, below a per-tenant folder inside the given root folder. Only
     * letters, digits, space, dot, underscore and hyphen are kept from the report name (anything else becomes an
     * underscore) and leading dots are stripped.
     *
     * <p>
     * The path carries two things beyond the report name, and both matter.
     *
     * <p>
     * It is scoped to the tenant, because the content root folder is shared by every tenant in the process. Without
     * that segment two tenants running a report of the same name resolve to one file, and whichever write lands last is
     * what the other tenant is served or emailed.
     *
     * <p>
     * It also carries a random component, so that each call gets its own file. Callers generate reports in a loop - one
     * per loan or savings account, all under the same report name - and attach the results to a single message. Without
     * this, every one of those paths is identical: the files overwrite each other and every attachment ends up being
     * the last report generated. Concurrent exports of one report collide the same way, and a reader can be handed a
     * file another request is still writing.
     *
     * @throws IllegalArgumentException
     *             if no usable file name remains, if there is no tenant in context, or if the resolved path would leave
     *             the tenant's folder
     */
    public static Path resolve(final Path rootFolder, final String reportName, final String extension) {
        if (reportName == null) {
            throw new IllegalArgumentException("Report name is required");
        }
        final String safeName = reportName.replaceAll("[^A-Za-z0-9 ._-]", "_").replaceFirst("^\\.+", "");
        final String safeExtension = extension == null ? "" : extension.replaceAll("[^A-Za-z0-9]", "");
        if (safeName.isEmpty() || safeExtension.isEmpty()) {
            throw new IllegalArgumentException("Invalid report output file name");
        }
        final Path root = rootFolder.toAbsolutePath().normalize();
        final Path tenantFolder = root.resolve(tenantFolderName()).normalize();
        final Path resolved = tenantFolder.resolve(safeName + "-" + UUID.randomUUID() + "." + safeExtension).normalize();
        if (!resolved.startsWith(tenantFolder) || resolved.equals(tenantFolder)) {
            throw new IllegalArgumentException("Report output file must be located within the tenant's content folder");
        }
        return resolved;
    }

    /**
     * The folder segment that keeps one tenant's report output apart from another's, named after the tenant as
     * {@code FileContentStoreService} already names it for stored documents.
     *
     * <p>
     * Resolving without a tenant is refused rather than quietly falling back to the shared root: a fallback is exactly
     * the cross-tenant collision this segment exists to prevent.
     */
    private static String tenantFolderName() {
        final FineractPlatformTenant tenant = ThreadLocalContextUtil.getTenant();
        if (tenant == null || tenant.getName() == null) {
            throw new IllegalArgumentException("A tenant must be in context to resolve a report output file");
        }
        final String safeTenant = tenant.getName().replaceAll("[^A-Za-z0-9._-]", "").replaceFirst("^\\.+", "");
        if (safeTenant.isEmpty()) {
            throw new IllegalArgumentException("Tenant name does not yield a usable report output folder");
        }
        return safeTenant;
    }
}
