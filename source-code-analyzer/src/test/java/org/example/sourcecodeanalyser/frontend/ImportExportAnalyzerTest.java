package org.example.sourcecodeanalyser.frontend;

import org.example.sourcecodeanalyser.frontend.FrontendTestSupport.Analyzed;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.example.sourcecodeanalyser.frontend.FrontendTestSupport.analyze;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImportExportAnalyzerTest {

    @Test
    void importsKeepStructuredSpecifiersAndOmitRedundantImportedName() {
        Analyzed a = analyze("""
                import React, { useState, memo as m } from 'react';
                import * as svc from './service';
                """, "m.js");
        var react = a.imports().imports().get(0);
        assertEquals("react", react.source());
        assertEquals("default", react.structuredSpecifiers().get(0).kind());
        assertNull(react.structuredSpecifiers().get(1).importedName(), "same as localName, so absent");
        assertEquals("useState", react.structuredSpecifiers().get(1).effectiveImportedName());
        assertEquals("memo", react.structuredSpecifiers().get(2).importedName());
        assertEquals("m", react.structuredSpecifiers().get(2).localName());
        assertEquals("namespace", a.imports().imports().get(1).structuredSpecifiers().get(0).kind());
    }

    @Test
    void defaultExportsNowCarryTheirLocalNames() {
        assertEquals(List.of("Foo"), exportNames("export default function Foo() {}"));
        assertEquals(List.of("Bar"), exportNames("class Bar {}\nexport default Bar;"));
        assertEquals(List.of("Baz"), exportNames("const Baz = () => 1;\nexport default memo(Baz);"));
    }

    private List<String> exportNames(String source) {
        return analyze(source, "m.js").imports().exports().stream()
                .filter(e -> e.kind().startsWith("DEFAULT")).findFirst().orElseThrow().names();
    }

    @Test
    void requireAndDynamicImportAreRecordedWithTheirLoader() {
        Analyzed a = analyze("""
                const fs = require('fs');
                async function lazy() { return import('./heavy'); }
                """, "m.js");
        List<ImportExportAnalysis.ImportInfo> imports = a.imports().imports();
        assertEquals(2, imports.size());
        assertEquals("require", imports.get(0).loader());
        assertEquals("fs", imports.get(0).source());
        assertEquals("dynamic", imports.get(1).loader());
        assertTrue(imports.get(1).source().equals("./heavy"));
    }
}
