package org.example.sourcecodeanalyser.frontend;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.frontend.FrontendTestSupport.Analyzed;
import org.example.sourcecodeanalyser.model.clientextension.FrontendFileAnalysis;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;
import org.example.sourcecodeanalyser.model.frontend.FrontendSchemaInfo;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.FunctionInfo;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.ParameterInfo;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.Source;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrontendJsonCompactionTest {

    // ---------------------------------------------------------------- 15. omission

    @Test
    void omitFilterDropsNullEmptyAndFalseButNeverNumbersOrMeaningfulStrings() {
        FrontendOmit omit = new FrontendOmit();
        assertTrue(omit.equals(null));
        assertTrue(omit.equals(""));
        assertTrue(omit.equals(List.of()));
        assertTrue(omit.equals(Map.of()));
        assertTrue(omit.equals(Boolean.FALSE));

        assertFalse(omit.equals(Boolean.TRUE));
        assertFalse(omit.equals(0), "zero is a meaningful number");
        assertFalse(omit.equals(0L));
        assertFalse(omit.equals(0.0));
        assertFalse(omit.equals("0"), "the string \"0\" is meaningful");
        assertFalse(omit.equals("false"), "the string \"false\" is meaningful");
        assertFalse(omit.equals(" "));
        assertFalse(omit.equals(List.of("")));
    }

    @Test
    void theIllustratedBeforeAfterExampleCollapsesToTheName() {
        FunctionInfo f = new FunctionInfo(null, "handleSubmit", null, false, false, List.of(), null, null, null,
                null, false, List.of(), List.of(), List.of(), null, List.of(), null);
        assertEquals("{\"name\":\"handleSubmit\"}", JsonSupport.toJson(f));
    }

    // ---------------------------------------------------------------- 16. meaningful values survive

    @Test
    void zeroAndFalseLikeStringsSurviveSerialization() {
        FunctionInfo f = new FunctionInfo("f", "f", "ARROW", true, false,
                List.of(new ParameterInfo("flag", null, List.of(), null, "false", false, null),
                        new ParameterInfo("count", null, List.of(), null, "0", false, null)),
                null, null, null, null, false, List.of(), List.of(), List.of(), new Source(0, 0), List.of(), null);
        String json = JsonSupport.toJson(f);

        assertTrue(json.contains("\"async\":true"), json);
        assertFalse(json.contains("\"generator\""), json);
        assertFalse(json.contains("\"exported\""), json);
        assertTrue(json.contains("\"defaultValue\":\"false\""), json);
        assertTrue(json.contains("\"defaultValue\":\"0\""), json);
        assertTrue(json.contains("\"startLine\":0,\"endLine\":0"), "numeric zero is kept: " + json);
        assertFalse(json.contains("null"), json);
        assertFalse(json.contains("[]"), json);
        assertFalse(json.contains("\"\""), json);
    }

    @Test
    void analyzedStateWithFalseInitialValueKeepsTheText() {
        Analyzed a = FrontendTestSupport.analyze("""
                import { useState } from 'react';
                export default function T() { const [on, setOn] = useState(false); return <i />; }
                """, "T.jsx");
        String json = JsonSupport.toJson(a.react());
        assertTrue(json.contains("\"initialValue\":\"false\""), json);
    }

    // ---------------------------------------------------------------- failure / no-findings distinction

    @Test
    void failedNoFindingsAndFindingsAreDistinguishable() {
        String failed = JsonSupport.toJson(new FrontendFileAnalysis("a.js", false, "Unexpected token", null, null, null));
        String empty = JsonSupport.toJson(new FrontendFileAnalysis("b.js", true, null, null, null, null));

        assertTrue(failed.contains("\"failed\":true"), failed);
        assertTrue(failed.contains("\"errorMessage\":\"Unexpected token\""), failed);
        assertFalse(failed.contains("successful"), failed);

        assertEquals("{\"filePath\":\"b.js\"}", empty, "analyzed, nothing found");
    }

    // ---------------------------------------------------------------- the rule is attached to the frontend models only

    @Test
    void everyFrontendRecordCarriesTheFrontendOmissionRule() throws Exception {
        Path models = Path.of("src/main/java/org/example/sourcecodeanalyser/model/frontend");
        List<Class<?>> records = new ArrayList<>();
        records.add(FrontendFileAnalysis.class);
        try (Stream<Path> files = Files.list(models)) {
            for (Path file : files.toList()) {
                String name = file.getFileName().toString().replace(".java", "");
                if (name.equals("FrontendOmit")) continue;
                collect(Class.forName("org.example.sourcecodeanalyser.model.frontend." + name), records);
            }
        }
        assertTrue(records.size() > 25, "expected the frontend record family, found " + records.size());
        for (Class<?> type : records) {
            JsonInclude include = type.getAnnotation(JsonInclude.class);
            assertNotNull(include, type.getName() + " lacks @JsonInclude");
            assertEquals(JsonInclude.Include.CUSTOM, include.value(), type.getName());
            assertEquals(FrontendOmit.class, include.valueFilter(), type.getName());
        }
    }

    private void collect(Class<?> type, List<Class<?>> out) {
        if (type.isRecord()) out.add(type);
        for (Class<?> nested : type.getDeclaredClasses()) collect(nested, out);
    }

    @Test
    void javaModelClassesDoNotUseTheFrontendRule() throws Exception {
        for (String name : List.of("JavaAnalysisResult", "JavaClassInfo", "JavaMethodInfo", "JavaFieldInfo")) {
            Path file = Path.of("src/main/java/org/example/sourcecodeanalyser/model/" + name + ".java");
            if (!Files.exists(file)) {
                file = Path.of("src/main/java/org/example/sourcecodeanalyser/model/java/" + name + ".java");
            }
            if (Files.exists(file)) {
                String source = Files.readString(file);
                assertFalse(source.contains("FrontendOmit") || source.contains("model.frontend"), name);
            }
        }
    }

    @Test
    void schemaDocumentsTheOmissionSemantics() {
        FrontendSchemaInfo schema = FrontendSchemaInfo.current();
        assertEquals("2", schema.version());
        assertTrue(schema.conventions().get(0).contains("A missing boolean is false"));
        assertTrue(schema.conventions().stream().anyMatch(c -> c.contains("\"failed\":true")));
    }

    // ---------------------------------------------------------------- compactness on a realistic file

    @Test
    void realisticFileHasNoNullEmptyOrFalseValuesInItsJson() {
        Analyzed a = FrontendTestSupport.analyze("""
                import React, { useState } from 'react';
                export default function Counter({ start = 0 }) {
                  const [n, setN] = useState(start);
                  const inc = () => setN(n + 1);
                  return <button onClick={inc}>{n}</button>;
                }
                """, "Counter.jsx");
        String json = JsonSupport.toJson(new FrontendFileAnalysis("Counter.jsx", true, null, a.imports(), a.functions(), a.react()));
        for (String noise : List.of("null", ":false", "\"\"", "[]", "{}")) {
            assertFalse(json.contains(noise), "found " + noise + " in " + json);
        }
        assertTrue(json.contains("\"start = 0\""), "default 0 is preserved: " + json);
    }

    @Test
    void sectionsWithoutContentNeverSerializeAsEmptyObjects() {
        FrontendFileAnalysis file = new FrontendFileAnalysis("c.js", true, null,
                new org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis(List.of(), List.of()),
                new FunctionAnalysis(List.of()),
                new org.example.sourcecodeanalyser.model.frontend.ReactAnalysis(List.of(), List.of(), List.of()));
        assertEquals("{\"filePath\":\"c.js\"}", JsonSupport.toJson(file));
    }
}
