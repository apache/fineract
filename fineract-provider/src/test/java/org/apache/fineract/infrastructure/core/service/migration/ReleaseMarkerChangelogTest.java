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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Later releases decide whether to run their changesets by looking for the release markers in DATABASECHANGELOG, by id,
 * author and filename. These values must never change once a release ships.
 */
class ReleaseMarkerChangelogTest {

    private static final String MASTER = "db/changelog/db.changelog-master.xml";
    private static final String TENANT_STORE_MARKERS = "db/changelog/tenant-store/release-markers.xml";
    private static final String TENANT_MARKERS = "db/changelog/tenant/release-markers.xml";

    @Test
    void releaseMarkersAreTheLastIncludesOfTheMasterChangelog() throws Exception {
        List<Element> entries = childElements(parse(MASTER).getDocumentElement());
        Element tenantStore = entries.get(entries.size() - 2);
        Element tenant = entries.get(entries.size() - 1);

        assertEquals("include", tenantStore.getTagName());
        assertEquals("tenant-store/release-markers.xml", tenantStore.getAttribute("file"));
        assertEquals("true", tenantStore.getAttribute("relativeToChangelogFile"));
        assertEquals("tenant_store_db AND !initial_switch", tenantStore.getAttribute("context"));

        assertEquals("include", tenant.getTagName());
        assertEquals("tenant/release-markers.xml", tenant.getAttribute("file"));
        assertEquals("true", tenant.getAttribute("relativeToChangelogFile"));
        assertEquals("tenant_db AND !initial_switch", tenant.getAttribute("context"));
    }

    @Test
    void tenantStoreMarkersKeepTheirFixedValues() throws Exception {
        assertMarkers(TENANT_STORE_MARKERS);
    }

    @Test
    void tenantMarkersKeepTheirFixedValues() throws Exception {
        assertMarkers(TENANT_MARKERS);
    }

    private static void assertMarkers(String path) throws Exception {
        Element changelog = parse(path).getDocumentElement();
        assertEquals(path, changelog.getAttribute("logicalFilePath"));

        List<Element> changeSets = childElements(changelog);
        Element release1170 = changeSets.get(0);
        assertEquals("changeSet", release1170.getTagName());
        assertEquals("release-1.17.0", release1170.getAttribute("id"));
        assertEquals("fineract", release1170.getAttribute("author"));

        List<Element> changes = childElements(release1170);
        assertEquals(1, changes.size());
        assertEquals("tagDatabase", changes.get(0).getTagName());
        assertEquals("1.17.0", changes.get(0).getAttribute("tag"));
    }

    private static Document parse(String resource) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setNamespaceAware(true);
        try (InputStream in = ReleaseMarkerChangelogTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource);
            return factory.newDocumentBuilder().parse(in);
        }
    }

    private static List<Element> childElements(Element parent) {
        List<Element> elements = new ArrayList<>();
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i).getNodeType() == Node.ELEMENT_NODE) {
                elements.add((Element) children.item(i));
            }
        }
        return elements;
    }
}
