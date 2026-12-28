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

import static org.springframework.http.MediaType.APPLICATION_OCTET_STREAM_VALUE;

import java.io.BufferedInputStream;
import java.io.InputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.Strings;
import org.apache.fineract.infrastructure.contentstore.detector.ContentDetectorContext;
import org.apache.fineract.infrastructure.contentstore.detector.ContentDetectorManager;
import org.apache.fineract.infrastructure.contentstore.exception.ContentPolicyException;
import org.springframework.stereotype.Component;

@Slf4j
@RequiredArgsConstructor
@Component
public class MimeContentPolicy implements ContentPolicy {

    private final ContentDetectorManager contentDetectorManager;

    @Override
    public void check(ContentPolicyContext ctx) {
        if (ctx.getInputStream() != null) {
            // buffered, because the content might be inspected twice
            final var is = new BufferedInputStream(ctx.getInputStream());
            var detected = detect(is, null);

            // Some formats share their signature with a more general one (WebM is Matroska) or have none (JSON is plain
            // text), so the file name is needed to tell them apart. Content that is not recognized at all is never
            // accepted because of its name.
            if (!Strings.CI.equals(detected, ctx.getMimeType()) && !APPLICATION_OCTET_STREAM_VALUE.equals(detected)) {
                detected = detect(is, FilenameUtils.getName(ctx.getPath()));
            }

            if (!Strings.CI.equals(detected, ctx.getMimeType())) {
                throw new ContentPolicyException(
                        String.format("Detected file type (%s), but mime type (%s) was provided. Mismatch!", detected, ctx.getMimeType()));
            }
        }
    }

    private String detect(InputStream is, String fileName) {
        return contentDetectorManager
                .detect(ContentDetectorContext.builder().inputStream(is).inputStreamEnabled(true).fileName(fileName).build()).getMimeType();
    }
}
