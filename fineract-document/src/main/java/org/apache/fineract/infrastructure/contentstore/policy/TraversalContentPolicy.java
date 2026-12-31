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
package org.apache.fineract.infrastructure.contentstore.policy;

import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.contentstore.exception.ContentPolicyException;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.springframework.stereotype.Component;

@Slf4j
@RequiredArgsConstructor
@Component
public class TraversalContentPolicy implements ContentPolicy {

    private static final Pattern SEPARATOR = Pattern.compile("[/\\\\]");
    private static final Pattern LINE_OR_CONTROL_CHARACTER = Pattern.compile("[\\p{Cc}\\u2028\\u2029]");

    private final FineractProperties properties;

    @Override
    public void check(ContentPolicyContext ctx) {
        final var path = ctx.getPath();

        if (LINE_OR_CONTROL_CHARACTER.matcher(path).find()) {
            throw new ContentPolicyException("Control characters are not allowed in a file path");
        }
        if (SEPARATOR.splitAsStream(path).anyMatch(element -> ".".equals(element) || "..".equals(element))) {
            throw new ContentPolicyException(String.format("Trying to overwrite a sibling file: %s", path));
        }
    }
}
