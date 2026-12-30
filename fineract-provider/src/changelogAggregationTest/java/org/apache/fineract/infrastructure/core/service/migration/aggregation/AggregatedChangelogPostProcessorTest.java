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
package org.apache.fineract.infrastructure.core.service.migration.aggregation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

class AggregatedChangelogPostProcessorTest {

    private static final String HEADER = """
            <?xml version="1.1" encoding="UTF-8" standalone="no"?>
            <databaseChangeLog xmlns="http://www.liquibase.org/xml/ns/dbchangelog" \
            xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" \
            xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog \
            http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-latest.xsd">
            """;

    private static final String RAW_DDL = HEADER + """
                <changeSet author="someone" id="1796898832689-1">
                    <createTable tableName="m_office">
                        <column autoIncrement="true" name="id" type="BIGINT"/>
                        <column name="parent_id" type="BIGINT"/>
                    </createTable>
                </changeSet>
                <changeSet author="someone" id="1796898832689-2">
                    <addForeignKeyConstraint baseColumnNames="parent_id" baseTableName="m_office" constraintName="fk_parent" \
            referencedColumnNames="id" referencedTableName="m_office"/>
                </changeSet>
                <changeSet author="someone" id="1796898832689-3">
                    <createIndex indexName="ix_parent" tableName="m_office">
                        <column name="parent_id"/>
                    </createIndex>
                </changeSet>
            </databaseChangeLog>
            """;

    private static final String RAW_DML = HEADER + """
                <changeSet author="someone" id="1796898834227-1">
                    <insert tableName="m_office">
                        <column name="id" valueNumeric="10"/>
                        <column name="name" value="ten"/>
                    </insert>
                    <insert tableName="m_office">
                        <column name="id" valueNumeric="9"/>
                        <column name="name" value="nine&#10;second line"/>
                    </insert>
                </changeSet>
                <changeSet author="someone" id="1796898834227-2">
                    <insert tableName="m_role_permission">
                        <column name="role_id" valueNumeric="2"/>
                        <column name="permission_id" valueNumeric="1"/>
                    </insert>
                    <insert tableName="m_role_permission">
                        <column name="role_id" valueNumeric="1"/>
                        <column name="permission_id" valueNumeric="7"/>
                    </insert>
                    <insert tableName="m_role_permission">
                        <column name="role_id" valueNumeric="1"/>
                        <column name="permission_id" valueNumeric="3"/>
                    </insert>
                </changeSet>
                <changeSet author="someone" id="1796898834227-3">
                    <insert tableName="c_configuration">
                        <column name="id" valueNumeric="1"/>
                        <column name="name" value="rounding-mode"/>
                        <column name="value" valueNumeric="914725803"/>
                    </insert>
                    <insert tableName="c_configuration">
                        <column name="id" valueNumeric="2"/>
                        <column name="name" value="other"/>
                        <column name="value" valueNumeric="5"/>
                    </insert>
                </changeSet>
            </databaseChangeLog>
            """;

    private static final String SEQUENCES = """
            m_office_id_seq\tm_office\tid\t11\tfalse
            batch_job_seq\t\t\t5\ttrue
            """;

    @TempDir
    Path raw;

    @TempDir
    Path out;

    @BeforeEach
    void writeRawFiles() throws Exception {
        for (String database : AggregatedChangelogPostProcessor.DATABASES) {
            Path dir = Files.createDirectories(raw.resolve(database));
            Files.writeString(dir.resolve("ddl.xml"), RAW_DDL, StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("dml.xml"), RAW_DML, StandardCharsets.UTF_8);
            Files.writeString(dir.resolve(AggregatedChangelogPostProcessor.SEQUENCES_FILE), SEQUENCES, StandardCharsets.UTF_8);
        }
    }

    @Test
    void writesUpgradePathForBothEnginesAndClearsItWithoutAPreviousRelease() throws Exception {
        for (String engine : List.of("postgresql", "mysql")) {
            Path properties = out.resolve("release-upgrade-path.properties");
            AggregatedChangelogPostProcessor.process(engine, raw, out, "1.18.0", "1.17.1");
            assertThat(Files.readString(properties)).endsWith("release=1.18.0\nprevious-release=1.17.1\n");
            AggregatedChangelogPostProcessor.process(engine, raw, out, "1.18.0", "none");
            assertThat(Files.readString(properties)).endsWith("release=\nprevious-release=\n");
        }
    }

    @Test
    void setsIdsAuthorDbmsAndLogicalFilePath() throws Exception {
        AggregatedChangelogPostProcessor.process("mysql", raw, out, "1.18.0");

        for (String database : AggregatedChangelogPostProcessor.DATABASES) {
            for (String kind : List.of("ddl", "dml", "fk")) {
                Document changelog = AggregatedChangelogPostProcessor.parse(out.resolve(database).resolve(kind + ".xml"));
                assertThat(changelog.getDocumentElement().getAttribute("logicalFilePath"))
                        .isEqualTo("db/changelog/" + database + "/aggregated/mysql/" + kind + ".xml");
                List<Element> changeSets = AggregatedChangelogPostProcessor.changeSets(changelog);
                assertThat(changeSets).isNotEmpty();
                for (int i = 0; i < changeSets.size(); i++) {
                    Element changeSet = changeSets.get(i);
                    assertThat(changeSet.getAttribute("id")).isEqualTo("1.18.0-" + kind + "-" + (i + 1));
                    assertThat(changeSet.getAttribute("author")).isEqualTo("fineract");
                    assertThat(changeSet.getAttribute("dbms")).isEqualTo("mysql,mariadb");
                }
            }
        }
    }

    @Test
    void movesForeignKeysToTheirOwnFile() throws Exception {
        AggregatedChangelogPostProcessor.process("postgresql", raw, out, "1.18.0");

        String ddl = Files.readString(out.resolve("tenant/ddl.xml"), StandardCharsets.UTF_8);
        String fk = Files.readString(out.resolve("tenant/fk.xml"), StandardCharsets.UTF_8);
        assertThat(ddl).contains("<createTable", "<createIndex").doesNotContain("addForeignKeyConstraint");
        assertThat(fk).contains("constraintName=\"fk_parent\"").doesNotContain("createTable");
        assertThat(fk).contains("Licensed to the Apache Software Foundation").endsWith("</databaseChangeLog>" + System.lineSeparator());
        assertThat(AggregatedChangelogPostProcessor.changeSets(AggregatedChangelogPostProcessor.parse(out.resolve("tenant/ddl.xml"))))
                .hasSize(2);
    }

    @Test
    void sortsRowsByTheirColumnValues() throws Exception {
        AggregatedChangelogPostProcessor.process("postgresql", raw, out, "1.18.0");

        String dml = Files.readString(out.resolve("tenant/dml.xml"), StandardCharsets.UTF_8);
        assertThat(dml.indexOf("valueNumeric=\"9\"")).isLessThan(dml.indexOf("valueNumeric=\"10\""));
        assertThat(dml.indexOf("valueNumeric=\"3\"")).isLessThan(dml.indexOf("valueNumeric=\"7\""));
        assertThat(dml.indexOf("valueNumeric=\"7\"")).isLessThan(dml.indexOf("<column name=\"role_id\" valueNumeric=\"2\""));
        // a line break inside a value survives the round trip
        assertThat(dml).contains("value=\"nine&#10;second line\"");
    }

    @Test
    void addsSequencePositionsAtTheEndOfThePostgresqlData() throws Exception {
        AggregatedChangelogPostProcessor.process("postgresql", raw, out, "1.18.0");

        Document dml = AggregatedChangelogPostProcessor.parse(out.resolve("tenant/dml.xml"));
        List<Element> changeSets = AggregatedChangelogPostProcessor.changeSets(dml);
        Element last = changeSets.get(changeSets.size() - 1);
        assertThat(last.getAttribute("id")).isEqualTo("1.18.0-dml-5");
        assertThat(last.getTextContent()).contains("SELECT setval(pg_get_serial_sequence('m_office', 'id'), 11, false);",
                "SELECT setval('batch_job_seq', 5, true);");
    }

    @Test
    void addsNoSequencePositionsToTheMysqlData() throws Exception {
        AggregatedChangelogPostProcessor.process("mysql", raw, out, "1.18.0");

        assertThat(Files.readString(out.resolve("tenant/dml.xml"), StandardCharsets.UTF_8)).doesNotContain("setval");
    }

    @Test
    void fixesDefaultValuesTheDatabaseWouldNotTakeBack() throws Exception {
        String columns = HEADER + """
                    <changeSet author="someone" id="1">
                        <createTable tableName="m_loan">
                            <column defaultValueComputed="curdate()" name="submitted_on_date" type="date"/>
                            <column defaultValueComputed="CURRENT_TIMESTAMP(6)" name="created_on_utc" type="datetime(6)"/>
                            <column defaultValueComputed="now()" name="updated_on" type="timestamp"/>
                            <column defaultValue="NULL::character varying" name="external_id" type="VARCHAR(100)"/>
                            <column defaultValueComputed="NULL::numeric" name="amount" type="numeric(19, 6)"/>
                            <column defaultValue="NULL" name="note" type="VARCHAR(100)"/>
                        </createTable>
                    </changeSet>
                </databaseChangeLog>
                """;
        Document mysql = parse(columns);
        AggregatedChangelogPostProcessor.fixDefaultValues(mysql, "mysql");
        assertThat(column(mysql, "submitted_on_date").getAttribute("defaultValueComputed")).isEqualTo("(curdate())");
        assertThat(column(mysql, "created_on_utc").getAttribute("defaultValueComputed")).isEqualTo("CURRENT_TIMESTAMP(6)");
        assertThat(column(mysql, "updated_on").getAttribute("defaultValueComputed")).isEqualTo("now()");

        Document postgresql = parse(columns);
        AggregatedChangelogPostProcessor.fixDefaultValues(postgresql, "postgresql");
        assertThat(column(postgresql, "external_id").hasAttribute("defaultValue")).isFalse();
        assertThat(column(postgresql, "external_id").getAttribute("defaultValueComputed")).isEqualTo("NULL::character varying");
        assertThat(column(postgresql, "amount").getAttribute("defaultValueComputed")).isEqualTo("NULL::numeric");
        assertThat(column(postgresql, "note").getAttribute("defaultValue")).isEqualTo("NULL");
        assertThat(column(postgresql, "submitted_on_date").getAttribute("defaultValueComputed")).isEqualTo("curdate()");
    }

    @Test
    void keepsSourceIndexNamesAndAddsBackLeftOutIndexes() throws Exception {
        Document ddl = parse(HEADER + """
                    <changeSet author="someone" id="1">
                        <createTable tableName="m_appuser">
                            <column autoIncrement="true" name="id" type="BIGINT"/>
                            <column name="username" type="VARCHAR(100)">
                                <constraints nullable="false" unique="true"/>
                            </column>
                            <column name="tenant_id" type="VARCHAR(100)">
                                <constraints unique="true"/>
                            </column>
                            <column name="email" type="VARCHAR(100)">
                                <constraints unique="true"/>
                            </column>
                            <column name="office_id" type="BIGINT"/>
                        </createTable>
                    </changeSet>
                    <changeSet author="someone" id="2">
                        <createIndex indexName="ix_office" tableName="m_appuser">
                            <column name="office_id"/>
                        </createIndex>
                    </changeSet>
                </databaseChangeLog>
                """);
        Document fk = parse(HEADER + """
                    <changeSet author="someone" id="3">
                        <addForeignKeyConstraint baseColumnNames="office_id" baseTableName="m_appuser" constraintName="FK_office" \
                referencedColumnNames="id" referencedTableName="m_office"/>
                    </changeSet>
                </databaseChangeLog>
                """);
        List<String> indexes = List.of("m_appuser\tusername_org\ttrue\tusername\t", //
                "m_appuser\tidx_tenant_id\ttrue\ttenant_id\t", //
                "m_appuser\ttenant_id\ttrue\ttenant_id\t", //
                "m_appuser\tix_office\tfalse\toffice_id\t", //
                "m_appuser\tFK_office\tfalse\toffice_id\t", //
                "m_appuser\tix_username_office\tfalse\tusername,office_id DESC\t");

        AggregatedChangelogPostProcessor.restoreIndexes(ddl, fk, indexes);

        Element username = (Element) column(ddl, "username")
                .getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "constraints").item(0);
        assertThat(username.getAttribute("uniqueConstraintName")).isEqualTo("username_org");
        // of two unique indexes on one column, the one MySQL names after the column stays inline
        Element tenantId = (Element) column(ddl, "tenant_id")
                .getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "constraints").item(0);
        assertThat(tenantId.getAttribute("uniqueConstraintName")).isEqualTo("tenant_id");
        // no source index for the column: left as it is
        Element email = (Element) column(ddl, "email").getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "constraints")
                .item(0);
        assertThat(email.hasAttribute("uniqueConstraintName")).isFalse();

        List<Element> changeSets = AggregatedChangelogPostProcessor.changeSets(ddl);
        assertThat(changeSets).hasSize(4);
        Element addedUnique = (Element) changeSets.get(2).getFirstChild();
        assertThat(addedUnique.getAttribute("indexName")).isEqualTo("idx_tenant_id");
        assertThat(addedUnique.getAttribute("unique")).isEqualTo("true");
        Element addedComposite = (Element) changeSets.get(3).getFirstChild();
        assertThat(addedComposite.getAttribute("indexName")).isEqualTo("ix_username_office");
        assertThat(addedComposite.hasAttribute("unique")).isFalse();
        Element secondColumn = (Element) addedComposite.getChildNodes().item(1);
        assertThat(secondColumn.getAttribute("name")).isEqualTo("office_id");
        assertThat(secondColumn.getAttribute("descending")).isEqualTo("true");
    }

    @Test
    void refusesToAddBackAnExpressionIndex() throws Exception {
        Document ddl = parse(RAW_DDL);
        Document fk = AggregatedChangelogPostProcessor.emptyCopy(ddl);

        assertThatThrownBy(() -> AggregatedChangelogPostProcessor.restoreIndexes(ddl, fk,
                List.of("m_office\tix_lower_name\tfalse\tlower((name)::text)\t"))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ix_lower_name");
        assertThatThrownBy(() -> AggregatedChangelogPostProcessor.restoreIndexes(ddl, fk,
                List.of("m_office\tix_active_parent\tfalse\tparent_id\t(parent_id IS NOT NULL)"))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ix_active_parent");
    }

    @Test
    void addsCheckConstraintsAndForeignKeyRulesFromTheSourceDatabase() throws Exception {
        for (String database : AggregatedChangelogPostProcessor.DATABASES) {
            Files.writeString(raw.resolve(database).resolve(AggregatedChangelogPostProcessor.CHECK_CONSTRAINTS_FILE),
                    "m_office\tchk_parent\tCHECK ((parent_id <> id))\n", StandardCharsets.UTF_8);
            Files.writeString(raw.resolve(database).resolve(AggregatedChangelogPostProcessor.FOREIGN_KEY_RULES_FILE),
                    "m_office\tfk_parent\tNO ACTION\tCASCADE\n", StandardCharsets.UTF_8);
        }

        AggregatedChangelogPostProcessor.process("mysql", raw, out, "1.18.0");

        List<Element> ddl = AggregatedChangelogPostProcessor
                .changeSets(AggregatedChangelogPostProcessor.parse(out.resolve("tenant/ddl.xml")));
        assertThat(ddl.get(ddl.size() - 1).getTextContent())
                .isEqualTo("ALTER TABLE m_office ADD CONSTRAINT chk_parent CHECK ((parent_id <> id))");
        Element foreignKey = (Element) AggregatedChangelogPostProcessor.parse(out.resolve("tenant/fk.xml"))
                .getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "addForeignKeyConstraint").item(0);
        assertThat(foreignKey.getAttribute("onUpdate")).isEqualTo("NO ACTION");
        assertThat(foreignKey.getAttribute("onDelete")).isEqualTo("CASCADE");
    }

    private static final String MYSQL_TINYINT_DDL = HEADER + """
                <changeSet author="someone" id="1">
                    <createTable tableName="m_office">
                        <column autoIncrement="true" name="id" type="BIGINT"/>
                        <column name="Is_Active" type="TINYINT(3)"/>
                        <column name="account_usage" type="TINYINT(3)"/>
                        <column name="enabled" type="TINYINT(3)"/>
                        <column name="command_id" type="CHAR(36)"/>
                    </createTable>
                </changeSet>
            </databaseChangeLog>
            """;

    @Test
    void givesMysqlColumnsTheirLiquibaseTypeBack() throws Exception {
        Document ddl = parse(MYSQL_TINYINT_DDL);

        AggregatedChangelogPostProcessor.setMysqlColumnTypes(ddl, List.of("m_office\tis_active\tBOOLEAN", "m_office\tcommand_id\tUUID"),
                List.of("m_office\tenabled", "M_Office\tIs_Active"));

        assertThat(column(ddl, "Is_Active").getAttribute("type")).isEqualTo("BOOLEAN");
        assertThat(column(ddl, "account_usage").getAttribute("type")).isEqualTo("TINYINT");
        assertThat(column(ddl, "enabled").getAttribute("type")).isEqualTo("TINYINT(1)");
        assertThat(column(ddl, "command_id").getAttribute("type")).isEqualTo("UUID");
        assertThatThrownBy(() -> AggregatedChangelogPostProcessor.setMysqlColumnTypes(ddl, List.of("m_office\tid\tBIGINT"), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(column(ddl, "id").getAttribute("type")).isEqualTo("BIGINT");
    }

    @Test
    void leavesTheMysqlCharsetIntroducerOutOfCheckConstraints() throws Exception {
        Document ddl = parse(RAW_DDL);

        AggregatedChangelogPostProcessor.addCheckConstraints(ddl,
                List.of("m_rule\tchk_types\tCHECK (((`strategy` <> _utf8mb4'RULE_BASED') or (`name` <> 'x_utf8mb4''')))"));

        List<Element> changeSets = AggregatedChangelogPostProcessor.changeSets(ddl);
        assertThat(changeSets.get(changeSets.size() - 1).getTextContent().trim()).isEqualTo(
                "ALTER TABLE m_rule ADD CONSTRAINT chk_types CHECK (((`strategy` <> 'RULE_BASED') or (`name` <> 'x_utf8mb4''')))");
    }

    @Test
    void startsTheMysqlSchemaWithTheDatabaseCharset() throws Exception {
        Document ddl = parse(RAW_DDL);

        AggregatedChangelogPostProcessor.addDatabaseCharsetChangeSet(ddl, List.of("utf8mb4\tutf8mb4_unicode_ci", ""));

        List<Element> changeSets = AggregatedChangelogPostProcessor.changeSets(ddl);
        assertThat(changeSets).hasSize(4);
        assertThat(changeSets.get(0).getTextContent().trim()).isEqualTo("ALTER DATABASE CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        assertThatThrownBy(() -> AggregatedChangelogPostProcessor.addDatabaseCharsetChangeSet(ddl, List.of("utf8mb4\tx; DROP TABLE y")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void putsTheTenantChangelogParametersBackInTheData() throws Exception {
        AggregatedChangelogPostProcessor.process("postgresql", raw, out, "1.18.0");

        Document dml = AggregatedChangelogPostProcessor.parse(out.resolve("tenant/dml.xml"));
        NodeList columns = dml.getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "column");
        List<String> values = new ArrayList<>();
        for (int i = 0; i < columns.getLength(); i++) {
            Element column = (Element) columns.item(i);
            if ("value".equals(column.getAttribute("name"))) {
                values.add(column.getAttribute("valueNumeric"));
            }
        }
        assertThat(values).containsExactly("5", "${fineract.tenant.rounding-mode}");
    }

    @Test
    void givesTheParameterRowItsOwnChangeSetThatAcceptsAnyCheckSum() throws Exception {
        AggregatedChangelogPostProcessor.process("postgresql", raw, out, "1.18.0", "1.17.0");

        List<Element> changeSets = AggregatedChangelogPostProcessor
                .changeSets(AggregatedChangelogPostProcessor.parse(out.resolve("tenant/dml.xml")));
        Element configuration = changeSets.get(2);
        Element parameter = changeSets.get(3);
        // the other row of the table keeps its normal checksum
        assertThat(configuration.getTextContent()).doesNotContain("${");
        assertThat(configuration.getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "validCheckSum").getLength()).isZero();
        assertThat(configuration.getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "insert").getLength()).isEqualTo(1);
        // the parameter row is alone, with validCheckSum ANY first and then the precondition, as the schema wants
        assertThat(parameter.getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "insert").getLength()).isEqualTo(1);
        assertThat(parameter.getTextContent()).contains("ANY");
        Element first = firstElement(parameter);
        assertThat(first.getLocalName()).isEqualTo("validCheckSum");
        assertThat(first.getTextContent()).isEqualTo("ANY");
        assertMarkRanUnlessReleaseRan(parameter, "release-1.17.0", "db/changelog/tenant/release-markers.xml");
        assertThat(parameter.getAttribute("id")).isEqualTo("1.18.0-dml-4");
    }

    @Test
    void removesAChangeSetThatOnlyHadTheParameterRow() throws Exception {
        Document dml = parse(HEADER + """
                    <changeSet author="someone" id="1">
                        <insert tableName="c_configuration">
                            <column name="id" valueNumeric="1"/>
                            <column name="value" valueNumeric="914725803"/>
                        </insert>
                    </changeSet>
                </databaseChangeLog>
                """);

        AggregatedChangelogPostProcessor.restoreChangelogParameters(dml,
                AggregatedChangelogPostProcessor.TENANT_CHANGELOG_PARAMETER_PLACEHOLDERS);

        List<Element> changeSets = AggregatedChangelogPostProcessor.changeSets(dml);
        assertThat(changeSets).hasSize(1);
        assertThat(firstElement(changeSets.get(0)).getLocalName()).isEqualTo("validCheckSum");
    }

    @Test
    void refusesAParameterPlaceholderThatIsNotFoundExactlyOnce() throws Exception {
        Document dml = parse(RAW_DML);

        assertThatThrownBy(() -> AggregatedChangelogPostProcessor.restoreChangelogParameters(dml, Map.of("p", "424242")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("found it 0 times");
        assertThatThrownBy(() -> AggregatedChangelogPostProcessor.restoreChangelogParameters(dml, Map.of("p", "1")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("found it");
    }

    @Test
    void leavesOptionalTrigramIndexesToTheStandaloneMigration() throws Exception {
        Path tenant = raw.resolve("tenant");
        Files.writeString(tenant.resolve("ddl.xml"), RAW_DDL.replace("ix_parent", "m_client_account_no_trgm_idx"), StandardCharsets.UTF_8);
        Files.writeString(tenant.resolve(AggregatedChangelogPostProcessor.POSTGRESQL_EXTENSIONS_FILE), "pg_trgm\n", StandardCharsets.UTF_8);
        Files.writeString(tenant.resolve(AggregatedChangelogPostProcessor.INDEXES_FILE),
                "m_client\tm_client_external_id_trgm_idx\tfalse\tlower(external_id)\t\n", StandardCharsets.UTF_8);
        AggregatedChangelogPostProcessor.process("postgresql", raw, out, "1.18.0");
        assertThat(Files.readString(out.resolve("tenant/ddl.xml"), StandardCharsets.UTF_8)).doesNotContain("trgm").contains("createTable");
    }

    @Test
    void startsThePostgresqlSchemaWithTheExtensionsOfTheSource() throws Exception {
        Path tenant = raw.resolve("tenant");
        Files.writeString(tenant.resolve(AggregatedChangelogPostProcessor.POSTGRESQL_EXTENSIONS_FILE), "uuid-ossp\n",
                StandardCharsets.UTF_8);

        AggregatedChangelogPostProcessor.process("postgresql", raw, out, "1.18.0");

        List<Element> tenantDdl = AggregatedChangelogPostProcessor
                .changeSets(AggregatedChangelogPostProcessor.parse(out.resolve("tenant/ddl.xml")));
        assertThat(tenantDdl.get(0).getTextContent().trim()).isEqualTo("CREATE EXTENSION IF NOT EXISTS \"uuid-ossp\"");
        assertThat(tenantDdl.get(0).getAttribute("id")).isEqualTo("1.18.0-ddl-1");
        assertThat(AggregatedChangelogPostProcessor.changeSets(AggregatedChangelogPostProcessor.parse(out.resolve("tenant-store/ddl.xml")))
                .get(0).getTextContent()).doesNotContain("EXTENSION");
        Document ddl = parse(RAW_DDL);
        assertThatThrownBy(() -> AggregatedChangelogPostProcessor.addPostgresqlExtensionChangeSets(ddl, List.of("x\"; DROP TABLE y")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void leavesTheSchemaAloneWithoutACharsetFile() throws Exception {
        Document ddl = parse(RAW_DDL);

        AggregatedChangelogPostProcessor.addDatabaseCharsetChangeSet(ddl, List.of());

        assertThat(AggregatedChangelogPostProcessor.changeSets(ddl)).hasSize(3);
    }

    private static final String INSTALL_TIME_DML = HEADER + """
                <changeSet author="someone" id="1">
                    <insert tableName="job">
                        <column name="id" valueNumeric="1"/>
                        <column name="create_time" valueDate="2026-12-11T20:14:33.765324"/>
                        <column name="previous_run_start_time" valueDate="2013-09-23T00:00:00"/>
                    </insert>
                    <insert tableName="job">
                        <column name="id" valueNumeric="2"/>
                        <column name="create_time" value="2026-12-11T20:15:01"/>
                        <column name="previous_run_start_time" value="2026-12-11T20:15:03"/>
                    </insert>
                    <insert tableName="m_appuser">
                        <column name="id" valueNumeric="1"/>
                        <column name="last_time_password_updated" valueDate="2026-12-11"/>
                        <column name="firstname" value="2026-12-12"/>
                    </insert>
                </changeSet>
            </databaseChangeLog>
            """;

    @Test
    void givesInstallTimeValuesTheirFunctionBack() throws Exception {
        Document dml = parse(INSTALL_TIME_DML);

        AggregatedChangelogPostProcessor.restoreInstallTimeValues(dml, "postgresql",
                List.of("2026-12-11T20:14:30.123456\t2026-12-11T20:15:01.500"));

        NodeList columns = dml.getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "column");
        List<String> values = new ArrayList<>();
        for (int i = 0; i < columns.getLength(); i++) {
            Element column = (Element) columns.item(i);
            String attribute = List.of("valueNumeric", "valueComputed", "valueDate", "value").stream().filter(column::hasAttribute)
                    .findFirst().orElseThrow();
            values.add(attribute + "=" + column.getAttribute(attribute));
        }
        // in the window (whole seconds): back to the function; before it, or after the end second: kept
        assertThat(values).containsExactly("valueNumeric=1", "valueComputed=NOW()", "valueDate=2013-09-23T00:00:00", "valueNumeric=2",
                "valueComputed=NOW()", "value=2026-12-11T20:15:03", "valueNumeric=1", "valueComputed=CURRENT_DATE", "value=2026-12-12");
    }

    @Test
    void usesTheMysqlDateFunctionAndLeavesValuesWithoutAWindowAlone() throws Exception {
        Document dml = parse(INSTALL_TIME_DML);
        AggregatedChangelogPostProcessor.restoreInstallTimeValues(dml, "mysql", List.of("2026-12-11T20:14:30\t2026-12-12T00:00:01"));
        assertThat(column(dml, "last_time_password_updated").getAttribute("valueComputed")).isEqualTo("CURDATE()");
        assertThat(column(dml, "firstname").getAttribute("valueComputed")).isEqualTo("CURDATE()");

        Document untouched = parse(INSTALL_TIME_DML);
        AggregatedChangelogPostProcessor.restoreInstallTimeValues(untouched, "mysql", List.of());
        assertThat(column(untouched, "last_time_password_updated").getAttribute("valueDate")).isEqualTo("2026-12-11");

        assertThatThrownBy(() -> AggregatedChangelogPostProcessor.restoreInstallTimeValues(parse(INSTALL_TIME_DML), "mysql",
                List.of("2026-12-11T20:14:30"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void leavesTheRuntimeTenantStoreRowsOut() throws Exception {
        Files.writeString(raw.resolve("tenant-store/dml.xml"), HEADER + """
                    <changeSet author="someone" id="1">
                        <insert tableName="tenant_server_connections">
                            <column name="id" valueNumeric="1"/>
                            <column name="schema_password" value="encrypted"/>
                        </insert>
                    </changeSet>
                    <changeSet author="someone" id="2">
                        <insert tableName="tenants">
                            <column name="id" valueNumeric="1"/>
                        </insert>
                    </changeSet>
                    <changeSet author="someone" id="3">
                        <insert tableName="timezones">
                            <column name="id" valueNumeric="1"/>
                        </insert>
                    </changeSet>
                </databaseChangeLog>
                """, StandardCharsets.UTF_8);

        AggregatedChangelogPostProcessor.process("mysql", raw, out, "1.18.0");

        String tenantStore = Files.readString(out.resolve("tenant-store/dml.xml"), StandardCharsets.UTF_8);
        assertThat(tenantStore).contains("tableName=\"timezones\"").doesNotContain("tenant_server_connections", "tableName=\"tenants\"");
        assertThat(AggregatedChangelogPostProcessor.changeSets(AggregatedChangelogPostProcessor.parse(out.resolve("tenant-store/dml.xml"))))
                .hasSize(1);
        // only the tenant store is affected
        assertThat(Files.readString(out.resolve("tenant/dml.xml"), StandardCharsets.UTF_8)).contains("m_role_permission");
    }

    private Document parse(String changelog) throws Exception {
        Path file = Files.createTempFile(raw, "changelog", ".xml");
        Files.writeString(file, changelog, StandardCharsets.UTF_8);
        return AggregatedChangelogPostProcessor.parse(file);
    }

    private static Element column(Document changelog, String name) {
        NodeList columns = changelog.getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "column");
        for (int i = 0; i < columns.getLength(); i++) {
            Element column = (Element) columns.item(i);
            if (name.equals(column.getAttribute("name"))) {
                return column;
            }
        }
        throw new IllegalArgumentException("No column " + name);
    }

    @Test
    void rejectsABadReleaseOrDatabaseType() {
        assertThatThrownBy(() -> AggregatedChangelogPostProcessor.process("postgresql", raw, out, "1.18"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AggregatedChangelogPostProcessor.process("oracle", raw, out, "1.18.0"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AggregatedChangelogPostProcessor.process("postgresql", raw, out, "1.18.0", "1.17"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void skipsEveryChangeSetOnADatabaseThatHasThePreviousRelease() throws Exception {
        AggregatedChangelogPostProcessor.process("postgresql", raw, out, "1.18.0", "1.17.0");

        for (String database : AggregatedChangelogPostProcessor.DATABASES) {
            for (String kind : List.of("ddl", "dml", "fk")) {
                Document changelog = AggregatedChangelogPostProcessor.parse(out.resolve(database).resolve(kind + ".xml"));
                List<Element> changeSets = AggregatedChangelogPostProcessor.changeSets(changelog);
                assertThat(changeSets).isNotEmpty();
                for (Element changeSet : changeSets) {
                    assertMarkRanUnlessReleaseRan(changeSet, "release-1.17.0", "db/changelog/" + database + "/release-markers.xml");
                }
            }
        }
    }

    @Test
    void leavesThePreconditionsOutWithoutAPreviousRelease() throws Exception {
        AggregatedChangelogPostProcessor.process("postgresql", raw, out, "1.18.0", AggregatedChangelogPostProcessor.NO_PREVIOUS_RELEASE);

        Document ddl = AggregatedChangelogPostProcessor.parse(out.resolve("tenant").resolve("ddl.xml"));
        assertThat(ddl.getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "preConditions").getLength()).isZero();
    }

    @Test
    void guardUsesTheMarkerOfEachDatabaseAndIsRemovedWithoutAPreviousRelease() throws Exception {
        for (String database : AggregatedChangelogPostProcessor.DATABASES) {
            AggregatedChangelogPostProcessor.writeShared(out, database, "1.18.0", "1.17.0");
            Path guard = out.resolve("guard.xml");
            assertThat(Files.readString(guard)).contains("db/changelog/" + database + "/guard.xml",
                    "db/changelog/" + database + "/release-markers.xml", "release-1.17.0");
            AggregatedChangelogPostProcessor.writeShared(out, database, "1.18.0", "none");
            assertThat(guard).doesNotExist();
        }
        assertThat(Files.readString(out.resolve("default-tenant.xml"))).doesNotContain("preConditions");
    }

    @Test
    void generatedDefaultTenantChangelogHasTheSamePreconditions() throws Exception {
        Path file = out.resolve("default-tenant.xml");
        AggregatedChangelogPostProcessor.writeShared(out, "tenant-store", "1.19.0", "1.18.0");
        String guard = Files.readString(out.resolve("guard.xml"));
        assertThat(guard).contains("1.19.0-guard", "release-1.18.0", "db/changelog/tenant-store/release-markers.xml",
                "SELECT COUNT(*) FROM DATABASECHANGELOG", "onFail=\"HALT\"");
        List<Element> changeSets = AggregatedChangelogPostProcessor.changeSets(AggregatedChangelogPostProcessor.parse(file));
        assertThat(changeSets).isNotEmpty();
        for (Element changeSet : changeSets) {
            assertThat(changeSet.getAttribute("id")).startsWith("1.19.0-default-tenant-");
            assertMarkRanUnlessReleaseRan(changeSet, "release-1.18.0", AggregatedChangelogPostProcessor.releaseMarkerFile("tenant-store"));
            // a changeset with a changelog parameter must accept any checksum, or a changed property stops the next
            // start
            boolean usesParameter = changeSet.getTextContent().contains("${") || hasParameterAttribute(changeSet);
            boolean anyCheckSum = "validCheckSum".equals(firstElement(changeSet).getLocalName())
                    && "ANY".equals(firstElement(changeSet).getTextContent());
            assertThat(anyCheckSum).as("validCheckSum ANY on %s", changeSet.getAttribute("id")).isEqualTo(usesParameter);
        }
    }

    private static boolean hasParameterAttribute(Element parent) {
        NodeList all = parent.getElementsByTagNameNS("*", "*");
        for (int i = 0; i < all.getLength(); i++) {
            var attributes = all.item(i).getAttributes();
            for (int j = 0; j < attributes.getLength(); j++) {
                if (attributes.item(j).getNodeValue().contains("${")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void assertMarkRanUnlessReleaseRan(Element changeSet, String markerId, String markerFile) {
        Element preConditions = (Element) changeSet.getElementsByTagNameNS(AggregatedChangelogPostProcessor.NAMESPACE, "preConditions")
                .item(0);
        assertThat(preConditions).as("preconditions of %s", changeSet.getAttribute("id")).isNotNull();
        // only validCheckSum may come before the preconditions
        for (Node node = preConditions.getPreviousSibling(); node != null; node = node.getPreviousSibling()) {
            if (node instanceof Element element) {
                assertThat(element.getLocalName()).as("element before the preconditions of %s", changeSet.getAttribute("id"))
                        .isEqualTo("validCheckSum");
            }
        }
        assertThat(preConditions.getAttribute("onFail")).isEqualTo("MARK_RAN");
        Element not = firstElement(preConditions);
        assertThat(not.getLocalName()).isEqualTo("not");
        Element changeSetExecuted = firstElement(not);
        assertThat(changeSetExecuted.getLocalName()).isEqualTo("changeSetExecuted");
        assertThat(changeSetExecuted.getAttribute("id")).isEqualTo(markerId);
        assertThat(changeSetExecuted.getAttribute("author")).isEqualTo("fineract");
        assertThat(changeSetExecuted.getAttribute("changeLogFile")).isEqualTo(markerFile);
    }

    private static Element firstElement(Element parent) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element element) {
                return element;
            }
        }
        throw new IllegalArgumentException("No child element in " + parent.getLocalName());
    }
}
