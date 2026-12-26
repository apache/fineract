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
package org.apache.fineract.infrastructure.core.service.migration;

import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Properties;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.stereotype.Component;

/**
 * The release of the aggregated changelogs and the release that a database must be on before it can be upgraded to it.
 */
@Getter
@Component
public final class ReleaseUpgradePath {

    private static final String RESOURCE = "db/release-upgrade-path.properties";

    private final String release;
    private final String previousRelease;

    @Autowired
    public ReleaseUpgradePath() {
        this(load());
    }

    private ReleaseUpgradePath(Properties properties) {
        this(properties.getProperty("release"), properties.getProperty("previous-release"));
    }

    ReleaseUpgradePath(String release, String previousRelease) {
        if (isBlank(release) != isBlank(previousRelease)) {
            throw new IllegalStateException("Set both release and previous-release in " + RESOURCE + ", or neither");
        }
        this.release = release;
        this.previousRelease = previousRelease;
    }

    public boolean isDefined() {
        return isNotBlank(release);
    }

    public String getGuardId() {
        return release + "-guard";
    }

    public String getPreviousReleaseMarkerId() {
        return "release-" + previousRelease;
    }

    private static Properties load() {
        try {
            return PropertiesLoaderUtils.loadProperties(new ClassPathResource(RESOURCE));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + RESOURCE, e);
        }
    }
}
