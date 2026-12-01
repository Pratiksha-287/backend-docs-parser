package org.example.sourcecodeanalyser.analyzer.frontend;

import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstClass;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstClassMethod;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstClassProp;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstConstructor;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstFunction;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstKeyValueProp;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstMethodProp;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstParam;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstPrivateMethod;
import com.caoccao.javet.swc4j.ast.enums.Swc4jAstBinaryOp;
import com.caoccao.javet.swc4j.ast.enums.Swc4jAstMethodKind;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstArrowExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstAssignExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstAwaitExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstBinExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstCallExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstClassExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstCondExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstFnExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstIdent;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstIdentName;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstMemberExpr;
import com.caoccao.javet.swc4j.ast.miscs.Swc4jAstOptCall;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstOptChainExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstParenExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstTsAsExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstTsNonNullExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstUpdateExpr;
import com.caoccao.javet.swc4j.ast.expr.lit.Swc4jAstStr;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAst;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAstExpr;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAstPropName;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAstStmt;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstExprOrSpread;
import com.caoccao.javet.swc4j.ast.module.Swc4jAstExportDecl;
import com.caoccao.javet.swc4j.ast.module.Swc4jAstExportDefaultDecl;
import com.caoccao.javet.swc4j.ast.module.Swc4jAstExportDefaultExpr;
import com.caoccao.javet.swc4j.ast.module.Swc4jAstExportNamedSpecifier;
import com.caoccao.javet.swc4j.ast.module.Swc4jAstNamedExport;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstArrayPat;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstBindingIdent;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstObjectPat;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstBlockStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstClassDecl;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstDoWhileStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstExprStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstFnDecl;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstForInStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstForOfStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstForStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstIfStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstLabeledStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstReturnStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstSwitchStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstThrowStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstTryStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstVarDecl;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstVarDeclarator;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstWhileStmt;
import com.caoccao.javet.swc4j.outputs.Swc4jParseOutput;
import com.caoccao.javet.swc4j.span.Swc4jSpan;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.CaseInfo;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.FlowStep;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Builds a {@link FunctionIndex}: one canonical {@link FunctionScope} per function-like construct, plus
 * ownership of every call. All evidence is read from AST structure; nothing is inferred from names.
 *
 * <p>Parent links of parsed SWC4J nodes are not relied upon; traversal uses {@code getChildNodes()}.</p>
 */
public final class FunctionScanner {

    /** Wrappers that return the function they receive; a callback passed to them keeps the declared name. */
    private static final Set<String> TRANSPARENT_WRAPPERS = Set.of(
            "memo", "React.memo", "forwardRef", "React.forwardRef", "observer", "useCallback", "React.useCallback");

    private static final Set<String> NOISE_CALLS = Set.of(
            "console.log", "console.debug", "console.info", "console.trace");

    private static final Set<String> CHAIN_METHODS = Set.of("then", "catch", "finally", "json", "text", "blob", "arrayBuffer");

    static final int MAX_STEPS = 120;
    static final int MAX_DEPTH = 8;

    public FunctionIndex scan(Swc4jParseOutput parseOutput) {

        FunctionIndex index = new FunctionIndex(new SourceIndex(
                parseOutput == null ? "" : parseOutput.getSourceText()));

        if (parseOutput == null || parseOutput.getProgram() == null) {
            return index;
        }

        ISwc4jAst program = parseOutput.getProgram();
        Discovery discovery = new Discovery(index, namedExports(program));
        discovery.visit(program, new Context(null, "", null, null, false));

        return index;
    }

    // =====================================================================================
    // Pass A: scope discovery
    // =====================================================================================

    private record Context(FunctionScope scope, String path, String nameHint, String callbackOf,
                           boolean exported, boolean inTry) {

        Context(FunctionScope scope, String path, String nameHint, String callbackOf, boolean exported) {
            this(scope, path, nameHint, callbackOf, exported, false);
        }

        Context withHint(String hint) {
            return new Context(scope, path, hint, null, exported, inTry);
        }

        Context cleared() {
            return new Context(scope, path, null, null, exported, inTry);
        }

        Context withCallback(String callee) {
            return new Context(scope, path, null, callee, exported, inTry);
        }

        Context exportedContext() {
            return new Context(scope, path, nameHint, callbackOf, true, inTry);
        }

        Context protectedByTry(boolean value) {
            return new Context(scope, path, nameHint, callbackOf, exported, value);
        }
    }

    private static Set<String> namedExports(ISwc4jAst program) {
        Set<String> names = new LinkedHashSet<>();
        for (Swc4jAstNamedExport export : program.find(Swc4jAstNamedExport.class)) {
            if (export.getSrc().isPresent()) {
                continue;
            }
            for (var specifier : export.getSpecifiers()) {
                if (specifier instanceof Swc4jAstExportNamedSpecifier named
                        && named.getOrig() instanceof Swc4jAstIdent ident) {
                    names.add(ident.getSym());
                }
            }
        }
        for (Swc4jAstExportDefaultExpr export : program.find(Swc4jAstExportDefaultExpr.class)) {
            ISwc4jAstExpr expression = unwrap(export.getExpr());
            if (expression instanceof Swc4jAstIdent ident) {
                names.add(ident.getSym());
            }
        }
        return names;
    }

    private final class Discovery {

        private final FunctionIndex index;
        private final Set<String> namedExports;
        private final Set<String> usedIds = new HashSet<>();
        /** `export default function Foo() {}` is a FnExpr in SWC but semantically a declaration. */
        private final Set<ISwc4jAst> defaultDeclarations = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

        Discovery(FunctionIndex index, Set<String> namedExports) {
            this.index = index;
            this.namedExports = namedExports;
        }

        void visit(ISwc4jAst node, Context context) {

            if (node == null) {
                return;
            }

            // ----- export markers -----
            if (node instanceof Swc4jAstExportDefaultDecl defaultDecl) {
                for (ISwc4jAst child : defaultDecl.getChildNodes()) {
                    if (child instanceof Swc4jAstFnExpr) {
                        defaultDeclarations.add(child);
                    }
                }
            }
            if (node instanceof Swc4jAstExportDecl || node instanceof Swc4jAstExportDefaultDecl
                    || node instanceof Swc4jAstExportDefaultExpr) {
                visitChildren(node, context.exportedContext());
                return;
            }

            // ----- function-like constructs -----
            Parts parts = partsOf(node);
            if (parts != null) {
                FunctionScope scope = register(node, parts, context);
                Context inner = new Context(scope, scope.id, null, null, false);
                for (ISwc4jAst child : node.getChildNodes()) {
                    visit(child, inner);
                }
                return;
            }

            // ----- classes: names become a path segment for method ids -----
            if (node instanceof Swc4jAstClassDecl declaration) {
                String name = declaration.getIdent().getSym();
                visitChildren(node, new Context(context.scope, join(basePath(context), name), null, null, context.exported));
                return;
            }
            if (node instanceof Swc4jAstClassExpr expression) {
                String name = expression.getIdent().map(Swc4jAstIdent::getSym).orElse(context.nameHint);
                String path = name == null ? basePath(context) : join(basePath(context), name);
                visitChildren(node, new Context(context.scope, path, null, null, context.exported));
                return;
            }

            // ----- try/catch protection -----
            if (node instanceof Swc4jAstTryStmt tryStatement) {
                visit(tryStatement.getBlock(), context.protectedByTry(tryStatement.getHandler().isPresent()));
                tryStatement.getHandler().ifPresent(h -> visit(h, context.protectedByTry(false)));
                tryStatement.getFinalizer().ifPresent(f -> visit(f, context.protectedByTry(false)));
                return;
            }

            // ----- naming hints -----
            if (node instanceof Swc4jAstVarDeclarator declarator) {
                recordState(declarator, context);
                declarator.getInit().ifPresent(init -> {
                    bindResult(init, index.text(declarator.getName(), 60));
                    recordConstant(declarator, init, context);
                });
                String hint = declarator.getName() instanceof Swc4jAstBindingIdent binding
                        ? binding.getId().getSym() : null;
                visitChildren(node, context.withHint(hint));
                return;
            }
            if (node instanceof Swc4jAstAssignExpr assign) {
                bindResult(assign.getRight(), index.text(assign.getLeft(), 60));
                visit(assign.getLeft(), context.cleared());
                visit(assign.getRight(), context.withHint(assignTargetName(assign)));
                return;
            }
            if (node instanceof Swc4jAstKeyValueProp pair) {
                visit(pair.getValue(), context.withHint(propName(pair.getKey())));
                return;
            }
            if (node instanceof Swc4jAstClassProp property) {
                property.getValue().ifPresent(v -> visit(v, context.withHint(propName(property.getKey()))));
                return;
            }

            // ----- calls: ownership + callback detection -----
            if (node instanceof Swc4jAstCallExpr call) {
                index.owner.put(call, context.scope);
                index.calls.add(call);
                if (context.inTry) {
                    index.protectedCalls.add(call);
                }
                noteChain(call);
                String callee = index.text(call.getCallee(), 80);
                visit(call.getCallee(), context.cleared());
                boolean transparent = TRANSPARENT_WRAPPERS.contains(callee);
                for (Swc4jAstExprOrSpread argument : call.getArgs()) {
                    Context argumentContext = transparent ? context : context.withCallback(callee);
                    visit(argument.getExpr(), argumentContext);
                }
                return;
            }
            if (node instanceof Swc4jAstOptCall call) {
                index.owner.put(call, context.scope);
                String callee = index.text(call.getCallee(), 80);
                visit(call.getCallee(), context.cleared());
                for (Swc4jAstExprOrSpread argument : call.getArgs()) {
                    visit(argument.getExpr(), context.withCallback(callee));
                }
                return;
            }

            // parentheses / TS wrappers keep the hint (e.g. `const f = (() => {})`)
            if (node instanceof Swc4jAstParenExpr || node instanceof Swc4jAstTsAsExpr
                    || node instanceof Swc4jAstTsNonNullExpr) {
                visitChildren(node, context);
                return;
            }

            visitChildren(node, context.cleared());
        }

        /** `const r = await call()` / `x = call()` : remember which target receives the call result. */
        private void bindResult(ISwc4jAstExpr expression, String target) {
            ISwc4jAstExpr inner = unwrap(expression);
            if (inner instanceof Swc4jAstAwaitExpr await) {
                inner = unwrap(await.getArg());
            }
            if (inner instanceof Swc4jAstCallExpr call && !target.isEmpty()) {
                index.resultBinding.putIfAbsent(call, target);
            }
        }

        /** `a().then(f).catch(g)` : link each call to the call chained onto its result. */
        private void noteChain(Swc4jAstCallExpr outer) {
            if (outer.getCallee() instanceof Swc4jAstMemberExpr member
                    && member.getProp() instanceof Swc4jAstIdentName property
                    && CHAIN_METHODS.contains(property.getSym())) {
                ISwc4jAstExpr target = unwrap(member.getObj());
                if (target instanceof Swc4jAstAwaitExpr await) {
                    target = unwrap(await.getArg());
                }
                if (target instanceof Swc4jAstCallExpr inner) {
                    index.wrappedBy.put(inner, outer);
                    index.wrapMethod.put(outer, property.getSym());
                }
            }
        }

        /** Top-level string constants: `const BASE = "/api"`. */
        private void recordConstant(Swc4jAstVarDeclarator declarator, ISwc4jAstExpr init, Context context) {
            if (context.scope != null || !(declarator.getName() instanceof Swc4jAstBindingIdent binding)) {
                return;
            }
            ISwc4jAstExpr inner = unwrap(init);
            if (inner instanceof Swc4jAstStr string) {
                index.stringConstants.put(binding.getId().getSym(), string.getValue());
            } else if (inner instanceof com.caoccao.javet.swc4j.ast.expr.Swc4jAstTpl template
                    && template.getExprs().isEmpty() && template.getQuasis().size() == 1) {
                index.stringConstants.put(binding.getId().getSym(),
                        template.getQuasis().get(0).getCooked().orElse(template.getQuasis().get(0).getRaw()));
            }
        }

        private void visitChildren(ISwc4jAst node, Context context) {
            for (ISwc4jAst child : node.getChildNodes()) {
                visit(child, context);
            }
        }

        private String basePath(Context context) {
            return context.scope != null ? context.scope.id : context.path;
        }

        private String join(String base, String segment) {
            return base == null || base.isEmpty() ? segment : base + "." + segment;
        }

        private FunctionScope register(ISwc4jAst node, Parts parts, Context context) {

            Swc4jSpan span = index.spanOf(node);
            int line = index.source.startLine(span);
            int column = span.getColumn();

            String name = parts.name != null ? parts.name : context.nameHint;
            String segment;
            if (name != null) {
                segment = name;
            } else if (context.callbackOf != null) {
                segment = "<callback@" + line + ":" + column + ">";
            } else {
                segment = "<anonymous@" + line + ":" + column + ">";
            }

            String id = join(basePath(context), segment);
            if (!usedIds.add(id)) {
                id = id + "@" + line + ":" + column;
                usedIds.add(id);
            }

            String returnType = parts.returnType
                    .map(annotation -> index.source.slice(annotation.getTypeAnn().getSpan()).trim())
                    .filter(text -> !text.isEmpty()).orElse(null);

            String kind = defaultDeclarations.contains(node) ? "DECLARATION" : parts.kind;
            FunctionScope scope = new FunctionScope(id, name, kind, node, parts.params, parts.body,
                    parts.async, parts.generator, context.scope, parts.name != null ? null : context.callbackOf,
                    span, returnType);

            boolean topLevel = context.scope == null && context.path.isEmpty();
            scope.exported = topLevel && (context.exported || (name != null && namedExports.contains(name)));

            index.scopes.add(scope);
            index.byNode.put(node, scope);
            if (context.scope != null) {
                context.scope.children.add(scope);
            }
            return scope;
        }

        /** `const [x, setX] = useState(..)` / `useReducer` declarations. */
        private void recordState(Swc4jAstVarDeclarator declarator, Context context) {
            if (!(declarator.getName() instanceof Swc4jAstArrayPat pattern) || declarator.getInit().isEmpty()) {
                return;
            }
            ISwc4jAstExpr init = unwrap(declarator.getInit().get());
            if (!(init instanceof Swc4jAstCallExpr call)) {
                return;
            }
            String callee = calleeName(call);
            if (!"useState".equals(callee) && !"useReducer".equals(callee)) {
                return;
            }
            List<String> names = new ArrayList<>();
            for (Optional<com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAstPat> element : pattern.getElems()) {
                names.add(element.filter(e -> e instanceof Swc4jAstBindingIdent)
                        .map(e -> ((Swc4jAstBindingIdent) e).getId().getSym()).orElse(null));
            }
            if (names.size() >= 1 && names.get(0) != null) {
                if (context.scope != null) {
                    context.scope.stateNames.add(names.get(0));
                }
                if (names.size() >= 2 && names.get(1) != null) {
                    index.setters.put(names.get(1), names.get(0));
                }
            }
        }
    }

    // =====================================================================================
    // Function-like node decomposition
    // =====================================================================================

    private record Parts(String name, String kind, List<ISwc4jAst> params, ISwc4jAst body,
                         boolean async, boolean generator,
                         Optional<com.caoccao.javet.swc4j.ast.ts.Swc4jAstTsTypeAnn> returnType) {
    }

    private static List<ISwc4jAst> paramsOf(Swc4jAstFunction function) {
        List<ISwc4jAst> params = new ArrayList<>();
        for (Swc4jAstParam param : function.getParams()) {
            params.add(param.getPat());
        }
        return params;
    }

    static boolean isFunctionLike(ISwc4jAst node) {
        return node instanceof Swc4jAstFnDecl || node instanceof Swc4jAstFnExpr
                || node instanceof Swc4jAstArrowExpr || node instanceof Swc4jAstClassMethod
                || node instanceof Swc4jAstConstructor || node instanceof Swc4jAstMethodProp
                || node instanceof Swc4jAstPrivateMethod;
    }

    private Parts partsOf(ISwc4jAst node) {
        if (node instanceof Swc4jAstFnDecl declaration) {
            Swc4jAstFunction f = declaration.getFunction();
            return new Parts(declaration.getIdent().getSym(), "DECLARATION", paramsOf(f),
                    f.getBody().orElse(null), f.isAsync(), f.isGenerator(), f.getReturnType());
        }
        if (node instanceof Swc4jAstFnExpr expression) {
            Swc4jAstFunction f = expression.getFunction();
            return new Parts(expression.getIdent().map(Swc4jAstIdent::getSym).orElse(null), "EXPRESSION", paramsOf(f),
                    f.getBody().orElse(null), f.isAsync(), f.isGenerator(), f.getReturnType());
        }
        if (node instanceof Swc4jAstArrowExpr arrow) {
            return new Parts(null, "ARROW", new ArrayList<>(arrow.getParams()), arrow.getBody(),
                    arrow.isAsync(), arrow.isGenerator(), arrow.getReturnType());
        }
        if (node instanceof Swc4jAstClassMethod method) {
            Swc4jAstFunction f = method.getFunction();
            String kind = method.getKind() == Swc4jAstMethodKind.Getter ? "GETTER"
                    : method.getKind() == Swc4jAstMethodKind.Setter ? "SETTER" : "METHOD";
            return new Parts(propName(method.getKey()), kind, paramsOf(f), f.getBody().orElse(null),
                    f.isAsync(), f.isGenerator(), f.getReturnType());
        }
        if (node instanceof Swc4jAstPrivateMethod method) {
            Swc4jAstFunction f = method.getFunction();
            return new Parts("#" + method.getKey().getName(), "METHOD", paramsOf(f), f.getBody().orElse(null),
                    f.isAsync(), f.isGenerator(), f.getReturnType());
        }
        if (node instanceof Swc4jAstMethodProp method) {
            Swc4jAstFunction f = method.getFunction();
            return new Parts(propName(method.getKey()), "METHOD", paramsOf(f), f.getBody().orElse(null),
                    f.isAsync(), f.isGenerator(), f.getReturnType());
        }
        if (node instanceof Swc4jAstConstructor constructor) {
            return new Parts("constructor", "CONSTRUCTOR", new ArrayList<>(constructor.getParams()),
                    constructor.getBody().orElse(null), false, false, Optional.empty());
        }
        return null;
    }

    // =====================================================================================
    // Pass B: evidence for one function (calls / reads / writes / flow)
    // =====================================================================================

    /** Distinct callee texts of calls made directly by this function (nested functions excluded). */
    public List<String> callsOf(FunctionIndex index, FunctionScope scope) {
        Set<String> callees = new LinkedHashSet<>();
        walkOwn(scope.body, node -> {
            if (node instanceof Swc4jAstCallExpr call) {
                String callee = index.text(call.getCallee(), 80);
                if (!callee.isEmpty() && !NOISE_CALLS.contains(callee) && !"useState".equals(callee)
                        && !index.setters.containsKey(callee)) {
                    callees.add(callee);
                }
            } else if (node instanceof Swc4jAstOptCall call) {
                String callee = index.text(call.getCallee(), 80);
                if (!callee.isEmpty()) {
                    callees.add(callee);
                }
            }
        });
        return new ArrayList<>(callees);
    }

    /** State/prop names consumed by this function. */
    public List<String> readsOf(FunctionIndex index, FunctionScope scope) {

        Set<String> tracked = new LinkedHashSet<>();
        for (FunctionScope current = scope; current != null; current = current.parent) {
            tracked.addAll(current.stateNames);
            if (current.component != null) {
                tracked.addAll(current.propNames);
            }
        }
        if (tracked.isEmpty()) {
            return List.of();
        }
        for (ISwc4jAst parameter : scope.params) {
            tracked.removeAll(ParameterExtractor.boundNames(parameter));
        }
        Set<String> reads = new LinkedHashSet<>();
        walkOwn(scope.body, node -> {
            if (node instanceof Swc4jAstIdent ident && tracked.contains(ident.getSym())) {
                reads.add(ident.getSym());
            }
        });
        return new ArrayList<>(reads);
    }

    /** State variables updated through setters/dispatch by this function. */
    public List<String> writesOf(FunctionIndex index, FunctionScope scope) {
        Set<String> writes = new LinkedHashSet<>();
        walkOwn(scope.body, node -> {
            if (node instanceof Swc4jAstCallExpr call
                    && call.getCallee() instanceof Swc4jAstIdent ident
                    && index.setters.containsKey(ident.getSym())) {
                writes.add(index.setters.get(ident.getSym()));
            }
        });
        return new ArrayList<>(writes);
    }

    /** Visits the body of a function without descending into nested function-like nodes or binding patterns. */
    static void walkOwn(ISwc4jAst node, java.util.function.Consumer<ISwc4jAst> consumer) {
        if (node == null) {
            return;
        }
        consumer.accept(node);
        for (ISwc4jAst child : node.getChildNodes()) {
            if (isFunctionLike(child) || child instanceof Swc4jAstBindingIdent) {
                continue;
            }
            walkOwn(child, consumer);
        }
    }

    // ----------------------------------------------------------------- flow

    public FlowResult flowOf(FunctionIndex index, FunctionScope scope) {
        Flow flow = new Flow(index);
        List<FlowStep> steps = new ArrayList<>();
        if (scope.body instanceof Swc4jAstBlockStmt block) {
            flow.statements(block.getStmts(), steps, 0);
        } else if (scope.body instanceof ISwc4jAstExpr expression) {
            // arrow function with an expression body: implicit return
            flow.implicitReturn(expression, steps);
        }
        return new FlowResult(steps, flow.omitted);
    }

    public record FlowResult(List<FlowStep> steps, int omitted) {
    }

    private final class Flow {

        private final FunctionIndex index;
        private int count;
        private int omitted;

        Flow(FunctionIndex index) {
            this.index = index;
        }

        private boolean add(List<FlowStep> out, FlowStep step) {
            if (count >= MAX_STEPS) {
                omitted++;
                return false;
            }
            count++;
            out.add(step);
            return true;
        }

        private int line(ISwc4jAst node) {
            return index.lineOf(node);
        }

        private FlowStep step(String op, String expr, ISwc4jAst node) {
            return new FlowStep(op, expr, line(node), false, null, null, null, null, null, null, null, null, null, null);
        }

        void implicitReturn(ISwc4jAstExpr expression, List<FlowStep> out) {
            ISwc4jAstExpr inner = unwrap(expression);
            if (inner instanceof Swc4jAstBlockStmt) {
                return;
            }
            // `() => setCount(n + 1)` is a state update first; its returned value is incidental
            if (inner instanceof Swc4jAstCallExpr call && call.getCallee() instanceof Swc4jAstIdent ident
                    && index.setters.containsKey(ident.getSym())) {
                expression(expression, out, null, 0);
                return;
            }
            add(out, step("return", index.text(expression), expression));
        }

        void statements(List<ISwc4jAstStmt> statements, List<FlowStep> out, int depth) {
            for (ISwc4jAstStmt statement : statements) {
                statement(statement, out, depth);
            }
        }

        private List<FlowStep> branch(ISwc4jAstStmt statement, int depth) {
            List<FlowStep> steps = new ArrayList<>();
            if (statement != null) {
                statement(statement, steps, depth + 1);
            }
            return steps;
        }

        private void statement(ISwc4jAst node, List<FlowStep> out, int depth) {

            if (depth > MAX_DEPTH) {
                omitted++;
                return;
            }

            if (node instanceof Swc4jAstBlockStmt block) {
                statements(block.getStmts(), out, depth);
            } else if (node instanceof Swc4jAstExprStmt expressionStatement) {
                expression(expressionStatement.getExpr(), out, null, depth);
            } else if (node instanceof Swc4jAstVarDecl declaration) {
                for (Swc4jAstVarDeclarator declarator : declaration.getDecls()) {
                    declarator(declarator, out, depth);
                }
            } else if (node instanceof Swc4jAstIfStmt ifStatement) {
                FlowStep base = step("if", index.text(ifStatement.getTest()), ifStatement);
                add(out, new FlowStep("if", base.expr(), base.line(), false, null, null, null,
                        branch(ifStatement.getCons(), depth),
                        ifStatement.getAlt().map(alt -> branch(alt, depth)).orElse(null),
                        null, null, null, null, null));
            } else if (node instanceof Swc4jAstReturnStmt returnStatement) {
                add(out, step("return", returnStatement.getArg().map(index::text).orElse(null), returnStatement));
            } else if (node instanceof Swc4jAstThrowStmt throwStatement) {
                add(out, step("throw", index.text(throwStatement.getArg()), throwStatement));
            } else if (node instanceof Swc4jAstTryStmt tryStatement) {
                List<FlowStep> body = branch(tryStatement.getBlock(), depth);
                String parameter = tryStatement.getHandler().flatMap(h -> h.getParam())
                        .map(p -> index.text(p, 60)).orElse(null);
                List<FlowStep> handler = tryStatement.getHandler().map(h -> branch(h.getBody(), depth)).orElse(null);
                List<FlowStep> finalizer = tryStatement.getFinalizer().map(f -> branch(f, depth)).orElse(null);
                add(out, new FlowStep("try", null, line(tryStatement), false, null, null, null, null, null,
                        body, parameter, handler == null ? null : nonNullList(handler),
                        finalizer == null ? null : nonNullList(finalizer), null));
            } else if (node instanceof Swc4jAstSwitchStmt switchStatement) {
                List<CaseInfo> cases = new ArrayList<>();
                for (var switchCase : switchStatement.getCases()) {
                    List<FlowStep> body = new ArrayList<>();
                    for (ISwc4jAstStmt statement : switchCase.getCons()) {
                        statement(statement, body, depth + 1);
                    }
                    cases.add(new CaseInfo(switchCase.getTest().map(index::text).orElse("default"), body));
                }
                add(out, new FlowStep("switch", index.text(switchStatement.getDiscriminant()), line(switchStatement),
                        false, null, null, null, null, null, null, null, null, null, cases));
            } else if (node instanceof Swc4jAstForStmt || node instanceof Swc4jAstForOfStmt
                    || node instanceof Swc4jAstForInStmt || node instanceof Swc4jAstWhileStmt
                    || node instanceof Swc4jAstDoWhileStmt) {
                loop(node, out, depth);
            } else if (node instanceof Swc4jAstFnDecl declaration) {
                FunctionScope scope = index.scopeOf(declaration);
                if (scope != null) {
                    add(out, new FlowStep("fn", null, line(declaration), false, null, null,
                            List.of(scope.id), null, null, null, null, null, null, null));
                }
            } else if (node instanceof Swc4jAstLabeledStmt labeled) {
                statement(labeled.getBody(), out, depth);
            }
            // class declarations, break/continue, empty statements: nothing to record.
        }

        private List<FlowStep> nonNullList(List<FlowStep> list) {
            return list;
        }

        private void loop(ISwc4jAst node, List<FlowStep> out, int depth) {
            ISwc4jAst body;
            if (node instanceof Swc4jAstForStmt f) body = f.getBody();
            else if (node instanceof Swc4jAstForOfStmt f) body = f.getBody();
            else if (node instanceof Swc4jAstForInStmt f) body = f.getBody();
            else if (node instanceof Swc4jAstWhileStmt f) body = f.getBody();
            else body = ((Swc4jAstDoWhileStmt) node).getBody();

            String header;
            if (node instanceof Swc4jAstDoWhileStmt d) {
                header = "do-while (" + index.text(d.getTest()) + ")";
            } else {
                String full = index.source.slice(index.spanOf(node));
                int bodyStart = index.source.toCharIndex(index.spanOf(body).getStart())
                        - index.source.toCharIndex(index.spanOf(node).getStart());
                header = bodyStart > 0 && bodyStart <= full.length()
                        ? full.substring(0, bodyStart).replaceAll("\\s+", " ").trim() : "loop";
                if (header.length() > FunctionIndex.MAX_TEXT) {
                    header = header.substring(0, FunctionIndex.MAX_TEXT) + "…";
                }
            }
            List<FlowStep> steps = branch((ISwc4jAstStmt) body, depth);
            add(out, new FlowStep("loop", header, line(node), false, null, null, null, null, null,
                    steps, null, null, null, null));
        }

        private void declarator(Swc4jAstVarDeclarator declarator, List<FlowStep> out, int depth) {
            if (declarator.getInit().isEmpty()) {
                return;
            }
            ISwc4jAstExpr init = declarator.getInit().get();
            ISwc4jAstExpr inner = unwrap(init);
            String into = index.text(declarator.getName(), 60);

            if (inner instanceof Swc4jAstArrowExpr || inner instanceof Swc4jAstFnExpr) {
                FunctionScope scope = index.scopeOf(inner);
                if (scope != null) {
                    add(out, new FlowStep("fn", null, line(declarator), false, null, null,
                            List.of(scope.id), null, null, null, null, null, null, null));
                }
                return;
            }
            if (isStateDeclaration(inner)) {
                return;
            }
            if (isCallLike(inner)) {
                expression(init, out, into, depth);
                return;
            }
            boolean destructuring = declarator.getName() instanceof Swc4jAstObjectPat
                    || declarator.getName() instanceof Swc4jAstArrayPat;
            boolean branching = inner instanceof Swc4jAstCondExpr || !inner.find(Swc4jAstCondExpr.class).isEmpty();
            if (destructuring || branching) {
                add(out, new FlowStep("assign", index.text(init), line(declarator), false, into, null,
                        null, null, null, null, null, null, null, null));
            }
        }

        private boolean isStateDeclaration(ISwc4jAstExpr expression) {
            if (expression instanceof Swc4jAstCallExpr call) {
                String callee = calleeName(call);
                return "useState".equals(callee) || "useRef".equals(callee);
            }
            return false;
        }

        private boolean isCallLike(ISwc4jAstExpr expression) {
            ISwc4jAstExpr inner = unwrap(expression);
            if (inner instanceof Swc4jAstAwaitExpr await) {
                return isCallLike(await.getArg());
            }
            return inner instanceof Swc4jAstCallExpr
                    || (inner instanceof Swc4jAstOptChainExpr chain && chain.getBase() instanceof Swc4jAstOptCall);
        }

        /** Records the effect of an expression evaluated for its side effects (or assigned to {@code into}). */
        private void expression(ISwc4jAstExpr rawExpression, List<FlowStep> out, String into, int depth) {

            ISwc4jAstExpr expression = unwrap(rawExpression);
            boolean awaited = false;

            if (expression instanceof Swc4jAstAwaitExpr await) {
                ISwc4jAstExpr argument = unwrap(await.getArg());
                if (isCallLike(argument)) {
                    awaited = true;
                    expression = argument;
                } else {
                    add(out, new FlowStep("await", index.text(await.getArg()), line(await), true, into, null,
                            null, null, null, null, null, null, null, null));
                    return;
                }
            }

            if (isCallLike(expression)) {
                call(expression, out, awaited, into);
            } else if (expression instanceof Swc4jAstAssignExpr assign) {
                ISwc4jAstExpr right = unwrap(assign.getRight());
                if (isCallLike(right)) {
                    expression(right, out, index.text(assign.getLeft(), 60), depth);
                } else {
                    add(out, step("assign", index.text(assign), assign));
                }
            } else if (expression instanceof Swc4jAstUpdateExpr update) {
                add(out, step("assign", index.text(update), update));
            } else if (expression instanceof Swc4jAstCondExpr conditional) {
                List<FlowStep> then = new ArrayList<>();
                expression(conditional.getCons(), then, null, depth + 1);
                List<FlowStep> otherwise = new ArrayList<>();
                expression(conditional.getAlt(), otherwise, null, depth + 1);
                add(out, new FlowStep("if", index.text(conditional.getTest()), line(conditional), false, null, null,
                        null, then, otherwise, null, null, null, null, null));
            } else if (expression instanceof Swc4jAstBinExpr binary && isShortCircuit(binary)) {
                List<FlowStep> branch = new ArrayList<>();
                expression(binary.getRight(), branch, null, depth + 1);
                if (binary.getOp() == Swc4jAstBinaryOp.LogicalAnd) {
                    add(out, new FlowStep("if", index.text(binary.getLeft()), line(binary), false, null, null,
                            null, branch, null, null, null, null, null, null));
                } else {
                    add(out, new FlowStep("if", "!(" + index.text(binary.getLeft()) + ")", line(binary), false, null,
                            null, null, branch, null, null, null, null, null, null));
                }
            }
        }

        private boolean isShortCircuit(Swc4jAstBinExpr binary) {
            return binary.getOp() == Swc4jAstBinaryOp.LogicalAnd
                    || binary.getOp() == Swc4jAstBinaryOp.LogicalOr
                    || binary.getOp() == Swc4jAstBinaryOp.NullishCoalescing;
        }

        private void call(ISwc4jAstExpr expression, List<FlowStep> out, boolean awaited, String into) {

            List<Swc4jAstExprOrSpread> arguments;
            ISwc4jAst callee;
            if (expression instanceof Swc4jAstCallExpr call) {
                arguments = call.getArgs();
                callee = call.getCallee();
            } else {
                Swc4jAstOptCall call = (Swc4jAstOptCall) ((Swc4jAstOptChainExpr) expression).getBase();
                arguments = call.getArgs();
                callee = call.getCallee();
            }

            String calleeText = index.text(callee, 80);
            if (NOISE_CALLS.contains(calleeText) || "useState".equals(calleeText)) {
                return;
            }

            // state updates: `setX(value)` / `dispatch(action)` where the setter comes from useState/useReducer
            if (callee instanceof Swc4jAstIdent ident && index.setters.containsKey(ident.getSym())) {
                String value = arguments.isEmpty() ? null : index.text(arguments.get(0).getExpr());
                add(out, new FlowStep("state", value, line(expression), false, null,
                        index.setters.get(ident.getSym()), null, null, null, null, null, null, null, null));
                return;
            }

            List<String> callbacks = new ArrayList<>();
            for (Swc4jAstExprOrSpread argument : arguments) {
                FunctionScope scope = index.scopeOf(unwrap(argument.getExpr()));
                if (scope != null) {
                    callbacks.add(scope.id);
                }
            }
            add(out, new FlowStep("call", index.text(expression), line(expression), awaited, into, null,
                    callbacks.isEmpty() ? null : callbacks, null, null, null, null, null, null, null));
        }
    }

    // =====================================================================================
    // Shared small helpers
    // =====================================================================================

    static ISwc4jAstExpr unwrap(ISwc4jAstExpr expression) {
        ISwc4jAstExpr current = expression;
        while (true) {
            if (current instanceof Swc4jAstParenExpr paren) {
                current = paren.getExpr();
            } else if (current instanceof Swc4jAstTsAsExpr as) {
                current = as.getExpr();
            } else if (current instanceof Swc4jAstTsNonNullExpr nonNull) {
                current = nonNull.getExpr();
            } else {
                return current;
            }
        }
    }

    static String calleeName(Swc4jAstCallExpr call) {
        ISwc4jAst callee = call.getCallee();
        if (callee instanceof Swc4jAstIdent ident) {
            return ident.getSym();
        }
        if (callee instanceof Swc4jAstMemberExpr member && member.getProp() instanceof Swc4jAstIdentName name) {
            return name.getSym();
        }
        return null;
    }

    static String propName(ISwc4jAstPropName name) {
        if (name instanceof Swc4jAstIdentName identifier) {
            return identifier.getSym();
        }
        if (name instanceof Swc4jAstStr string) {
            return string.getValue();
        }
        return null;
    }

    private static String assignTargetName(Swc4jAstAssignExpr assign) {
        ISwc4jAst left = assign.getLeft();
        if (left instanceof Swc4jAstBindingIdent binding) {
            return binding.getId().getSym();
        }
        if (left instanceof Swc4jAstMemberExpr member && member.getProp() instanceof Swc4jAstIdentName name) {
            return name.getSym();
        }
        return null;
    }
}
