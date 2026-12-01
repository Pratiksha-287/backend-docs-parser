package org.example.sourcecodeanalyser.frontend;

import org.example.sourcecodeanalyser.frontend.FrontendTestSupport.Analyzed;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.FlowStep;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.FunctionInfo;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.ParameterInfo;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.example.sourcecodeanalyser.frontend.FrontendTestSupport.analyze;
import static org.example.sourcecodeanalyser.frontend.FrontendTestSupport.ops;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FunctionAnalyzerTest {

    // ---------------------------------------------------------------- 1. named functions

    @Test
    void namedFunctionsHaveKindIdAndSourceRange() {
        Analyzed a = analyze("""
                export function add(a, b) {
                  return a + b;
                }

                const mul = (a, b) => a * b;

                function* gen() { yield 1; }
                """, "m.js");

        FunctionInfo add = a.function("add");
        assertEquals("DECLARATION", add.kind());
        assertEquals("add", add.name());
        assertTrue(add.exported());
        assertEquals(1, add.source().startLine());
        assertEquals(3, add.source().endLine());

        FunctionInfo mul = a.function("mul");
        assertEquals("ARROW", mul.kind());
        assertEquals(5, mul.source().startLine());
        assertFalse(mul.exported());

        assertTrue(a.function("gen").generator());
    }

    // ---------------------------------------------------------------- 2. anonymous callbacks

    @Test
    void anonymousCallbacksAreDistinguishableAndKeepTheirOwner() {
        Analyzed a = analyze("""
                function run(items) {
                  items.map((x) => x * 2);
                  items.filter((x) => x > 1);
                  setTimeout(function () { items.pop(); }, 10);
                }
                """, "m.js");

        List<FunctionInfo> callbacks = a.functions().functions().stream()
                .filter(f -> f.callbackOf() != null).toList();

        assertEquals(3, callbacks.size());
        Set<String> ids = new HashSet<>();
        callbacks.forEach(c -> {
            assertEquals("run", c.parent());
            assertNull(c.name());
            ids.add(c.id());
        });
        assertEquals(3, ids.size(), "every callback has a unique id");
        assertEquals(Set.of("items.map", "items.filter", "setTimeout"),
                new HashSet<>(callbacks.stream().map(FunctionInfo::callbackOf).toList()));
        // the call steps reference the callbacks they pass
        assertTrue(ops(a.function("run"), "call").stream().allMatch(s -> s.fn() != null && s.fn().size() == 1));
    }

    // ---------------------------------------------------------------- 3. nested functions

    @Test
    void nestedFunctionsAreSeparateRecordsWithParentChain() {
        Analyzed a = analyze("""
                function outer() {
                  function inner() {
                    const deepest = () => 1;
                    return deepest();
                  }
                  return inner();
                }
                """, "m.js");

        assertEquals("outer", a.function("outer.inner").parent());
        assertEquals("outer.inner", a.function("outer.inner.deepest").parent());
        assertNull(a.function("outer").parent());
        assertEquals(List.of("outer.inner"), ops(a.function("outer"), "fn").get(0).fn());
    }

    @Test
    void sameNamedFunctionsInDifferentScopesStayDistinct() {
        Analyzed a = analyze("""
                function A() { const handle = () => 1; }
                function B() { const handle = () => 2; }
                """, "m.js");
        assertNotNull(a.function("A.handle"));
        assertNotNull(a.function("B.handle"));
    }

    // ---------------------------------------------------------------- 4/5. parameters

    @Test
    void destructuredDefaultAndRestParametersAreSemantic() {
        Analyzed a = analyze("""
                interface User { id: number; name: string }
                export function updateUser({ id, name }: User, options = {}, ...extra: string[]): Promise<User> {
                  return null;
                }
                """, "m.ts");

        FunctionInfo f = a.function("updateUser");
        List<ParameterInfo> p = f.parameters();
        assertEquals(3, p.size());

        assertNull(p.get(0).name(), "a destructured parameter has no invented name");
        assertEquals("OBJECT_DESTRUCTURING", p.get(0).kind());
        assertEquals(List.of("id", "name"), p.get(0).properties());
        assertEquals("User", p.get(0).type());

        assertEquals("options", p.get(1).name());
        assertEquals("{}", p.get(1).defaultValue());
        assertFalse(p.get(1).rest());

        assertEquals("extra", p.get(2).name());
        assertTrue(p.get(2).rest());
        assertEquals("string[]", p.get(2).type());
        assertEquals("Promise<User>", f.returnType());

        for (ParameterInfo parameter : p) {
            assertFalse(String.valueOf(parameter).contains("Pat"), "no AST class names: " + parameter);
        }
    }

    @Test
    void renamedNestedAndArrayDestructuringAreKeptAsWritten() {
        Analyzed a = analyze("""
                function f({ a: b, c = 3, d: { e }, ...others }, [x, , y = 2]) {}
                """, "m.js");
        List<ParameterInfo> p = a.function("f").parameters();
        assertEquals(List.of("a: b", "c = 3", "d: { e }", "...others"), p.get(0).properties());
        assertEquals("ARRAY_DESTRUCTURING", p.get(1).kind());
        assertEquals(List.of("x", "", "y = 2"), p.get(1).properties());
    }

    @Test
    void typeScriptConstructorParameterPropertiesKeepTheirAccessModifier() {
        Analyzed a = analyze("""
                class Store {
                  constructor(private readonly limit: number = 10, public name: string) {}
                }
                """, "m.ts");
        List<ParameterInfo> p = a.function("Store.constructor").parameters();
        assertEquals("private readonly", p.get(0).access());
        assertEquals("number", p.get(0).type());
        assertEquals("10", p.get(0).defaultValue());
        assertEquals("public", p.get(1).access());
        assertEquals("CONSTRUCTOR", a.function("Store.constructor").kind());
    }

    // ---------------------------------------------------------------- 6/7/8. async, return, conditions

    @Test
    void asyncAwaitReturnsAndConditionsAreCapturedInOrder() {
        Analyzed a = analyze("""
                async function load(id) {
                  if (!id) {
                    return null;
                  }
                  const user = await fetchUser(id);
                  if (user.active) {
                    await audit(user);
                  } else {
                    throw new Error('inactive');
                  }
                  return user;
                }
                """, "m.js");

        FunctionInfo f = a.function("load");
        assertTrue(f.async());

        List<String> top = f.flow().stream().map(FlowStep::op).toList();
        assertEquals(List.of("if", "call", "if", "return"), top);

        FlowStep guard = f.flow().get(0);
        assertEquals("!id", guard.expr());
        assertEquals("return", guard.then().get(0).op());
        assertEquals("null", guard.then().get(0).expr());

        FlowStep fetch = f.flow().get(1);
        assertTrue(fetch.await());
        assertEquals("user", fetch.into());
        assertEquals("fetchUser(id)", fetch.expr());

        FlowStep branch = f.flow().get(2);
        assertEquals("user.active", branch.expr());
        assertTrue(branch.then().get(0).await());
        assertEquals("throw", branch.orElse().get(0).op());
        assertEquals("new Error('inactive')", branch.orElse().get(0).expr());

        assertEquals("user", f.flow().get(3).expr());
        assertEquals(List.of("fetchUser", "audit"), f.calls());
    }

    @Test
    void switchLoopsTernariesAndShortCircuitBecomeDecisionSteps() {
        Analyzed a = analyze("""
                function g(kind, list) {
                  switch (kind) {
                    case 'a': first(); break;
                    default: other();
                  }
                  for (const x of list) { visit(x); }
                  while (more()) { step(); }
                  ready && start();
                  const label = kind ? yes() : no();
                }
                """, "m.js");
        FunctionInfo f = a.function("g");
        assertEquals(1, ops(f, "switch").size());
        assertEquals(List.of("'a'", "default"), ops(f, "switch").get(0).cases().stream().map(c -> c.expr()).toList());
        assertEquals(2, ops(f, "loop").size());
        assertTrue(ops(f, "loop").get(0).expr().startsWith("for (const x of list)"));
        assertTrue(ops(f, "if").stream().anyMatch(s -> s.expr().equals("ready")), "&& is a condition");
        assertTrue(ops(f, "assign").stream().anyMatch(s -> "label".equals(s.into())), "ternary init recorded");
    }

    // ---------------------------------------------------------------- 9. try / catch / throw

    @Test
    void tryCatchFinallyAndThrowAreStructured() {
        Analyzed a = analyze("""
                async function save(data) {
                  try {
                    await post(data);
                  } catch (error) {
                    report(error);
                    throw error;
                  } finally {
                    cleanup();
                  }
                }
                """, "m.js");

        FlowStep t = a.function("save").flow().get(0);
        assertEquals("try", t.op());
        assertEquals("post(data)", t.body().get(0).expr());
        assertEquals("error", t.param());
        assertEquals(List.of("call", "throw"), t.handler().stream().map(FlowStep::op).toList());
        assertEquals("cleanup()", t.finalizer().get(0).expr());
    }

    @Test
    void functionWithoutTryHasNoTryStep() {
        Analyzed a = analyze("function plain() { go(); }", "m.js");
        assertTrue(ops(a.function("plain"), "try").isEmpty());
    }

    // ---------------------------------------------------------------- optional chaining and classes

    @Test
    void optionalCallsAreNotMissed() {
        Analyzed a = analyze("function f(o) { o?.method?.(1); }", "m.js");
        assertTrue(a.function("f").calls().contains("o?.method")
                || a.function("f").calls().stream().anyMatch(c -> c.contains("method")));
        assertEquals(1, ops(a.function("f"), "call").size());
    }

    @Test
    void classMethodsGettersAndSettersGetClassQualifiedIds() {
        Analyzed a = analyze("""
                class K {
                  static create() { return new K(); }
                  get size() { return 1; }
                  async run() { await go(); }
                }
                """, "m.js");
        assertEquals("METHOD", a.function("K.create").kind());
        assertEquals("GETTER", a.function("K.size").kind());
        assertTrue(a.function("K.run").async());
    }

    // ---------------------------------------------------------------- source positions with astral characters

    @Test
    void sourceTextStaysAlignedWhenTheFileContainsEmoji() {
        Analyzed a = analyze("""
                const banner = "🎉🎉🎉";
                function greet(name) {
                  return log("🎉 hello " + name);
                }
                """, "m.js");
        FunctionInfo greet = a.function("greet");
        assertEquals(2, greet.source().startLine());
        assertEquals(4, greet.source().endLine());
        assertEquals("log(\"🎉 hello \" + name)", greet.flow().get(0).expr());
    }

    // ---------------------------------------------------------------- budget

    @Test
    void veryLongFunctionsAreCappedAndReportTheOmission() {
        StringBuilder body = new StringBuilder("function big() {\n");
        for (int i = 0; i < 150; i++) {
            body.append("  step").append(i).append("();\n");
        }
        body.append("}\n");
        FunctionInfo f = analyze(body.toString(), "m.js").function("big");
        assertEquals(120, f.flow().size());
        assertEquals(30, f.omittedSteps());
        assertEquals(150, f.calls().size(), "calls still list every callee");
    }
}
