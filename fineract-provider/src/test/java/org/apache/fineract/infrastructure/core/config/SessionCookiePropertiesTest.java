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
package org.apache.fineract.infrastructure.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.web.server.Cookie.SameSite;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

/**
 * Binds the {@code server} properties of {@code application.properties} the way Spring Boot does at startup.
 */
class SessionCookiePropertiesTest {

    private static final String SAME_SITE_VARIABLE = "FINERACT_SERVER_SERVLET_SESSION_COOKIE_SAME_SITE";

    @Test
    void sessionCookieIsSameSiteLaxByDefault() throws IOException {
        assertThat(sameSite(Map.of())).isEqualTo(SameSite.LAX);
    }

    @Test
    void sameSiteOfTheSessionCookieCanBeConfigured() throws IOException {
        assertThat(sameSite(Map.of(SAME_SITE_VARIABLE, "strict"))).isEqualTo(SameSite.STRICT);
    }

    private static SameSite sameSite(final Map<String, Object> environment) throws IOException {
        final MutablePropertySources sources = new MutablePropertySources();
        sources.addLast(new MapPropertySource("environment", environment));
        sources.addLast(new PropertiesPropertySource("application",
                PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"))));
        final Binder binder = new Binder(ConfigurationPropertySources.from(sources), new PropertySourcesPlaceholdersResolver(sources));
        return binder.bind("server", ServerProperties.class).get().getServlet().getSession().getCookie().getSameSite();
    }
}
