package org.example.sourcecodeanalyser.liferay;

import org.example.sourcecodeanalyser.analyzer.liferay.JspAnalyzer;
import org.example.sourcecodeanalyser.analyzer.liferay.LanguageBundleAnalyzer;
import org.example.sourcecodeanalyser.analyzer.liferay.RestApiAnalyzer;
import org.example.sourcecodeanalyser.analyzer.liferay.ServiceXmlAnalyzer;
import org.example.sourcecodeanalyser.model.liferay.JspFileAnalysis;
import org.example.sourcecodeanalyser.model.liferay.LanguageFileAnalysis;
import org.example.sourcecodeanalyser.model.liferay.RestApiAnalysis;
import org.example.sourcecodeanalyser.model.liferay.ServiceBuilderAnalysis;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiferayAnalyzersTest {

    // ---------------------------------------------------------------- service.xml

    private static final String SERVICE_XML = """
            <?xml version="1.0"?>
            <!DOCTYPE service-builder PUBLIC "-//Liferay//DTD Service Builder 7.4.0//EN" "http://www.liferay.com/dtd/liferay-service-builder_7_4_0.dtd">

            <service-builder package-path="com.acme.contracts" dependency-injector="ds">
                <author>Acme</author>
                <namespace>Contracts</namespace>
                <entity name="Contract" local-service="true" remote-service="false" uuid="true" table="CT_Contract">
                    <column name="contractId" type="long" primary="true" />
                    <column name="title" type="String" />
                    <column name="vendorIds" type="Collection" entity="Vendor" mapping-table="Contracts_Vendors" />
                    <order by="asc">
                        <order-column name="title" />
                    </order>
                    <finder name="Title" return-type="Collection">
                        <finder-column name="title" />
                    </finder>
                    <finder name="G_T" return-type="Contract" unique="true">
                        <finder-column name="groupId" />
                        <finder-column name="title" />
                    </finder>
                    <reference package-path="com.liferay.portal" entity="Group" />
                </entity>
                <entity name="Vendor" local-service="true" />
                <exceptions>
                    <exception>NoSuchContract</exception>
                </exceptions>
            </service-builder>
            """;

    @Test
    void serviceXmlGivesEntitiesColumnsFindersAndExceptionsWithoutLoadingTheDtd() {
        ServiceBuilderAnalysis result = new ServiceXmlAnalyzer().analyze("modules/c/service.xml", SERVICE_XML);

        assertNull(result.errorMessage());
        assertEquals("com.acme.contracts", result.packagePath());
        assertEquals("Contracts", result.namespace());
        assertEquals("Acme", result.author());
        assertEquals(List.of("NoSuchContract"), result.exceptions());
        assertEquals(List.of("Contract", "Vendor"), result.entities().stream().map(e -> e.name()).toList());

        ServiceBuilderAnalysis.Entity contract = result.entities().get(0);
        assertEquals("CT_Contract", contract.table());
        assertTrue(contract.localService());
        assertFalse(contract.remoteService());
        assertTrue(contract.uuid());
        assertEquals("title asc", contract.order());
        assertEquals(List.of("com.liferay.portal.Group"), contract.references());
        assertEquals(3, contract.columns().size());
        assertTrue(contract.columns().get(0).primary());
        assertEquals("Contracts_Vendors", contract.columns().get(2).mappingTable());
        assertEquals(List.of("groupId", "title"), contract.finders().get(1).columns());
        assertTrue(contract.finders().get(1).unique());
        assertEquals("Contract", contract.finders().get(1).returnType());
    }

    @Test
    void invalidServiceXmlIsReportedNotThrown() {
        ServiceBuilderAnalysis result = new ServiceXmlAnalyzer().analyze("service.xml", "<service-builder><entity");
        assertNotNull(result.errorMessage());
        assertNull(result.entities());

        assertNotNull(new ServiceXmlAnalyzer().analyze("service.xml", "<other/>").errorMessage());
    }

    // ---------------------------------------------------------------- REST Builder

    @Test
    void restConfigIsFlattened() {
        RestApiAnalysis result = new RestApiAnalyzer().analyzeConfig("modules/api/rest-config.yaml", """
                apiDir: "../api/src/main/java"
                apiPackagePath: com.acme.headless.contracts
                application:
                    baseURI: /headless-contracts
                    className: HeadlessContractsApplication
                    name: Acme.Headless.Contracts
                author: Acme
                """);

        assertEquals("rest-config", result.kind());
        assertEquals("/headless-contracts", result.settings().get("application.baseURI"));
        assertEquals("com.acme.headless.contracts", result.settings().get("apiPackagePath"));
        assertEquals("Acme", result.settings().get("author"));
    }

    @Test
    void restOpenApiGivesOperationsSchemasAndSecurity() {
        RestApiAnalysis result = new RestApiAnalyzer().analyzeOpenApi("modules/api/rest-openapi.yaml", """
                openapi: 3.0.1
                info:
                    title: Contracts API
                    version: v1.0
                    description: Manage contracts
                servers:
                    - url: http://localhost:8080/o/headless-contracts/v1.0
                paths:
                    /contracts:
                        get:
                            operationId: getContractsPage
                            summary: List contracts
                            tags: [Contract]
                        post:
                            operationId: postContract
                            tags: [Contract]
                    /contracts/{contractId}:
                        delete:
                            operationId: deleteContract
                components:
                    schemas:
                        Contract:
                            properties:
                                id: {type: integer}
                                title: {type: string}
                    securitySchemes:
                        oAuth2:
                            type: oauth2
                """);

        assertEquals("rest-openapi", result.kind());
        assertEquals("Contracts API", result.title());
        assertEquals("v1.0", result.version());
        assertEquals(List.of("http://localhost:8080/o/headless-contracts/v1.0"), result.servers());
        assertEquals(3, result.operationCount());
        assertEquals("GET", result.operations().get(0).method());
        assertEquals("/contracts", result.operations().get(0).path());
        assertEquals("getContractsPage", result.operations().get(0).operationId());
        assertEquals(List.of("Contract"), result.operations().get(0).tags());
        assertEquals("Contract", result.schemas().get(0).name());
        assertEquals(List.of("id", "title"), result.schemas().get(0).properties());
        assertEquals(List.of("oAuth2"), result.securitySchemes());
    }

    @Test
    void invalidYamlIsReported() {
        assertNotNull(new RestApiAnalyzer().analyzeOpenApi("x.yaml", "a: [unclosed").errorMessage());
        assertNotNull(new RestApiAnalyzer().analyzeConfig("x.yaml", "a: [unclosed").errorMessage());
    }

    // ---------------------------------------------------------------- Language.properties

    @Test
    void languageFilesAreRecognisedByName() {
        assertEquals("", LanguageBundleAnalyzer.localeOf("Language.properties"));
        assertEquals("es", LanguageBundleAnalyzer.localeOf("Language_es.properties"));
        assertEquals("pt_BR", LanguageBundleAnalyzer.localeOf("Language_pt_BR.properties"));
        assertNull(LanguageBundleAnalyzer.localeOf("Languages.properties"));
        assertNull(LanguageBundleAnalyzer.localeOf("portlet.properties"));
    }

    @Test
    void languageBundleCountsKeysGroupsAndSamples() {
        String content = """
                # comment
                javax.portlet.title.contracts=Contracts
                contract-title=Title
                contract-value = Value
                save=Save
                multi=first \\
                   second
                """;

        LanguageFileAnalysis result = new LanguageBundleAnalyzer().analyze("content/Language.properties", content,
                List.of("de", "es"));

        assertEquals(5, result.keyCount());
        assertEquals(List.of("de", "es"), result.locales());
        assertEquals("Contracts", result.sample().get("javax.portlet.title.contracts"));
        assertEquals("Value", result.sample().get("contract-value"));
        assertEquals("first second", result.sample().get("multi"));
        assertEquals(2, result.groups().get("contract"));
        assertEquals("contract", result.groups().keySet().iterator().next());
    }

    // ---------------------------------------------------------------- JSP

    private static final String JSP = """
            <%--
            /**
             * Copyright (c) Acme
             */
            --%>
            <%--
            Contract list page.
            --%>
            <%@ taglib uri="http://liferay.com/tld/aui" prefix="aui" %>
            <%@ taglib uri="http://xmlns.jcp.org/jsp/jstl/core" prefix="c" %>
            <%@ page contentType="text/html; charset=UTF-8" %>
            <%@ page import="com.acme.service.ContractLocalServiceUtil, java.util.List" %>
            <%@ include file="/init.jsp" %>
            <%-- <aui:input name="commentedOut" /> --%>
            <portlet:renderURL var="viewURL">
                <portlet:param name="mvcRenderCommandName" value="/contracts/view" />
            </portlet:renderURL>
            <portlet:actionURL name="saveContract" var="saveURL" />
            <aui:form action="<%= saveURL %>" method="post">
                <aui:input name="title" />
                <aui:select name="status" />
                <c:forEach items="${contracts}" var="contract">
                    <liferay-ui:message key="contract-title" />
                </c:forEach>
            </aui:form>
            <jsp:include page="/footer.jsp" />
            <react:component module="contracts/ContractTable" />
            <% String x = "a"; %>
            """;

    @Test
    void jspStructureIsDescribedWithoutExecutingIt() {
        JspFileAnalysis result = new JspAnalyzer().analyze("modules/c/view.jsp", JSP);

        assertEquals("Contract list page.", result.description());
        assertEquals("text/html; charset=UTF-8", result.contentType());
        assertEquals(List.of("com.acme.service.ContractLocalServiceUtil", "java.util.List"), result.imports());
        assertEquals(List.of("aui=http://liferay.com/tld/aui", "c=http://xmlns.jcp.org/jsp/jstl/core"), result.taglibs());
        assertEquals(List.of("/init.jsp", "/footer.jsp"), result.includes());
        assertEquals(List.of("renderURL", "actionURL:saveContract"), result.portletUrls());
        assertEquals(List.of("mvcRenderCommandName=/contracts/view"), result.commands());
        assertEquals(List.of("contract-title"), result.messageKeys());
        assertEquals(List.of("title", "status"), result.formFields());
        assertEquals(List.of("contracts/ContractTable"), result.reactModules());
        assertEquals(1, result.tags().get("aui:input"));
        assertEquals(1, result.tags().get("c:forEach"));
        assertFalse(result.formFields().contains("commentedOut"));
        assertEquals(1, result.scriptlets());
        assertEquals(1, result.expressions());
        assertEquals(1, result.elExpressions());
    }

    @Test
    void aJspWithoutScriptletsHasNoCounters() {
        JspFileAnalysis result = new JspAnalyzer().analyze("a.jsp", "<div>plain</div>");
        assertNull(result.scriptlets());
        assertNull(result.expressions());
        assertNull(result.elExpressions());
        assertNull(result.description());
        assertTrue(result.tags().isEmpty());
        assertEquals(Map.of(), result.tags());
    }
}
