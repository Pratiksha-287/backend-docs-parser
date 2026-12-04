package org.example.sourcecodeanalyser.analyzer;

import org.antlr.v4.runtime.CommonToken;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNodeImpl;
import org.example.sourcecodeanalyser.analyzer.python.PythonAnalyzer;
import org.example.sourcecodeanalyser.model.python.PythonClassInfo;
import org.example.sourcecodeanalyser.model.python.PythonFileAnalysis;
import org.example.sourcecodeanalyser.model.python.PythonFunctionInfo;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Builds parse trees by hand in the shape the Python3Parser grammar produces (rule names as in Python3Parser.g4), so
 * the analysis logic is tested without the generated parser.
 */
class PythonAnalyzerTest {

    private static final String[] RULES = {
            "file_input", "stmt", "compound_stmt", "decorated", "decorators", "decorator", "dotted_name", "arglist",
            "argument", "funcdef", "async_funcdef", "classdef", "name", "parameters", "typedargslist", "tfpdef",
            "block", "simple_stmts", "strings", "import_name", "dotted_as_names", "dotted_as_name", "import_from",
            "test"};

    private static ParserRuleContext n(String rule, ParseTree... children) {
        int index = Arrays.asList(RULES).indexOf(rule);
        ParserRuleContext context = new ParserRuleContext() {
            @Override
            public int getRuleIndex() {
                return index;
            }
        };
        for (ParseTree child : children) {
            context.addAnyChild(child);
        }
        return context;
    }

    private static ParseTree t(String text) {
        return new TerminalNodeImpl(new CommonToken(1, text));
    }

    private static ParseTree name(String text) {
        return n("name", t(text));
    }

    private static ParseTree dotted(String... parts) {
        ParseTree[] kids = new ParseTree[parts.length * 2 - 1];
        for (int i = 0; i < parts.length; i++) {
            kids[i * 2] = name(parts[i]);
            if (i < parts.length - 1) {
                kids[i * 2 + 1] = t(".");
            }
        }
        return n("dotted_name", kids);
    }

    private static ParseTree str(String text) {
        return n("strings", t(text));
    }

    private static ParseTree docstring(String text) {
        return n("stmt", n("simple_stmts", str(text), t("\n")));
    }

    private static ParseTree params(String... names) {
        ParseTree[] kids = new ParseTree[names.length * 2 - 1];
        for (int i = 0; i < names.length; i++) {
            ParseTree param = n("tfpdef", name(names[i].replace("*", "")));
            kids[i * 2] = names[i].startsWith("*")
                    ? n("typedargslist", t(names[i].startsWith("**") ? "**" : "*"), param)
                    : param;
            if (i < names.length - 1) {
                kids[i * 2 + 1] = t(",");
            }
        }
        // flat list: star prefixes sit directly in the list in the real grammar
        java.util.List<ParseTree> flat = new java.util.ArrayList<>();
        for (ParseTree kid : kids) {
            if (kid instanceof ParserRuleContext c && "typedargslist".equals(RULES[c.getRuleIndex()])) {
                for (int i = 0; i < c.getChildCount(); i++) {
                    flat.add(c.getChild(i));
                }
            } else {
                flat.add(kid);
            }
        }
        return n("parameters", t("("), n("typedargslist", flat.toArray(new ParseTree[0])), t(")"));
    }

    private static ParseTree funcdef(String name, ParseTree parameters, ParseTree block, String returnType) {
        if (returnType == null) {
            return n("funcdef", t("def"), name(name), parameters, t(":"), block);
        }
        return n("funcdef", t("def"), name(name), parameters, t("->"), n("test", t(returnType)), t(":"), block);
    }

    private static ParseTree decorator(String dottedName, String arguments) {
        String[] parts = dottedName.split("\\.");
        return arguments == null
                ? n("decorator", t("@"), dotted(parts), t("\n"))
                : n("decorator", t("@"), dotted(parts), t("("), n("arglist", n("argument", t(arguments))), t(")"),
                t("\n"));
    }

    private PythonFileAnalysis analyze(ParseTree tree, String source) {
        return new PythonAnalyzer().analyze("app/main.py", tree, RULES, source, 0);
    }

    @Test
    void routesFunctionsAndParametersAreReported() {
        ParseTree getHealth = n("stmt", n("compound_stmt", n("decorated",
                n("decorators", decorator("app.get", "\"/health\"")),
                funcdef("health", params("self", "request", "*args", "**kwargs"),
                        n("block", t("\n"), t("INDENT"), docstring("\"\"\"Liveness probe.\nMore text.\"\"\""),
                                t("DEDENT")), "dict"))));
        ParseTree plain = n("stmt", n("compound_stmt", funcdef("helper", params("a"), n("block", t("pass")), null)));
        ParseTree tree = n("file_input", getHealth, plain, t("<EOF>"));

        PythonFileAnalysis result = analyze(tree, "");

        assertEquals(2, result.functions().size());
        PythonFunctionInfo health = result.functions().get(0);
        assertEquals("health", health.name());
        assertEquals(List.of("request", "*args", "**kwargs"), health.parameters());
        assertEquals("dict", health.returnType());
        assertEquals("Liveness probe.", health.description());
        assertEquals("GET", health.endpoint().method());
        assertEquals("/health", health.endpoint().path());
        assertEquals(List.of("@app.get(\"/health\")"), health.decorators());

        PythonFunctionInfo helper = result.functions().get(1);
        assertNull(helper.endpoint());
        assertEquals(List.of("a"), helper.parameters());
    }

    @Test
    void routeDecoratorUsesTheMethodsArgument() {
        ParseTree tree = n("file_input", n("stmt", n("compound_stmt", n("decorated",
                n("decorators", decorator("bp.route", "'/upload', methods=['POST', 'PUT']")),
                funcdef("upload", params("x"), n("block", t("pass")), null)))));

        PythonFunctionInfo upload = analyze(tree, "").functions().get(0);

        assertEquals("POST|PUT", upload.endpoint().method());
        assertEquals("/upload", upload.endpoint().path());
    }

    @Test
    void classesCarryBasesAndTheirMethods() {
        ParseTree method = n("stmt", n("compound_stmt",
                funcdef("run", params("self", "job"), n("block", t("pass")), null)));
        ParseTree cls = n("stmt", n("compound_stmt", n("classdef", t("class"), name("Worker"), t("("),
                n("arglist", n("argument", t("BaseWorker")), n("argument", t("metaclass=Meta"))), t(")"), t(":"),
                n("block", t("\n"), t("INDENT"), method, t("DEDENT")))));

        PythonFileAnalysis result = analyze(n("file_input", cls), "");

        PythonClassInfo worker = result.classes().get(0);
        assertEquals("Worker", worker.name());
        assertEquals(List.of("BaseWorker"), worker.bases());
        assertEquals(List.of("run"), worker.methods().stream().map(PythonFunctionInfo::name).toList());
        assertEquals(List.of("job"), worker.methods().get(0).parameters());
        assertTrue(result.functions().isEmpty());
    }

    @Test
    void importsFrameworksEnvironmentVariablesAndOutboundCalls() {
        ParseTree importFastApi = n("stmt", n("simple_stmts", n("import_name", t("import"),
                n("dotted_as_names", n("dotted_as_name", dotted("os")), t(","),
                        n("dotted_as_name", dotted("requests"))))));
        ParseTree fromImport = n("stmt", n("simple_stmts", n("import_from", t("from"), dotted("fastapi"),
                t("import"), t("FastAPI"))));
        ParseTree relative = n("stmt", n("simple_stmts", n("import_from", t("from"), t("."), dotted("settings"),
                t("import"), t("X"))));
        String source = """
                import os, requests
                TOKEN = os.environ["API_TOKEN"]
                URL = os.getenv('SERVICE_URL', 'x')
                r = requests.post("https://auth.example.com/token", data={})
                s = requests.get(url)
                """;

        PythonFileAnalysis result = analyze(n("file_input", importFastApi, fromImport, relative), source);

        assertEquals(List.of("os", "requests", "fastapi", ".settings"), result.imports());
        assertEquals(List.of("requests", "FastAPI"), result.frameworks());
        assertEquals(List.of("API_TOKEN", "SERVICE_URL"), result.environmentVariables());
        assertEquals(2, result.outboundCalls().size());
        assertEquals("POST", result.outboundCalls().get(0).method());
        assertEquals("\"https://auth.example.com/token\"", result.outboundCalls().get(0).url());
        assertEquals("url", result.outboundCalls().get(1).url());
    }

    @Test
    void moduleDocstringAndSyntaxErrorsAreKept() {
        ParseTree tree = n("file_input", docstring("'''Marketing backend.'''"));

        PythonFileAnalysis result = new PythonAnalyzer().analyze("a.py", tree, RULES, "", 3);

        assertEquals("Marketing backend.", result.description());
        assertEquals(3, result.syntaxErrors());
    }
}
