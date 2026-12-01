package org.example.sourcecodeanalyser.frontend;

import org.example.sourcecodeanalyser.frontend.FrontendTestSupport.Analyzed;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.FunctionInfo;
import org.example.sourcecodeanalyser.model.frontend.ReactAnalysis.ApiInteractionInfo;
import org.example.sourcecodeanalyser.model.frontend.ReactAnalysis.ComponentInfo;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.example.sourcecodeanalyser.frontend.FrontendTestSupport.analyze;
import static org.example.sourcecodeanalyser.frontend.FrontendTestSupport.ops;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReactAnalyzerTest {

    private static final String FORM = """
            import React, { useState, useEffect } from 'react';
            import { save } from './service';

            export default function Form({ title, onDone = () => {} }) {
              const [value, setValue] = useState('');
              const [busy, setBusy] = useState(false);
              const trimmed = value.trim();

              useEffect(() => {
                document.title = title;
              }, [title]);

              const handleChange = (event) => setValue(event.target.value);

              async function handleSubmit(event) {
                event.preventDefault();
                setBusy(true);
                await save(value);
                setBusy(false);
                onDone();
              }

              return (
                <form onSubmit={handleSubmit}>
                  <input value={value} onChange={handleChange} />
                  {busy ? <Spinner size={2} /> : <Button label="Save" onClick={() => onDone()} />}
                  {trimmed && <Hint text={trimmed} />}
                </form>
              );
            }
            """;

    // ---------------------------------------------------------------- 10. state and hooks

    @Test
    void exportDefaultFunctionComponentIsDetectedWithPropsAndState() {
        ComponentInfo c = analyze(FORM, "Form.jsx").react().components().get(0);

        assertEquals("Form", c.name());
        assertTrue(c.exported());
        assertTrue(c.defaultExport());
        assertEquals("Form", c.function());
        assertEquals(List.of("title", "onDone"), c.props());

        assertEquals(2, c.state().size());
        assertEquals("value", c.state().get(0).name());
        assertEquals("setValue", c.state().get(0).setter());
        assertEquals("''", c.state().get(0).initialValue());
        assertEquals("false", c.state().get(1).initialValue(), "the string \"false\" is real information");
    }

    @Test
    void hooksListDependenciesAndReferenceCallbacksById() {
        Analyzed a = analyze(FORM, "Form.jsx");
        var effect = a.react().hooks().stream().filter(h -> h.name().equals("useEffect")).findFirst().orElseThrow();

        assertEquals(2, effect.arguments().size());
        assertTrue(effect.arguments().get(0).startsWith("<fn Form."), effect.arguments().get(0));
        assertEquals("[title]", effect.arguments().get(1));
        assertEquals("Form", effect.component());
        assertFalse(effect.custom());
    }

    @Test
    void customHooksAreDetectedWithTheirOwnState() {
        Analyzed a = analyze("""
                import { useState } from 'react';
                export function useCounter(start) {
                  const [count, setCount] = useState(start);
                  const inc = () => setCount(count + 1);
                  return { count, inc };
                }
                """, "useCounter.js");

        var hook = a.react().customHooks().get(0);
        assertEquals("useCounter", hook.name());
        assertEquals("useCounter", hook.function());
        assertTrue(hook.exported());
        assertEquals("count", hook.state().get(0).name());
        assertEquals(List.of("count"), a.function("useCounter.inc").reads());
        assertEquals(List.of("count"), a.function("useCounter.inc").writes());
    }

    // ---------------------------------------------------------------- 11. event handlers

    @Test
    void eventHandlersResolveToCanonicalFunctionIds() {
        ComponentInfo c = analyze(FORM, "Form.jsx").react().components().get(0);

        var submit = c.handlers().stream().filter(h -> h.event().equals("onSubmit")).findFirst().orElseThrow();
        assertEquals("form", submit.element());
        assertEquals("Form.handleSubmit", submit.function());
        assertNull(submit.expression());

        var change = c.handlers().stream().filter(h -> h.event().equals("onChange")).findFirst().orElseThrow();
        assertEquals("Form.handleChange", change.function());
    }

    @Test
    void handlerFunctionsKnowTheirComponentAndStateUse() {
        Analyzed a = analyze(FORM, "Form.jsx");
        FunctionInfo submit = a.function("Form.handleSubmit");

        assertEquals("Form", submit.component());
        assertEquals("Form", submit.parent());
        assertEquals(List.of("busy", "busy"), ops(submit, "state").stream().map(s -> s.state()).toList());
        assertEquals(List.of("true", "false"), ops(submit, "state").stream().map(s -> s.expr()).toList());
        assertEquals(List.of("busy"), submit.writes());
        assertTrue(submit.reads().containsAll(List.of("value", "onDone")), "reads state and props: " + submit.reads());
    }

    // ---------------------------------------------------------------- component structure

    @Test
    void childComponentsPropsAndConditionalRenderingAreCaptured() {
        ComponentInfo c = analyze(FORM, "Form.jsx").react().components().get(0);

        assertEquals(List.of("Spinner", "Button", "Hint"),
                c.renders().stream().map(r -> r.component()).toList());
        assertEquals(List.of("size=2"), c.renders().get(0).props());
        assertTrue(c.renders().get(1).props().get(1).startsWith("onClick=<fn Form."));
        assertEquals(List.of("text=trimmed"), c.renders().get(2).props());

        assertEquals(2, c.conditionalRendering().size());
        assertEquals("busy", c.conditionalRendering().get(0).condition());
        assertEquals(List.of("Spinner", "Button"), c.conditionalRendering().get(0).renders());
        assertEquals("trimmed", c.conditionalRendering().get(1).condition());

        assertEquals("trimmed", c.derived().get(0).name());
        assertEquals(List.of("value"), c.derived().get(0).from());
    }

    @Test
    void variableAndMemoComponentsAndMountsAreDetected() {
        Analyzed a = analyze("""
                import React from 'react';
                import { createRoot } from 'react-dom/client';
                const Row = ({ item }) => <li>{item}</li>;
                export default React.memo(Row);
                const AppContext = React.createContext(null);
                createRoot(document.getElementById('root')).render(<Row item="x" />);
                """, "Row.jsx");

        ComponentInfo row = a.react().components().get(0);
        assertEquals("Row", row.name());
        assertTrue(row.defaultExport(), "export default React.memo(Row)");
        assertEquals(1, a.react().mounts().size());
        assertEquals("react-root", a.react().mounts().get(0).kind());
        assertEquals("Row", a.react().mounts().get(0).rendered());
        assertEquals("AppContext", a.react().contexts().get(0).name());
    }

    // ---------------------------------------------------------------- 12. API interactions

    @Test
    void fetchCallsInPlainFunctionsAreFoundWithMethodBodyHeadersAndErrorHandling() {
        Analyzed a = analyze("""
                const BASE = '/o/api';
                export async function create(payload) {
                  try {
                    const response = await fetch(`${BASE}/items`, {
                      method: 'POST',
                      headers: { 'Content-Type': 'application/json', Authorization: token },
                      body: JSON.stringify(payload),
                    });
                    return response.json();
                  } catch (e) {
                    throw e;
                  }
                }
                export const list = (page) => fetch(`${BASE}/items?page=${page}`).then((r) -> r);
                """.replace("(r) -> r", "(r) => r"), "api.js");

        ApiInteractionInfo post = a.react().apiInteractions().get(0);
        assertEquals("fetch", post.client());
        assertEquals("POST", post.method());
        assertEquals("/o/api/items", post.endpoint(), "constant BASE is resolved statically");
        assertFalse(post.dynamic());
        assertEquals("create", post.owner());
        assertEquals("JSON.stringify(payload)", post.body());
        assertEquals("'application/json'", post.headers().get("Content-Type"));
        assertEquals("token", post.headers().get("Authorization"));
        assertEquals("response", post.result());
        assertEquals("try/catch", post.errorHandling());

        ApiInteractionInfo get = a.react().apiInteractions().get(1);
        assertEquals("GET", get.method());
        assertEquals("/o/api/items?page=${page}", get.endpoint(), "unresolved parts stay as source expressions");
        assertTrue(get.dynamic());
        assertEquals("${page}", get.queryParams().get("page"), "a query value built from a template stays a source expression");
        assertEquals("list", get.owner());
        assertTrue(get.responseHandling().startsWith(".then(<fn list."), get.responseHandling());
        assertNull(get.errorHandling(), "no catch exists, so none is claimed");
    }

    @Test
    void axiosInstancesAndShorthandQueryParamsAreUnderstood() {
        Analyzed a = analyze("""
                import axios from 'axios';
                const client = axios.create({ baseURL: '/o/headless', timeout: 5000 });
                export function find(page, size) {
                  return client.get('/items', { params: { page, size } });
                }
                export function remove(id) {
                  return client.delete(`/items/${id}`);
                }
                const cache = new Map();
                export function lookup(key) { return cache.get(key); }
                """, "svc.js");

        assertEquals("/o/headless", a.react().axiosInstances().get(0).baseUrl());
        assertEquals("5000", a.react().axiosInstances().get(0).timeout());

        assertEquals(2, a.react().apiInteractions().size(), "cache.get(key) is not an HTTP call");
        ApiInteractionInfo find = a.react().apiInteractions().get(0);
        assertEquals("GET", find.method());
        assertEquals("/items", find.endpoint());
        assertEquals("page", find.queryParams().get("page"));
        assertEquals("size", find.queryParams().get("size"));
        assertEquals("DELETE", a.react().apiInteractions().get(1).method());
        assertTrue(a.react().apiInteractions().get(1).dynamic());
    }

    // ---------------------------------------------------------------- 17. duplicate function consolidation

    @Test
    void functionsExistOnceAndAreOnlyReferencedByIdFromReactSections() {
        Analyzed a = analyze(FORM, "Form.jsx");

        Set<String> ids = a.functions().functions().stream().map(FunctionInfo::id).collect(Collectors.toSet());
        assertEquals(a.functions().functions().size(), ids.size(), "function ids are unique");

        // ReactAnalysis no longer carries function records at all
        assertTrue(java.util.Arrays.stream(a.react().getClass().getRecordComponents())
                .noneMatch(rc -> rc.getName().equals("functions")));

        // every reference from React sections resolves to a canonical record
        Set<String> referenced = new HashSet<>();
        a.react().components().forEach(c -> {
            referenced.add(c.function());
            c.handlers().forEach(h -> { if (h.function() != null) referenced.add(h.function()); });
        });
        a.react().hooks().forEach(h -> { if (h.owner() != null) referenced.add(h.owner()); });
        assertTrue(ids.containsAll(referenced), "dangling references: " + referenced);
    }

    @Test
    void anonymousCallbacksWithEqualNamesAreNotMerged() {
        Analyzed a = analyze("""
                export default function C() {
                  const a = [1].map((x) => x);
                  const b = [2].map((x) => x);
                  return <div onClick={() => a} onBlur={() => b} />;
                }
                """, "C.jsx");
        long anonymous = a.functions().functions().stream().filter(f -> f.name() == null).count();
        assertEquals(4, anonymous);
        assertEquals(4, a.functions().functions().stream().filter(f -> f.name() == null)
                .map(FunctionInfo::id).distinct().count());
    }
}
