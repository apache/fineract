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
package org.apache.fineract.infrastructure.core.jersey;

import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.annotation.PartialResponseParameters;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.exceptionmapper.UnsupportedParameterExceptionMapper;
import org.apache.fineract.infrastructure.core.jersey.serializer.JacksonLocalDateBeanSerializerModifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;

/**
 * Applies the partial response query parameter ({@code ?fields=a,b}) to resource methods annotated with
 * {@link PartialResponseParameters}.
 *
 * <p>
 * The GSON based serialization used to do this while writing the response, through an exclusion strategy that matched
 * field names at any depth. Resources that return the object itself are serialized by Jackson, which has no such
 * strategy, so the same pruning happens here on the serialized tree.
 */
@Provider
@Component
public class PartialResponseFilter implements ContainerResponseFilter {

    private static final String FIELDS_PARAMETER = "fields";

    /**
     * Request property through which a resource method can declare the supported parameters of the response it is
     * returning, when they depend on the request. It takes precedence over {@link PartialResponseParameters}.
     */
    private static final String SUPPORTED_PARAMETERS_PROPERTY = PartialResponseFilter.class.getName() + ".supportedParameters";

    private final ObjectMapper objectMapper;
    private final UnsupportedParameterExceptionMapper unsupportedParameterExceptionMapper;

    @Context
    private ResourceInfo resourceInfo;

    public PartialResponseFilter(final ObjectMapper objectMapper,
            final UnsupportedParameterExceptionMapper unsupportedParameterExceptionMapper) {
        // the pruned tree is what gets written, so it has to keep each BigDecimal as it was: by default Jackson
        // strips the trailing zeros when it builds a tree, which turns 500.000000 into 5E+2
        this.objectMapper = objectMapper.copy().configure(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES, false);
        this.unsupportedParameterExceptionMapper = unsupportedParameterExceptionMapper;
    }

    @Override
    public void filter(final ContainerRequestContext requestContext, final ContainerResponseContext responseContext) {
        if (!isPartialResponseCandidate(requestContext, responseContext)) {
            return;
        }
        final String fields = requestContext.getUriInfo().getQueryParameters().getFirst(FIELDS_PARAMETER);
        if (StringUtils.isBlank(fields) || !isPrunableEntity(responseContext)) {
            return;
        }
        final Set<String> requested = split(fields);
        if (requested.isEmpty()) {
            return;
        }
        final Set<String> supported = supportedParameters(requestContext, responseContext.getEntityAnnotations());
        if (supported == null) {
            // the method does not take part in partial responses
            return;
        }

        final Predicate<String> shouldSkip;
        if (supported.isEmpty()) {
            // no supported set was declared: keep only what was asked for, at any depth
            shouldSkip = name -> !requested.contains(name);
        } else {
            final List<String> unsupported = new ArrayList<>(requested);
            unsupported.removeAll(supported);
            if (!unsupported.isEmpty()) {
                final Response error = unsupportedParameterExceptionMapper.toResponse(new UnsupportedParameterException(unsupported));
                responseContext.setStatus(error.getStatus());
                responseContext.setEntity(error.getEntity(), new Annotation[0], MediaType.APPLICATION_JSON_TYPE);
                return;
            }
            final Set<String> skip = new LinkedHashSet<>(supported);
            skip.removeAll(requested);
            shouldSkip = skip::contains;
        }

        // the tree is built before the response is written, so the legacy date format has to be applied here already
        final Object entity = responseContext.getEntity();
        final JsonNode tree = JsonLocalDateArrayFormatWriterInterceptor.isLocalDateArrayFormat(responseContext.getEntityAnnotations(),
                resourceInfo) ? JacksonLocalDateBeanSerializerModifier.withLocalDateArrayFormat(() -> objectMapper.valueToTree(entity))
                        : objectMapper.valueToTree(entity);
        prune(tree, entityType(responseContext), shouldSkip);
        responseContext.setEntity(tree, responseContext.getEntityAnnotations(), responseContext.getMediaType());
    }

    /**
     * A partial response only ever applied to the reads, which were the only ones serialized with the settings. A write
     * that already happened must not be turned into an error, and an error response must not be pruned.
     */
    private boolean isPartialResponseCandidate(final ContainerRequestContext requestContext,
            final ContainerResponseContext responseContext) {
        return HttpMethod.GET.equals(requestContext.getMethod())
                && responseContext.getStatusInfo().getFamily() == Response.Status.Family.SUCCESSFUL;
    }

    private boolean isPrunableEntity(final ContainerResponseContext responseContext) {
        final Object entity = responseContext.getEntity();
        if (entity == null || entity instanceof String || entity instanceof JsonNode) {
            return false;
        }
        final MediaType mediaType = responseContext.getMediaType();
        return mediaType != null && MediaType.APPLICATION_JSON_TYPE.isCompatible(mediaType);
    }

    /**
     * Declares the supported parameters of the response to the current request, for a resource method whose response
     * depends on the request and so cannot be described by one {@link PartialResponseParameters} annotation.
     */
    public static void setSupportedParameters(final ContainerRequestContext requestContext, final Set<String> supportedParameters) {
        requestContext.setProperty(SUPPORTED_PARAMETERS_PROPERTY, Set.copyOf(supportedParameters));
    }

    private Set<String> supportedParameters(final ContainerRequestContext requestContext, final Annotation[] annotations) {
        if (requestContext.getProperty(SUPPORTED_PARAMETERS_PROPERTY) instanceof Set<?> declared) {
            final Set<String> parameters = new LinkedHashSet<>();
            declared.forEach(parameter -> parameters.add((String) parameter));
            return parameters;
        }
        for (final Annotation annotation : annotations) {
            if (annotation instanceof PartialResponseParameters partialResponseParameters) {
                return new LinkedHashSet<>(Arrays.asList(partialResponseParameters.value()));
            }
        }
        // Jersey passes the annotations of the method it invokes, which has none when the resource is a Spring proxy,
        // so the annotations are also looked up on the resource method and class and the ones they override or extend
        final Method resourceMethod = resourceInfo == null ? null : resourceInfo.getResourceMethod();
        final PartialResponseParameters onMethod = resourceMethod == null ? null
                : AnnotatedElementUtils.findMergedAnnotation(resourceMethod, PartialResponseParameters.class);
        if (onMethod != null) {
            return new LinkedHashSet<>(Arrays.asList(onMethod.value()));
        }
        final Class<?> resourceClass = resourceInfo == null ? null : resourceInfo.getResourceClass();
        final PartialResponseParameters onClass = resourceClass == null ? null
                : AnnotatedElementUtils.findMergedAnnotation(resourceClass, PartialResponseParameters.class);
        return onClass == null ? null : new LinkedHashSet<>(Arrays.asList(onClass.value()));
    }

    void setResourceInfo(final ResourceInfo resourceInfo) {
        this.resourceInfo = resourceInfo;
    }

    private Set<String> split(final String fields) {
        final Set<String> parameters = new LinkedHashSet<>();
        for (final String field : StringUtils.split(fields, ',')) {
            final String trimmed = field.trim();
            if (!trimmed.isEmpty()) {
                parameters.add(trimmed);
            }
        }
        return parameters;
    }

    private JavaType entityType(final ContainerResponseContext responseContext) {
        return responseContext.getEntityType() == null ? null : objectMapper.constructType(responseContext.getEntityType());
    }

    /**
     * Removes the skipped names from the serialized tree, at any depth, which is what the GSON exclusion strategy did.
     *
     * <p>
     * The declared type is walked alongside the tree so that a serialized {@link java.util.Map} is left alone: its
     * entries are data, not properties, and the GSON strategy only ever saw reflective fields. A property whose type
     * cannot be resolved falls back to matching on name.
     */
    private void prune(final JsonNode node, final JavaType type, final Predicate<String> shouldSkip) {
        if (type != null && type.isMapLikeType()) {
            for (final JsonNode child : node) {
                prune(child, type.getContentType(), shouldSkip);
            }
            return;
        }
        if (type != null && type.isContainerType()) {
            for (final JsonNode child : node) {
                prune(child, type.getContentType(), shouldSkip);
            }
            return;
        }
        if (node instanceof ObjectNode objectNode) {
            final Iterator<String> names = objectNode.fieldNames();
            final List<String> toRemove = new ArrayList<>();
            while (names.hasNext()) {
                final String name = names.next();
                if (shouldSkip.test(name)) {
                    toRemove.add(name);
                }
            }
            objectNode.remove(toRemove);

            final Map<String, JavaType> propertyTypes = propertyTypes(type);
            final Iterator<String> remaining = objectNode.fieldNames();
            final List<String> fields = new ArrayList<>();
            while (remaining.hasNext()) {
                fields.add(remaining.next());
            }
            for (final String field : fields) {
                prune(objectNode.get(field), propertyTypes.get(field), shouldSkip);
            }
            return;
        }
        for (final JsonNode child : node) {
            prune(child, null, shouldSkip);
        }
    }

    private Map<String, JavaType> propertyTypes(final JavaType type) {
        final Map<String, JavaType> types = new HashMap<>();
        if (type == null || type.isJavaLangObject()) {
            return types;
        }
        final BeanDescription description = objectMapper.getSerializationConfig().introspect(type);
        for (final BeanPropertyDefinition property : description.findProperties()) {
            types.put(property.getName(), property.getPrimaryType());
        }
        return types;
    }
}
