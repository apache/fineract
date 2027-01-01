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

import com.github.mustachejava.Mustache;
import com.github.mustachejava.MustacheException;
import com.github.mustachejava.MustacheFactory;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringWriter;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyManagementException;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.template.data.TemplateData;
import org.apache.fineract.template.data.TemplateMapperData;
import org.apache.fineract.template.domain.TemplateFunctions;
import org.apache.fineract.template.exception.TemplateForbiddenException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@RequiredArgsConstructor
@Service
@ConditionalOnMissingBean(value = TemplateMergeService.class, ignored = TemplateMergeServiceImpl.class)
public class TemplateMergeServiceImpl implements TemplateMergeService {

    protected final FineractProperties fineractProperties;

    @Override
    public String compile(final TemplateData template, final Map<String, Object> scopes) {
        scopes.put("static", TemplateFunctions.INSTANCE);

        var mf = new NoPartialsMustacheFactory();
        var mustache = compileTemplateText(mf, template.getText(), template.getName(), "text");

        compiledMapFromMappers(asMap(template.getMappers()), scopes);

        expandMapArrays(scopes);

        var stringWriter = new StringWriter();
        mustache.execute(stringWriter, scopes);

        return stringWriter.toString();
    }

    /**
     * Compiles template text, reporting a partial ({@code {{>name}}}) as a validation error of the given parameter.
     */
    private static Mustache compileTemplateText(final MustacheFactory mf, final String text, final String name,
            final String parameterName) {
        try {
            return mf.compile(Reader.of(text), name);
        } catch (final MustacheException e) {
            for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                if (cause instanceof NoPartialsMustacheFactory.PartialsNotSupportedException) {
                    throw new PlatformApiDataValidationException("validation.msg.template." + parameterName + ".partials.not.supported",
                            "Partials ({{>name}}) are not supported in templates", parameterName, e);
                }
            }
            throw e;
        }
    }

    private void compiledMapFromMappers(final Map<String, String> data, final Map<String, Object> scopes) {
        final MustacheFactory mf = new NoPartialsMustacheFactory();

        if (data != null) {
            for (final Map.Entry<String, String> entry : data.entrySet()) {
                final Mustache mappersMustache = compileTemplateText(mf, entry.getValue(), "", "mappers");
                final StringWriter stringWriter = new StringWriter();

                mappersMustache.execute(stringWriter, scopes);
                String url = stringWriter.toString();
                if (!url.startsWith("http")) {
                    url = scopes.get("BASE_URI") + url;
                }
                try {
                    scopes.put(entry.getKey(), getMapFromUrl(url, scopes.get("BASE_URI")));
                } catch (final IOException e) {
                    log.error("getCompiledMapFromMappers() failed", e);
                }
            }
        }
    }

    private Map<String, String> asMap(List<TemplateMapperData> mappers) {
        final Map<String, String> map = new LinkedHashMap<>();

        for (var mapper : mappers) {
            map.put(mapper.getMapperkey(), mapper.getMappervalue());
        }

        return map;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getMapFromUrl(final String url, final Object baseUri) throws IOException {
        final HttpURLConnection connection = getConnection(url, baseUri);
        final int status = connection.getResponseCode();
        if (status >= HttpURLConnection.HTTP_MULT_CHOICE && status < HttpURLConnection.HTTP_BAD_REQUEST) {
            log.warn("A template mapper was answered with a redirect (HTTP {}), which is not followed", status);
            throw new PlatformApiDataValidationException("validation.msg.template.mappers.redirect.not.supported",
                    "A mapper URL answered with a redirect. Use the final URL in the mapper.", "mappers");
        }

        final String response = getStringFromInputStream(connection.getInputStream());
        HashMap<String, Object> result = new HashMap<>();
        if ("text/plain".equals(connection.getContentType())) {
            result.put("src", response);
        } else {
            result = new ObjectMapper().readValue(response, HashMap.class);
        }
        return result;
    }

    private static String getStringFromInputStream(final InputStream is) {
        try {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (final IOException e) {
            log.error("getStringFromInputStream() failed", e);
            return "";
        }
    }

    private HttpURLConnection getConnection(final String url, final Object baseUri) {
        if (fineractProperties.getTemplate() != null && fineractProperties.getTemplate().isRegexWhitelistEnabled()) {
            boolean whitelisted = false;

            if (fineractProperties.getTemplate().getRegexWhitelist() != null
                    && !fineractProperties.getTemplate().getRegexWhitelist().isEmpty()) {
                for (String urlPattern : fineractProperties.getTemplate().getRegexWhitelist()) {
                    Pattern pattern = Pattern.compile(urlPattern);
                    Matcher matcher = pattern.matcher(url);
                    if (matcher.matches()) {
                        whitelisted = true;
                        break;
                    }
                }
            }

            if (!whitelisted) {
                throw new TemplateForbiddenException(url);
            }
        }

        final String authToken = isPlatformUrl(url, baseUri) ? ThreadLocalContextUtil.getAuthToken() : null;

        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
            if (authToken != null) {
                connection.setRequestProperty("Authorization", "Basic " + authToken);// NOSONAR
            }
            // a redirect could lead to an address that is not in the whitelist
            connection.setInstanceFollowRedirects(false);
            TrustModifier.relaxHostChecking(connection);

            connection.setDoInput(true);

        } catch (IOException | KeyManagementException | NoSuchAlgorithmException | KeyStoreException e) {
            log.error("getConnection() failed, return null", e);
        }

        return connection;
    }

    @SuppressWarnings("unchecked")
    private void expandMapArrays(Object value) {
        if (value instanceof Map) {
            Map<String, Object> valueAsMap = (Map<String, Object>) value;
            Map<String, Object> valueAsMapTemp = new HashMap<>();

            for (Map.Entry<String, Object> valueAsMapEntry : valueAsMap.entrySet()) {
                Object valueAsMapEntryValue = valueAsMapEntry.getValue();
                if (valueAsMapEntryValue instanceof Map) { // JSON Object
                    expandMapArrays(valueAsMapEntryValue);
                } else if (valueAsMapEntryValue instanceof Iterable) { // JSON
                    // Array
                    Iterable<Object> valueAsMapEntryValueIterable = (Iterable<Object>) valueAsMapEntryValue;
                    String valueAsMapEntryKey = valueAsMapEntry.getKey();
                    int i = 0;
                    for (Object object : valueAsMapEntryValueIterable) {
                        valueAsMapTemp.put(valueAsMapEntryKey + "#" + i, object);
                        ++i;
                        expandMapArrays(object);

                    }
                }

            }
            valueAsMap.putAll(valueAsMapTemp);

        }
    }

    /**
     * Whether the URL is on the same scheme, host and port as the base URI of the API and below its path.
     */
    static boolean isPlatformUrl(final String url, final Object baseUri) {
        if (baseUri == null) {
            return false;
        }
        try {
            final URI target = URI.create(url).normalize();
            final URI base = URI.create(baseUri.toString()).normalize();
            return target.getRawUserInfo() == null && base.getScheme() != null && base.getScheme().equalsIgnoreCase(target.getScheme())
                    && base.getHost() != null && base.getHost().equalsIgnoreCase(target.getHost()) && base.getPort() == target.getPort()
                    && target.getRawPath() != null && target.getRawPath().startsWith(base.getRawPath());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
