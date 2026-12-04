
package org.example.sourcecodeanalyser.analyzer.python;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.example.sourcecodeanalyser.model.python.PythonClassInfo;
import org.example.sourcecodeanalyser.model.python.PythonEndpoint;
import org.example.sourcecodeanalyser.model.python.PythonFileAnalysis;
import org.example.sourcecodeanalyser.model.python.PythonFunctionInfo;
import org.example.sourcecodeanalyser.model.python.PythonOutboundCall;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the ANTLR parse tree of one Python file into the compact structure
 * written to JSON.
 *
 * The tree is read generically using Python3Parser rule names.
 * Only top-level functions, classes and their direct methods are reported.
 */
public final class PythonAnalyzer {

    private static final int MAX_IMPORTS = 80;
    private static final int MAX_ITEMS = 200;
    private static final int MAX_TEXT = 160;

    private static final Set<String> CONTAINERS = Set.of(
            "file_input", "stmt", "compound_stmt", "decorated", "async_stmt",
            "async_funcdef", "if_stmt", "try_stmt", "with_stmt", "for_stmt",
            "while_stmt", "block", "match_stmt", "case_block"
    );

    private static final Set<String> HTTP_METHODS = Set.of(
            "get", "post", "put", "delete", "patch", "head", "options", "websocket"
    );

    private static final Map<String, String> FRAMEWORKS = new LinkedHashMap<>();

    static {
        FRAMEWORKS.put("fastapi", "FastAPI");
        FRAMEWORKS.put("flask", "Flask");
        FRAMEWORKS.put("django", "Django");
        FRAMEWORKS.put("starlette", "Starlette");
        FRAMEWORKS.put("aiohttp", "aiohttp");
        FRAMEWORKS.put("tornado", "Tornado");
        FRAMEWORKS.put("uvicorn", "Uvicorn");
        FRAMEWORKS.put("gunicorn", "Gunicorn");
        FRAMEWORKS.put("celery", "Celery");
        FRAMEWORKS.put("pydantic", "Pydantic");
        FRAMEWORKS.put("sqlalchemy", "SQLAlchemy");
        FRAMEWORKS.put("pymongo", "MongoDB (pymongo)");
        FRAMEWORKS.put("psycopg2", "PostgreSQL (psycopg2)");
        FRAMEWORKS.put("redis", "Redis");
        FRAMEWORKS.put("boto3", "AWS SDK (boto3)");
        FRAMEWORKS.put("requests", "requests");
        FRAMEWORKS.put("httpx", "httpx");
        FRAMEWORKS.put("openai", "OpenAI SDK");
        FRAMEWORKS.put("anthropic", "Anthropic SDK");
        FRAMEWORKS.put("langchain", "LangChain");
        FRAMEWORKS.put("langgraph", "LangGraph");
        FRAMEWORKS.put("transformers", "Hugging Face Transformers");
        FRAMEWORKS.put("torch", "PyTorch");
        FRAMEWORKS.put("pandas", "pandas");
        FRAMEWORKS.put("numpy", "NumPy");
        FRAMEWORKS.put("jwt", "PyJWT");
        FRAMEWORKS.put("authlib", "Authlib");
        FRAMEWORKS.put("keycloak", "Keycloak");
        FRAMEWORKS.put("mcp", "Model Context Protocol (mcp)");
    }

    private static final Pattern ENV = Pattern.compile(
            "(?:os\\.environ\\s*\\[\\s*|os\\.environ\\.get\\(\\s*|os\\.getenv\\(\\s*|environ\\.get\\(\\s*|getenv\\(\\s*)"
                    + "[\"']([A-Za-z_][A-Za-z0-9_]*)[\"']"
    );

    private static final Pattern OUTBOUND = Pattern.compile(
            "\\b(?:requests|httpx|session|client|http)\\.(get|post|put|patch|delete)\\(\\s*"
                    + "(f?[\"'][^\"'\\n]{1,200}[\"']|[A-Za-z_][\\w.]*)"
    );

    private static final Pattern FIRST_STRING = Pattern.compile(
            "^\\s*[rRfFbBuU]{0,2}([\"'])(.*?)\\1",
            Pattern.DOTALL
    );

    private static final Pattern METHODS_ARG = Pattern.compile(
            "methods\\s*=\\s*\\[([^\\]]*)\\]"
    );

    /*
     * Matches Python string literals used as module, class or function
     * docstrings. Triple quotes are checked before single quotes.
     */
    private static final Pattern DOCSTRING_LITERAL = Pattern.compile(
            "^\\s*[rRuUbBfF]{0,2}(\"\"\"|'''|\"|')(.*?)\\1",
            Pattern.DOTALL
    );

    public PythonFileAnalysis analyze(
            String filePath,
            ParseTree tree,
            String[] ruleNames,
            String source,
            int syntaxErrors) {

        Context context = new Context(ruleNames, source);

        List<PythonFunctionInfo> functions = new ArrayList<>();
        List<PythonClassInfo> classes = new ArrayList<>();

        String description = null;

        if (tree != null) {
            collect(tree, context, functions, classes);
            description = docstring(firstStatement(tree, context), context);
        }

        List<String> imports = tree == null
                ? List.of()
                : imports(tree, context);

        return new PythonFileAnalysis(
                filePath,
                description,
                cap(imports, MAX_IMPORTS),
                frameworks(imports),
                cap(classes, MAX_ITEMS),
                cap(functions, MAX_ITEMS),
                cap(environmentVariables(source), MAX_ITEMS),
                cap(outboundCalls(source), MAX_ITEMS),
                syntaxErrors > 0 ? syntaxErrors : null,
                null
        );
    }

    public PythonFileAnalysis failed(String filePath, String message) {
        return new PythonFileAnalysis(
                filePath, null, null, null, null,
                null, null, null, null, message
        );
    }

    // -------------------------------------------------------------------------
    // Definitions
    // -------------------------------------------------------------------------

    private void collect(
            ParseTree node,
            Context context,
            List<PythonFunctionInfo> functions,
            List<PythonClassInfo> classes) {

        String rule = context.rule(node);

        if (rule == null) {
            return;
        }

        switch (rule) {

            case "decorated" -> {
                List<ParseTree> decorators = new ArrayList<>();

                for (ParseTree child : children(node)) {
                    if ("decorators".equals(context.rule(child))) {
                        decorators.addAll(descendants(child, "decorator", context));
                    } else if ("decorator".equals(context.rule(child))) {
                        decorators.add(child);
                    }
                }

                for (ParseTree child : children(node)) {
                    String childRule = context.rule(child);

                    if ("funcdef".equals(childRule)) {
                        functions.add(function(child, decorators, false, context));

                    } else if ("async_funcdef".equals(childRule)) {
                        ParseTree funcdef = first(child, "funcdef", context);

                        if (funcdef != null) {
                            functions.add(function(funcdef, decorators, true, context));
                        }

                    } else if ("classdef".equals(childRule)) {
                        classes.add(classInfo(child, decorators, context));
                    }
                }
            }

            case "funcdef" ->
                    functions.add(function(node, List.of(), false, context));

            case "classdef" ->
                    classes.add(classInfo(node, List.of(), context));

            case "async_stmt", "async_funcdef" -> {
                ParseTree funcdef = first(node, "funcdef", context);

                if (funcdef != null) {
                    functions.add(function(funcdef, List.of(), true, context));
                }
            }

            default -> {
                if (CONTAINERS.contains(rule)) {
                    for (ParseTree child : children(node)) {
                        collect(child, context, functions, classes);
                    }
                }
            }
        }
    }

    private PythonFunctionInfo function(
            ParseTree funcdef,
            List<ParseTree> decoratorNodes,
            boolean async,
            Context context) {

        String name = text(directChild(funcdef, "name", context));

        List<String> parameters = parameters(
                directChild(funcdef, "parameters", context),
                context
        );

        parameters.removeIf(parameter ->
                parameter.equals("self") || parameter.equals("cls")
        );

        String returnType = null;
        List<ParseTree> kids = children(funcdef);

        for (int i = 0; i < kids.size() - 1; i++) {
            if (kids.get(i) instanceof TerminalNode terminal
                    && "->".equals(terminal.getText())) {

                returnType = limit(source(kids.get(i + 1), context));
                break;
            }
        }

        List<String> decorators = new ArrayList<>();
        PythonEndpoint endpoint = null;

        for (ParseTree decorator : decoratorNodes) {
            decorators.add(limit("@" + decoratorText(decorator, context)));

            if (endpoint == null) {
                endpoint = endpoint(decorator, context);
            }
        }

        ParserRuleContext range =
                funcdef instanceof ParserRuleContext c ? c : null;

        ParseTree block = directChild(funcdef, "block", context);

        return new PythonFunctionInfo(
                name,
                async,
                parameters,
                returnType,
                decorators,
                endpoint,
                docstring(firstStatement(block, context), context),
                range == null ? 0 : line(range.getStart()),
                range == null ? 0 : line(
                        range.getStop() == null
                                ? range.getStart()
                                : range.getStop()
                )
        );
    }

    private PythonClassInfo classInfo(
            ParseTree classdef,
            List<ParseTree> decoratorNodes,
            Context context) {

        String name = text(directChild(classdef, "name", context));

        List<String> bases = new ArrayList<>();
        ParseTree arglist = directChild(classdef, "arglist", context);

        if (arglist != null) {
            for (ParseTree argument : descendants(arglist, "argument", context)) {
                String argumentText = source(argument, context);

                if (argumentText != null && !argumentText.contains("=")) {
                    bases.add(limit(argumentText));
                }
            }
        }

        List<String> decorators = new ArrayList<>();

        for (ParseTree decorator : decoratorNodes) {
            decorators.add(limit("@" + decoratorText(decorator, context)));
        }

        ParseTree block = directChild(classdef, "block", context);

        List<PythonFunctionInfo> methods = new ArrayList<>();

        if (block != null) {
            collect(block, context, methods, new ArrayList<>());
            methods.removeIf(method -> method.name() == null);
        }

        ParserRuleContext range =
                classdef instanceof ParserRuleContext c ? c : null;

        return new PythonClassInfo(
                name,
                bases,
                decorators,
                docstring(firstStatement(block, context), context),
                methods,
                range == null ? 0 : line(range.getStart())
        );
    }

    private List<String> parameters(ParseTree parameters, Context context) {

        List<String> names = new ArrayList<>();

        if (parameters == null) {
            return names;
        }

        ParseTree list = first(parameters, "typedargslist", context);

        if (list == null) {
            return names;
        }

        String prefix = "";

        for (ParseTree child : children(list)) {

            if (child instanceof TerminalNode terminal) {
                String token = terminal.getText();

                if ("*".equals(token) || "**".equals(token)) {
                    prefix = token;
                } else if (",".equals(token)) {
                    prefix = "";
                }

            } else if ("tfpdef".equals(context.rule(child))) {
                String name = text(directChild(child, "name", context));

                if (name != null) {
                    names.add(prefix + name);
                }

                prefix = "";
            }
        }

        return names;
    }

    // -------------------------------------------------------------------------
    // Decorators and endpoints
    // -------------------------------------------------------------------------

    private String decoratorText(ParseTree decorator, Context context) {

        String name = text(directChild(decorator, "dotted_name", context));
        ParseTree arglist = directChild(decorator, "arglist", context);

        String arguments = arglist == null
                ? null
                : source(arglist, context);

        return (name == null ? "" : name)
                + (arguments == null ? "" : "(" + arguments + ")");
    }

    private PythonEndpoint endpoint(ParseTree decorator, Context context) {

        String name = text(directChild(decorator, "dotted_name", context));

        if (name == null || !name.contains(".")) {
            return null;
        }

        String last = name.substring(name.lastIndexOf('.') + 1)
                .toLowerCase(Locale.ROOT);

        boolean route = last.equals("route")
                || last.equals("api_route")
                || last.equals("add_url_rule");

        if (!HTTP_METHODS.contains(last) && !route) {
            return null;
        }

        ParseTree arglist = directChild(decorator, "arglist", context);

        String arguments = arglist == null
                ? ""
                : source(arglist, context);

        Matcher path = FIRST_STRING.matcher(
                arguments == null ? "" : arguments
        );

        if (!path.find()) {
            return null;
        }

        String method = last.toUpperCase(Locale.ROOT);

        if (route) {
            Matcher methods = METHODS_ARG.matcher(arguments);

            method = methods.find()
                    ? methods.group(1)
                            .replaceAll("[\"'\\s]", "")
                            .toUpperCase(Locale.ROOT)
                            .replace(",", "|")
                    : "GET";
        }

        return new PythonEndpoint(method, path.group(2));
    }

    // -------------------------------------------------------------------------
    // Documentation strings
    // -------------------------------------------------------------------------

    private ParseTree firstStatement(ParseTree container, Context context) {

        if (container == null) {
            return null;
        }

        // If the supplied node is itself a statement, use it.
        if ("stmt".equals(context.rule(container))) {
            return container;
        }

        return first(container, "stmt", context);
    }

    private String docstring(ParseTree statement, Context context) {

        if (statement == null) {
            return null;
        }

        /*
         * Use the original source represented by the first statement.
         * This avoids relying on the exact nesting of ANTLR's strings rule.
         */
        String statementSource = rawSource(statement, context);

        if (statementSource == null || statementSource.isBlank()) {
            return null;
        }

        Matcher matcher = DOCSTRING_LITERAL.matcher(statementSource);

        if (!matcher.find()) {
            return null;
        }

        /*
         * A docstring must be a standalone string expression.
         * A semicolon followed by another statement is not accepted.
         */
        String remaining = statementSource.substring(matcher.end()).strip();

        if (!remaining.isEmpty()) {
            return null;
        }

        String literal = matcher.group(2);

        String line = literal.lines()
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .findFirst()
                .orElse("");

        return line.isEmpty() ? null : limit(line);
    }

    // -------------------------------------------------------------------------
    // Imports and frameworks
    // -------------------------------------------------------------------------

    private List<String> imports(ParseTree tree, Context context) {

        Set<String> modules = new LinkedHashSet<>();

        for (ParseTree node : descendants(tree, "import_name", context)) {
            for (ParseTree dotted : descendants(node, "dotted_name", context)) {
                String module = text(dotted);

                if (module != null) {
                    modules.add(module);
                }
            }
        }

        for (ParseTree node : descendants(tree, "import_from", context)) {

            StringBuilder module = new StringBuilder();

            for (ParseTree child : children(node)) {

                if (child instanceof TerminalNode terminal) {
                    String token = terminal.getText();

                    if ("import".equals(token)) {
                        break;
                    }

                    if (token.chars().allMatch(c -> c == '.')) {
                        module.append(token);
                    }

                } else if ("dotted_name".equals(context.rule(child))) {
                    module.append(text(child));
                }
            }

            if (!module.isEmpty()) {
                modules.add(module.toString());
            }
        }

        return new ArrayList<>(modules);
    }

    private List<String> frameworks(List<String> imports) {

        Set<String> found = new LinkedHashSet<>();

        for (String module : imports) {

            if (module == null || module.isBlank()) {
                continue;
            }

            // Relative imports are not external frameworks.
            String root = module.startsWith(".")
                    ? ""
                    : module.split("\\.")[0].toLowerCase(Locale.ROOT);

            String framework = FRAMEWORKS.get(root);

            if (framework != null) {
                found.add(framework);
            }
        }

        return new ArrayList<>(found);
    }

    // -------------------------------------------------------------------------
    // Source-based findings
    // -------------------------------------------------------------------------

    private List<String> environmentVariables(String source) {

        Set<String> names = new LinkedHashSet<>();

        if (source != null) {
            Matcher matcher = ENV.matcher(source);

            while (matcher.find()) {
                names.add(matcher.group(1));
            }
        }

        return new ArrayList<>(names);
    }

    private List<PythonOutboundCall> outboundCalls(String source) {

        List<PythonOutboundCall> calls = new ArrayList<>();

        if (source != null) {
            Matcher matcher = OUTBOUND.matcher(source);

            while (matcher.find()) {

                PythonOutboundCall call = new PythonOutboundCall(
                        matcher.group(1).toUpperCase(Locale.ROOT),
                        limit(matcher.group(2))
                );

                if (!calls.contains(call)) {
                    calls.add(call);
                }
            }
        }

        return calls;
    }

    // -------------------------------------------------------------------------
    // Parse-tree helpers
    // -------------------------------------------------------------------------

    private static List<ParseTree> children(ParseTree node) {

        List<ParseTree> children = new ArrayList<>();

        for (int i = 0; i < node.getChildCount(); i++) {
            children.add(node.getChild(i));
        }

        return children;
    }

    private static ParseTree directChild(
            ParseTree node,
            String rule,
            Context context) {

        if (node == null) {
            return null;
        }

        for (ParseTree child : children(node)) {
            if (rule.equals(context.rule(child))) {
                return child;
            }
        }

        return null;
    }

    private static ParseTree first(
            ParseTree node,
            String rule,
            Context context) {

        if (node == null) {
            return null;
        }

        for (ParseTree child : children(node)) {

            if (rule.equals(context.rule(child))) {
                return child;
            }

            ParseTree found = first(child, rule, context);

            if (found != null) {
                return found;
            }
        }

        return null;
    }

    private static List<ParseTree> descendants(
            ParseTree node,
            String rule,
            Context context) {

        List<ParseTree> found = new ArrayList<>();

        collectDescendants(node, rule, context, found);

        return found;
    }

    private static void collectDescendants(
            ParseTree node,
            String rule,
            Context context,
            List<ParseTree> found) {

        for (ParseTree child : children(node)) {

            if (rule.equals(context.rule(child))) {
                found.add(child);
            } else {
                collectDescendants(child, rule, context, found);
            }
        }
    }

    private static String text(ParseTree node) {

        if (node == null) {
            return null;
        }

        String text = node.getText();

        return text == null || text.isBlank()
                ? null
                : text.strip();
    }

    /**
     * Returns the original source represented by a parse-tree node.
     * Unlike source(), this method does not normalize whitespace.
     */
    private static String rawSource(ParseTree node, Context context) {

        if (node instanceof ParserRuleContext rule
                && rule.getStart() != null
                && rule.getStop() != null
                && context.source != null) {

            int start = rule.getStart().getStartIndex();
            int stop = rule.getStop().getStopIndex();

            if (start >= 0
                    && stop >= start
                    && stop < context.source.length()) {

                return context.source.substring(start, stop + 1);
            }
        }

        return text(node);
    }

    private static String source(ParseTree node, Context context) {

        if (node instanceof ParserRuleContext rule
                && rule.getStart() != null
                && rule.getStop() != null
                && context.source != null) {

            int start = rule.getStart().getStartIndex();
            int stop = rule.getStop().getStopIndex();

            if (start >= 0
                    && stop >= start
                    && stop < context.source.length()) {

                return context.source.substring(start, stop + 1)
                        .replaceAll("\\s+", " ")
                        .strip();
            }
        }

        return text(node);
    }

    private static int line(Token token) {
        return token == null ? 0 : token.getLine();
    }

    private static String limit(String text) {

        if (text == null) {
            return null;
        }

        String collapsed = text.replaceAll("\\s+", " ").strip();

        return collapsed.length() <= MAX_TEXT
                ? collapsed
                : collapsed.substring(0, MAX_TEXT - 1) + "…";
    }

    private static <T> List<T> cap(List<T> items, int max) {
        return items.size() <= max
                ? items
                : new ArrayList<>(items.subList(0, max));
    }

    private record Context(String[] ruleNames, String source) {

        String rule(ParseTree node) {

            if (node instanceof ParserRuleContext rule) {
                int index = rule.getRuleIndex();

                return index >= 0 && index < ruleNames.length
                        ? ruleNames[index]
                        : null;
            }

            return null;
        }
    }
}
