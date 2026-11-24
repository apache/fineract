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
package org.apache.fineract.client.feign.support;

import feign.Response;
import feign.codec.Decoder;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.apache.fineract.client.models.ApiResponse;

/**
 * Custom Feign decoder that handles ApiResponse&lt;T&gt; return types for *WithHttpInfo methods.
 *
 * When a Feign client method returns ApiResponse&lt;T&gt;, the standard JacksonDecoder cannot handle it because:
 * <ul>
 * <li>The server returns just T (the body), not ApiResponse&lt;T&gt;</li>
 * <li>ApiResponse wraps the body with HTTP status code and headers</li>
 * </ul>
 *
 * This decoder:
 * <ol>
 * <li>Detects if the return type is ApiResponse&lt;T&gt;</li>
 * <li>Extracts the inner type T and decodes it</li>
 * <li>Wraps the decoded body with status code and headers into ApiResponse&lt;T&gt;</li>
 * </ol>
 *
 * Generated methods returning String represent raw response bodies in Fineract's OpenAPI output. They may contain JSON
 * arrays or objects, so they must be read directly instead of being delegated to Jackson as JSON string literals.
 * Generated methods returning File represent binary responses; their temporary files must be deleted by the caller.
 */
public final class ApiResponseDecoder implements Decoder {

    private final Decoder delegate;

    public ApiResponseDecoder(Decoder delegate) {
        this.delegate = delegate;
    }

    @Override
    public Object decode(Response response, Type type) throws IOException {
        if (isApiResponseType(type)) {
            Type innerType = getApiResponseInnerType(type);
            Object body = decodeBody(response, innerType);
            return new ApiResponse<>(response.status(), response.headers(), body);
        }
        return decodeBody(response, type);
    }

    private Object decodeBody(Response response, Type type) throws IOException {
        if (type == String.class) {
            return decodeStringBody(response);
        }
        if (type == File.class) {
            return decodeFileBody(response);
        }
        return delegate.decode(response, type);
    }

    private File decodeFileBody(Response response) throws IOException {
        if (response.body() == null) {
            return null;
        }
        Path file = Files.createTempFile("fineract-download-", ".bin");
        try (InputStream inputStream = response.body().asInputStream()) {
            Files.copy(inputStream, file, StandardCopyOption.REPLACE_EXISTING);
            return file.toFile();
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            throw e;
        }
    }

    private Object decodeStringBody(Response response) throws IOException {
        if (response.body() == null) {
            return null;
        }
        String body;
        try (InputStream inputStream = response.body().asInputStream()) {
            body = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
        if (isJsonStringLiteral(body)) {
            return delegate.decode(response.toBuilder().body(body, StandardCharsets.UTF_8).build(), String.class);
        }
        return body;
    }

    private boolean isJsonStringLiteral(String body) {
        String trimmedBody = body.trim();
        return trimmedBody.length() >= 2 && trimmedBody.charAt(0) == '"' && trimmedBody.charAt(trimmedBody.length() - 1) == '"';
    }

    private boolean isApiResponseType(Type type) {
        if (type instanceof ParameterizedType paramType) {
            Type rawType = paramType.getRawType();
            return rawType == ApiResponse.class;
        }
        return type == ApiResponse.class;
    }

    private Type getApiResponseInnerType(Type type) {
        if (type instanceof ParameterizedType paramType) {
            Type[] typeArgs = paramType.getActualTypeArguments();
            if (typeArgs.length > 0) {
                return typeArgs[0];
            }
        }
        return Object.class;
    }
}
