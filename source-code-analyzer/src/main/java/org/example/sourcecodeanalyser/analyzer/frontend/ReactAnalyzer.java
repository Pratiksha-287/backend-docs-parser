
package org.example.sourcecodeanalyser.analyzer.frontend;

import com.caoccao.javet.swc4j.ast.Swc4jAst;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstAssignProp;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstClass;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstClassMethod;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstComputedPropName;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstKeyValueProp;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstMethodProp;
import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstParam;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstArrowExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstCallExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstExprOrSpread;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstFnExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstIdent;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstIdentName;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstJsxElement;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstJsxFragment;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstMemberExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstSpreadElement;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstTpl;
import com.caoccao.javet.swc4j.ast.expr.lit.Swc4jAstArrayLit;
import com.caoccao.javet.swc4j.ast.expr.lit.Swc4jAstBool;
import com.caoccao.javet.swc4j.ast.expr.lit.Swc4jAstNull;
import com.caoccao.javet.swc4j.ast.expr.lit.Swc4jAstNumber;
import com.caoccao.javet.swc4j.ast.expr.lit.Swc4jAstObjectLit;
import com.caoccao.javet.swc4j.ast.expr.lit.Swc4jAstStr;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAst;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAstStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstIfStmt;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstBlockStmt;
import com.caoccao.javet.swc4j.ast.module.Swc4jAstExportDefaultDecl;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstJsxExprContainer;
import com.caoccao.javet.swc4j.ast.miscs.Swc4jAstJsxAttr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstCondExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstBinExpr;
import com.caoccao.javet.swc4j.ast.enums.Swc4jAstBinaryOp;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAstExpr;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAstPat;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAstPropName;
import com.caoccao.javet.swc4j.ast.module.Swc4jAstExportDefaultExpr;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstArrayPat;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstAssignPatProp;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstBindingIdent;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstKeyValuePatProp;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstObjectPat;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstRestPat;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstClassDecl;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstFnDecl;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstVarDecl;
import com.caoccao.javet.swc4j.ast.stmt.Swc4jAstVarDeclarator;
import com.caoccao.javet.swc4j.outputs.Swc4jParseOutput;
import org.example.sourcecodeanalyser.model.frontend.ImportExportAnalysis;
import org.example.sourcecodeanalyser.model.frontend.ReactAnalysis;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Component
public class ReactAnalyzer {

    private static final Set<String> BUILT_IN_HOOKS = Set.of(
            "useState", "useEffect", "useContext", "useReducer",
            "useCallback", "useMemo", "useRef", "useImperativeHandle",
            "useLayoutEffect", "useDebugValue", "useId", "useTransition",
            "useDeferredValue", "useSyncExternalStore", "useInsertionEffect",
            "useActionState", "useOptimistic"
    );

    private static final Set<String> REACT_CLASS_BASES = Set.of(
            "Component", "PureComponent"
    );

    private static final Set<String> AXIOS_HTTP_METHODS = Set.of(
            "get", "post", "put", "patch", "delete", "head", "options"
    );

    private final ImportExportAnalyzer importExportAnalyzer;

    public ReactAnalyzer(ImportExportAnalyzer importExportAnalyzer) {
        this.importExportAnalyzer = importExportAnalyzer;
    }

    /** Per-call function index; the analyzer is a singleton bean so no per-file state may live in fields. */
    private final ThreadLocal<FunctionIndex> current = new ThreadLocal<>();

    public ReactAnalysis analyze(Swc4jParseOutput parseOutput) {

        if (parseOutput == null || parseOutput.getProgram() == null) {
            return new ReactAnalysis(List.of(), List.of(), List.of());
        }

        return analyze(parseOutput, new FunctionScanner().scan(parseOutput));
    }

    /** Analyzes React/API/routing evidence using the shared canonical function index of the same file. */
    public ReactAnalysis analyze(Swc4jParseOutput parseOutput, FunctionIndex functionIndex) {

        if (parseOutput == null || parseOutput.getProgram() == null) {
            return new ReactAnalysis(List.of(), List.of(), List.of());
        }

        current.set(functionIndex);

        try {
            return analyzeWithIndex(parseOutput);
        } finally {
            current.remove();
        }
    }

    private ReactAnalysis analyzeWithIndex(Swc4jParseOutput parseOutput) {

        ISwc4jAst program = parseOutput.getProgram();
        FunctionIndex functionIndex = index();

        List<DetectedComponent> detectedComponents = new ArrayList<>();

        findFunctionComponents(program, detectedComponents);
        findVariableComponents(program, detectedComponents);
        findClassComponents(program, detectedComponents);

        Set<String> exportedNames = findExportedNames(parseOutput);
        Set<String> defaultExportNames = findDefaultExportNames(program);

        List<ReactAnalysis.ComponentInfo> components = new ArrayList<>();

        // Mark components first so every nested function knows its owning component.
        Map<DetectedComponent, List<String>> propsByComponent = new LinkedHashMap<>();
        for (DetectedComponent component : detectedComponents) {
            List<String> props = findProps(component);
            propsByComponent.put(component, props);
            functionIndex.markComponent(component.node(), component.name(),
                    props.stream().map(prop -> prop.startsWith("...") ? prop.substring(3) : prop).toList());
        }

        for (DetectedComponent component : detectedComponents) {

            boolean defaultExport = defaultExportNames.contains(component.name());
            boolean exported = exportedNames.contains(component.name()) || defaultExport;

            List<String> props = propsByComponent.get(component);
            List<ReactAnalysis.StateInfo> state = findState(component);
            FunctionScope scope = functionIndex.scopeOf(component.node());

            components.add(new ReactAnalysis.ComponentInfo(
                    component.name(),
                    component.kind(),
                    exported,
                    defaultExport,
                    scope == null ? null : scope.id(),
                    props,
                    state,
                    findHandlers(component),
                    findRenders(component),
                    findConditionalRendering(component),
                    "CLASS".equals(component.kind()) ? List.of() : findDerived(component, props, state)
            ));
        }

        List<ReactAnalysis.AxiosInstanceInfo> axiosInstances = findAxiosInstances(program);
        Set<String> axiosInstanceNames = new HashSet<>();
        axiosInstances.forEach(instance -> axiosInstanceNames.add(instance.name()));

        List<ReactAnalysis.HookInfo> hooks = findHooks(detectedComponents);
        List<ReactAnalysis.ApiInteractionInfo> apiInteractions =
                findApiInteractions(detectedComponents, axiosInstanceNames);
        List<ReactAnalysis.CustomHookInfo> customHooks =
                findCustomHooks(program, detectedComponents, exportedNames);
        List<ReactAnalysis.RouteInfo> routes = findRoutes(program);
        List<ReactAnalysis.NavigationInfo> navigations =
                findNavigations(detectedComponents);
        List<ReactAnalysis.RouterHookInfo> routerHooks =
                findRouterHooks(detectedComponents);

        return new ReactAnalysis(
                List.copyOf(components),
                List.copyOf(hooks),
                List.copyOf(apiInteractions),
                List.copyOf(axiosInstances),
                List.copyOf(customHooks),
                List.copyOf(routes),
                List.copyOf(navigations),
                List.copyOf(routerHooks),
                findMounts(),
                findContexts()
        );
    }

    /** Module-load side effects that start the application: root render/hydrate and custom element registration. */
    private List<ReactAnalysis.MountInfo> findMounts() {

        FunctionIndex index = index();
        List<ReactAnalysis.MountInfo> mounts = new ArrayList<>();

        for (Swc4jAstCallExpr call : index.calls()) {

            if (index.ownerOf(call) != null) {
                continue; // only code that runs when the module is loaded
            }

            String callee = index.text(call.getCallee(), 80);
            String kind = null;

            if (callee.equals("customElements.define") || callee.equals("window.customElements.define")) {
                kind = "custom-element";
            } else if (callee.equals("ReactDOM.render") || callee.equals("render")
                    || callee.equals("ReactDOM.hydrate") || callee.equals("hydrateRoot")
                    || callee.equals("ReactDOM.hydrateRoot")) {
                kind = "react-root";
            } else if (callee.endsWith(".render") && call.getCallee() instanceof Swc4jAstMemberExpr member
                    && FunctionScanner.unwrap(member.getObj()) instanceof Swc4jAstCallExpr rootCall) {
                String factory = findCalleeName(rootCall);
                if ("createRoot".equals(factory)) {
                    kind = "react-root";
                }
            }

            if (kind == null) {
                continue;
            }

            String rendered = null;
            for (var argument : call.getArgs()) {
                ISwc4jAst jsx = argument.getExpr();
                if (jsx instanceof Swc4jAstJsxElement element) {
                    rendered = index.text(element.getOpening().getName());
                    break;
                }
            }

            mounts.add(new ReactAnalysis.MountInfo(kind, index.text(call, 120), rendered, lineOf(call)));
        }

        return List.copyOf(mounts);
    }

    private List<ReactAnalysis.ContextInfo> findContexts() {

        FunctionIndex index = index();
        List<ReactAnalysis.ContextInfo> contexts = new ArrayList<>();

        for (Swc4jAstCallExpr call : index.calls()) {

            String callee = index.text(call.getCallee(), 60);

            if (callee.equals("createContext") || callee.equals("React.createContext")) {
                String name = index.resultOf(call);
                if (name != null) {
                    contexts.add(new ReactAnalysis.ContextInfo(
                            name,
                            call.getArgs().isEmpty() ? null : index.text(call.getArgs().get(0).getExpr(), 60),
                            lineOf(call)));
                }
            }
        }

        return List.copyOf(contexts);
    }

    // ---------------------------------------------------------
    // React component detection
    // ---------------------------------------------------------

    private void findFunctionComponents(
            ISwc4jAst program,
            List<DetectedComponent> components) {

        for (Swc4jAstFnDecl declaration : program.find(Swc4jAstFnDecl.class)) {

            if (declaration.getIdent() == null) {
                continue;
            }

            String name = declaration.getIdent().getSym();

            if (!isComponentName(name) || !containsJsx(declaration)) {
                continue;
            }

            components.add(new DetectedComponent(
                    name, "FUNCTION_DECLARATION", declaration
            ));
        }

        // `export default function Name() {}` is an ExportDefaultDecl holding a FnExpr in SWC.
        for (Swc4jAstExportDefaultDecl export : program.find(Swc4jAstExportDefaultDecl.class)) {

            for (ISwc4jAst child : export.getChildNodes()) {

                if (child instanceof Swc4jAstFnExpr function && function.getIdent().isPresent()) {

                    String name = function.getIdent().get().getSym();

                    if (isComponentName(name) && containsJsx(function)) {
                        components.add(new DetectedComponent(
                                name, "FUNCTION_DECLARATION", function
                        ));
                    }
                }
            }
        }
    }

    private void findVariableComponents(
            ISwc4jAst program,
            List<DetectedComponent> components) {

        for (Swc4jAstVarDecl declaration : program.find(Swc4jAstVarDecl.class)) {

            for (Swc4jAstVarDeclarator declarator : declaration.getDecls()) {

                String name = extractIdentifier(declarator.getName());

                if (!isComponentName(name)) {
                    continue;
                }

                Optional<ISwc4jAstExpr> initializer = declarator.getInit();

                if (initializer.isEmpty()) {
                    continue;
                }

                ISwc4jAstExpr expression = unwrapComponentExpression(initializer.get());

                String kind;

                if (expression instanceof Swc4jAstArrowExpr) {
                    kind = "ARROW";
                } else if (expression instanceof Swc4jAstFnExpr) {
                    kind = "FUNCTION_EXPRESSION";
                } else {
                    continue;
                }

                if (!containsJsx(expression)) {
                    continue;
                }

                components.add(new DetectedComponent(name, kind, expression));
            }
        }
    }

    private void findClassComponents(
            ISwc4jAst program,
            List<DetectedComponent> components) {

        for (Swc4jAstClassDecl declaration : program.find(Swc4jAstClassDecl.class)) {

            if (declaration.getIdent() == null) {
                continue;
            }

            String name = declaration.getIdent().getSym();

            if (!isComponentName(name) || !isReactClassComponent(declaration)) {
                continue;
            }

            components.add(new DetectedComponent(name, "CLASS", declaration));
        }
    }

    private boolean isReactClassComponent(Swc4jAstClassDecl declaration) {

        Optional<ISwc4jAstExpr> superClass =
                declaration.getClazz().getSuperClass();

        if (superClass.isEmpty()) {
            return false;
        }

        String superClassName = extractLastIdentifier(superClass.get());

        return REACT_CLASS_BASES.contains(superClassName)
                && containsJsx(declaration.getClazz());
    }

    private String extractLastIdentifier(ISwc4jAst node) {

        if (node instanceof Swc4jAstIdent identifier) {
            return identifier.getSym();
        }

        if (node instanceof Swc4jAstMemberExpr member
                && member.getProp() instanceof Swc4jAstIdentName property) {
            return property.getSym();
        }

        List<Swc4jAstIdent> identifiers = node.find(Swc4jAstIdent.class);

        if (identifiers.isEmpty()) {
            return null;
        }

        return identifiers.get(identifiers.size() - 1).getSym();
    }

    private String extractIdentifier(ISwc4jAst node) {

        if (node instanceof Swc4jAstIdent identifier) {
            return identifier.getSym();
        }

        List<Swc4jAstIdent> identifiers = node.find(Swc4jAstIdent.class);

        return identifiers.isEmpty() ? null : identifiers.get(0).getSym();
    }

    private boolean containsJsx(ISwc4jAst node) {
        return !node.find(Swc4jAstJsxElement.class).isEmpty()
                || !node.find(Swc4jAstJsxFragment.class).isEmpty();
    }

    // ---------------------------------------------------------
    // Export detection
    // ---------------------------------------------------------

    private Set<String> findExportedNames(Swc4jParseOutput parseOutput) {

        Set<String> names = new HashSet<>();

        ImportExportAnalysis analysis = importExportAnalyzer.analyze(parseOutput);

        for (ImportExportAnalysis.ExportInfo export : analysis.exports()) {
            if (export.names() != null) {
                names.addAll(export.names());
            }
        }

        return names;
    }

    private Set<String> findDefaultExportNames(ISwc4jAst program) {

        Set<String> names = new HashSet<>();

        for (Swc4jAstExportDefaultExpr export
                : program.find(Swc4jAstExportDefaultExpr.class)) {

            ISwc4jAstExpr exported = export.getExpr();

            // export default React.memo(Name) / forwardRef(Name) / observer(Name)
            for (int depth = 0; depth < 4 && exported instanceof Swc4jAstCallExpr call
                    && !call.getArgs().isEmpty(); depth++) {
                exported = call.getArgs().get(0).getExpr();
            }

            if (exported instanceof Swc4jAstIdent identifier) {
                names.add(identifier.getSym());
            }
        }

        // export default function Name() {}  /  export default class Name {}
        for (Swc4jAstExportDefaultDecl export : program.find(Swc4jAstExportDefaultDecl.class)) {
            for (ISwc4jAst child : export.getChildNodes()) {
                if (child instanceof Swc4jAstFnExpr function && function.getIdent().isPresent()) {
                    names.add(function.getIdent().get().getSym());
                }
            }
        }

        return names;
    }

    // ---------------------------------------------------------
    // Props extraction
    // ---------------------------------------------------------

    private List<String> findProps(DetectedComponent component) {

        if ("CLASS".equals(component.kind())) {
            return List.of();
        }

        List<ISwc4jAstPat> parameters = findComponentParameters(component);

        if (parameters.isEmpty()) {
            return List.of();
        }

        ISwc4jAstPat first = parameters.get(0);

        if (first instanceof Swc4jAstBindingIdent binding) {
            return List.of(binding.getId().getSym());
        }

        if (first instanceof Swc4jAstObjectPat objectPattern) {

            List<String> props = new ArrayList<>();

            for (var property : objectPattern.getProps()) {

                if (property instanceof Swc4jAstKeyValuePatProp keyValue) {

                    String name = extractPropName(keyValue.getKey());

                    if (name != null) {
                        props.add(name);
                    }

                } else if (property instanceof Swc4jAstAssignPatProp assign) {

                    props.add(assign.getKey().getId().getSym());

                } else if (property instanceof Swc4jAstRestPat rest) {

                    String name = extractBindingName(rest.getArg());

                    if (name != null) {
                        props.add("..." + name);
                    }
                }
            }

            return List.copyOf(props);
        }

        return List.of();
    }

    private List<ISwc4jAstPat> findComponentParameters(DetectedComponent component) {

        ISwc4jAst node = component.node();

        if (node instanceof Swc4jAstFnDecl declaration) {
            return declaration.getFunction().getParams()
                    .stream().map(Swc4jAstParam::getPat).toList();
        }

        if (node instanceof Swc4jAstArrowExpr arrow) {
            return arrow.getParams();
        }

        if (node instanceof Swc4jAstFnExpr function) {
            return function.getFunction().getParams()
                    .stream().map(Swc4jAstParam::getPat).toList();
        }

        return List.of();
    }

    private String extractPropName(ISwc4jAstPropName name) {

        if (name instanceof Swc4jAstIdentName identifier) {
            return identifier.getSym();
        }

        if (name instanceof Swc4jAstStr string) {
            return string.getValue();
        }

        if (name instanceof Swc4jAstNumber number) {
            return number.getRaw().orElse(Double.toString(number.getValue()));
        }

        return null;
    }

    private String extractBindingName(ISwc4jAstPat pattern) {

        if (pattern instanceof Swc4jAstBindingIdent binding) {
            return binding.getId().getSym();
        }

        return null;
    }

    // ---------------------------------------------------------
    // useState extraction
    // ---------------------------------------------------------

    private List<ReactAnalysis.StateInfo> findState(DetectedComponent component) {

        if ("CLASS".equals(component.kind())) {
            return List.of();
        }

        List<ReactAnalysis.StateInfo> states = new ArrayList<>();

        for (Swc4jAstVarDeclarator declarator
                : component.node().find(Swc4jAstVarDeclarator.class)) {

            if (!(declarator.getName() instanceof Swc4jAstArrayPat array)) {
                continue;
            }

            if (array.getElems().size() < 2) {
                continue;
            }

            Optional<ISwc4jAstExpr> initializer = declarator.getInit();

            if (initializer.isEmpty()
                    || !(initializer.get() instanceof Swc4jAstCallExpr call)
                    || !"useState".equals(findCalleeName(call))) {
                continue;
            }

            Optional<ISwc4jAstPat> statePattern = array.getElems().get(0);
            Optional<ISwc4jAstPat> setterPattern = array.getElems().get(1);

            if (statePattern.isEmpty() || setterPattern.isEmpty()) {
                continue;
            }

            String stateName = extractBindingName(statePattern.get());
            String setterName = extractBindingName(setterPattern.get());

            if (stateName == null || setterName == null) {
                continue;
            }

            String initialValue = call.getArgs().isEmpty()
                    ? null
                    : formatExpression(call.getArgs().get(0).getExpr(), 0);

            states.add(new ReactAnalysis.StateInfo(
                    stateName, setterName, "useState", initialValue
            ));
        }

        return List.copyOf(states);
    }

    // ---------------------------------------------------------
    // AST call collection
    // ---------------------------------------------------------

    /*
     * IMPORTANT:
     * Do not use getParent() here.
     *
     * Parent links are not reliably initialized in the parsed AST.
     * ISwc4jAst.find() already traverses the component subtree.
     *
     * This implementation restores API and hook extraction.
     */

    // ---------------------------------------------------------
    // Call ownership (canonical function index)
    // ---------------------------------------------------------

    private FunctionIndex index() {
        FunctionIndex index = current.get();
        if (index == null) {
            throw new IllegalStateException("ReactAnalyzer used outside analyze()");
        }
        return index;
    }

    private List<OwnedCall> findOwnedCalls(DetectedComponent component) {

        FunctionIndex index = index();
        List<OwnedCall> calls = new ArrayList<>();

        for (Swc4jAstCallExpr call : index.calls()) {
            if (FunctionIndex.contains(index.spanOf(component.node()), index.spanOf(call))) {
                calls.add(new OwnedCall(call, index.ownerOf(call)));
            }
        }

        return List.copyOf(calls);
    }

    private String componentAt(ISwc4jAst node, List<DetectedComponent> components) {
        for (DetectedComponent component : components) {
            if (FunctionIndex.contains(index().spanOf(component.node()), index().spanOf(node))) {
                return component.name();
            }
        }
        return null;
    }

    private int lineOf(ISwc4jAst node) {
        return index().lineOf(node);
    }

    // ---------------------------------------------------------
    // API interaction extraction (every function in the file, not only components)
    // ---------------------------------------------------------

    private static final Set<String> KNOWN_HTTP_CLIENTS = Set.of(
            "axios", "$axios", "http", "$http", "api", "httpClient", "apiClient", "client", "request", "instance");

    private List<ReactAnalysis.ApiInteractionInfo> findApiInteractions(
            List<DetectedComponent> components, Set<String> axiosInstanceNames) {

        FunctionIndex index = index();
        List<ReactAnalysis.ApiInteractionInfo> interactions = new ArrayList<>();

        for (Swc4jAstCallExpr call : index.calls()) {

            var callee = call.getCallee();

            String client = null;
            String method = null;
            ResolvedText endpoint = null;
            Swc4jAstObjectLit requestConfig = null;
            Map<String, String> headers = Map.of();
            Map<String, String> queryParams = new LinkedHashMap<>();
            String body = null;

            if (isFetchCall(call)) {
                client = "fetch";
                method = "GET";
                if (!call.getArgs().isEmpty()) {
                    endpoint = resolveText(call.getArgs().get(0).getExpr());
                }
                if (call.getArgs().size() > 1
                        && call.getArgs().get(1).getExpr() instanceof Swc4jAstObjectLit options) {
                    requestConfig = options;
                    Optional<ISwc4jAstExpr> methodValue = findObjectPropertyValue(options, "method");
                    if (methodValue.isPresent()) method = extractHttpMethod(methodValue.get());
                    headers = extractObjectMap(findObjectPropertyValue(options, "headers").orElse(null));
                    body = findObjectPropertyValue(options, "body")
                            .map(value -> formatExpression(value, 0)).orElse(null);
                }
            } else if (callee instanceof Swc4jAstMemberExpr member
                    && member.getProp() instanceof Swc4jAstIdentName property) {
                String memberName = property.getSym().toLowerCase();
                if (AXIOS_HTTP_METHODS.contains(memberName) && !call.getArgs().isEmpty()) {
                    String receiver = formatExpression(member.getObj(), 0);
                    ResolvedText url = resolveText(call.getArgs().get(0).getExpr());
                    // Receiver-name or URL-shape evidence is required: `cache.get(key)` is not an HTTP call.
                    boolean knownClient = axiosInstanceNames.contains(receiver)
                            || KNOWN_HTTP_CLIENTS.contains(receiver)
                            || (receiver.contains(".") && KNOWN_HTTP_CLIENTS.contains(
                            receiver.substring(receiver.lastIndexOf('.') + 1)));
                    boolean urlShaped = call.getArgs().get(0).getExpr() instanceof Swc4jAstStr
                            || call.getArgs().get(0).getExpr() instanceof Swc4jAstTpl
                            ? (url.value().contains("/") || url.value().startsWith("http")) : false;
                    if (knownClient || urlShaped) {
                        client = receiver;
                        method = memberName.toUpperCase();
                        endpoint = url;
                        if (call.getArgs().size() > 1
                                && call.getArgs().get(1).getExpr() instanceof Swc4jAstObjectLit config) {
                            requestConfig = config;
                        }
                        if (Set.of("post", "put", "patch").contains(memberName) && call.getArgs().size() > 1) {
                            body = formatExpression(call.getArgs().get(1).getExpr(), 0);
                            if (call.getArgs().size() > 2
                                    && call.getArgs().get(2).getExpr() instanceof Swc4jAstObjectLit config) {
                                requestConfig = config;
                            }
                        }
                        if (requestConfig != null) {
                            headers = extractObjectMap(findObjectPropertyValue(requestConfig, "headers").orElse(null));
                            queryParams.putAll(extractObjectMap(findObjectPropertyValue(requestConfig, "params").orElse(null)));
                            if (body == null) body = findObjectPropertyValue(requestConfig, "data")
                                    .map(value -> formatExpression(value, 0)).orElse(null);
                        }
                    }
                }
            } else if (callee instanceof Swc4jAstIdent identifier
                    && !call.getArgs().isEmpty()
                    && call.getArgs().get(0).getExpr() instanceof Swc4jAstObjectLit config
                    && isAxiosConfigCall(identifier.getSym())) {
                client = identifier.getSym();
                requestConfig = config;
                method = findObjectPropertyValue(config, "method")
                        .map(this::extractHttpMethod).orElse("GET");
                endpoint = findObjectPropertyValue(config, "url").map(this::resolveText).orElse(null);
                headers = extractObjectMap(findObjectPropertyValue(config, "headers").orElse(null));
                queryParams.putAll(extractObjectMap(findObjectPropertyValue(config, "params").orElse(null)));
                body = findObjectPropertyValue(config, "data")
                        .map(value -> formatExpression(value, 0)).orElse(null);
            }

            if (client == null || method == null) continue;

            if (endpoint != null) {
                queryParams.putAll(extractQueryString(endpoint.value()));
            }

            FunctionScope owner = index.ownerOf(call);
            List<String> chain = index.chainOf(call);
            String errorHandling = chain.stream().anyMatch(c -> c.startsWith(".catch("))
                    ? "catch" : index.isProtected(call) ? "try/catch" : null;

            interactions.add(new ReactAnalysis.ApiInteractionInfo(
                    componentAt(call, components), client, method,
                    endpoint == null ? null : endpoint.value(),
                    endpoint != null && endpoint.dynamic(),
                    owner == null ? null : owner.id(),
                    Map.copyOf(headers), Map.copyOf(queryParams), body,
                    index.resultOf(call), String.join("", chain), errorHandling, lineOf(call)));
        }

        return List.copyOf(interactions);
    }

    /** A source string with statically-known parts substituted; {@code dynamic} when unresolved parts remain. */
    private record ResolvedText(String value, boolean dynamic) {
    }

    private ResolvedText resolveText(ISwc4jAstExpr expression) {

        FunctionIndex index = index();
        ISwc4jAstExpr inner = FunctionScanner.unwrap(expression);

        if (inner instanceof Swc4jAstStr string) {
            return new ResolvedText(string.getValue(), false);
        }
        if (inner instanceof Swc4jAstIdent identifier && index.stringConstants().containsKey(identifier.getSym())) {
            return new ResolvedText(index.stringConstants().get(identifier.getSym()), false);
        }
        if (inner instanceof Swc4jAstTpl template) {
            StringBuilder builder = new StringBuilder();
            boolean dynamic = false;
            for (int i = 0; i < template.getQuasis().size(); i++) {
                var quasi = template.getQuasis().get(i);
                builder.append(quasi.getCooked().orElse(quasi.getRaw()));
                if (i < template.getExprs().size()) {
                    ResolvedText part = resolveText(template.getExprs().get(i));
                    if (part.dynamic() || !isStaticallyResolved(template.getExprs().get(i))) {
                        builder.append("${").append(formatExpression(template.getExprs().get(i), 0)).append("}");
                        dynamic = true;
                    } else {
                        builder.append(part.value());
                    }
                }
            }
            return new ResolvedText(builder.toString(), dynamic);
        }
        if (inner instanceof Swc4jAstBinExpr binary && binary.getOp() == Swc4jAstBinaryOp.Add) {
            ResolvedText left = resolveText(binary.getLeft());
            ResolvedText right = resolveText(binary.getRight());
            boolean leftStatic = !left.dynamic() && isStaticallyResolved(binary.getLeft());
            boolean rightStatic = !right.dynamic() && isStaticallyResolved(binary.getRight());
            if (leftStatic && rightStatic) {
                return new ResolvedText(left.value() + right.value(), false);
            }
            return new ResolvedText(formatExpression(inner, 0), true);
        }
        return new ResolvedText(formatExpression(expression, 0), true);
    }

    private boolean isStaticallyResolved(ISwc4jAstExpr expression) {
        ISwc4jAstExpr inner = FunctionScanner.unwrap(expression);
        if (inner instanceof Swc4jAstStr) return true;
        if (inner instanceof Swc4jAstIdent identifier) return index().stringConstants().containsKey(identifier.getSym());
        if (inner instanceof Swc4jAstTpl template) {
            return template.getExprs().stream().allMatch(this::isStaticallyResolved);
        }
        if (inner instanceof Swc4jAstBinExpr binary && binary.getOp() == Swc4jAstBinaryOp.Add) {
            return isStaticallyResolved(binary.getLeft()) && isStaticallyResolved(binary.getRight());
        }
        return false;
    }

    private Optional<ISwc4jAstExpr> findObjectPropertyValue(
            Swc4jAstObjectLit object,
            String propertyName) {

        for (var property : object.getProps()) {

            if (property instanceof Swc4jAstIdent shorthand && propertyName.equals(shorthand.getSym())) {
                return Optional.of(shorthand);
            }

            if (!(property instanceof Swc4jAstKeyValueProp keyValue)) {
                continue;
            }

            String key = extractPropName(keyValue.getKey());

            if (propertyName.equals(key)) {
                return Optional.of(keyValue.getValue());
            }
        }

        return Optional.empty();
    }

    private String extractHttpMethod(ISwc4jAstExpr expression) {

        if (expression instanceof Swc4jAstStr string) {
            return string.getValue().toUpperCase();
        }

        return formatExpression(expression, 0);
    }

    private String extractApiEndpoint(ISwc4jAstExpr expression) {
        return resolveText(expression).value();
    }

    // ---------------------------------------------------------
    // Hook extraction (components, custom hooks and any other function)
    // ---------------------------------------------------------

    private List<ReactAnalysis.HookInfo> findHooks(List<DetectedComponent> components) {

        FunctionIndex index = index();
        List<ReactAnalysis.HookInfo> hooks = new ArrayList<>();

        for (Swc4jAstCallExpr call : index.calls()) {

            String hookName = findCalleeName(call);

            if (!isHookName(hookName)) {
                continue;
            }

            List<String> arguments = call.getArgs().stream()
                    .map(argument -> formatExpression(argument.getExpr(), 0))
                    .toList();

            FunctionScope owner = index.ownerOf(call);

            hooks.add(new ReactAnalysis.HookInfo(
                    hookName,
                    componentAt(call, components),
                    arguments,
                    !BUILT_IN_HOOKS.contains(hookName),
                    owner == null ? null : owner.id(),
                    lineOf(call)
            ));
        }

        return List.copyOf(hooks);
    }

    // ---------------------------------------------------------
    // JSX evidence that explains component behaviour (not markup)
    // ---------------------------------------------------------

    private boolean isComponentTag(String tag) {
        return !tag.isEmpty() && (Character.isUpperCase(tag.charAt(0)) || tag.contains("."));
    }

    /** find() does not guarantee source order, so elements are sorted by position for deterministic output. */
    private List<Swc4jAstJsxElement> jsxElementsInOrder(ISwc4jAst node) {
        List<Swc4jAstJsxElement> elements = new ArrayList<>(node.find(Swc4jAstJsxElement.class));
        if (node instanceof Swc4jAstJsxElement self) {
            elements.add(self);
        }
        FunctionIndex index = index();
        elements.sort(java.util.Comparator.comparingInt(element -> index.spanOf(element).getStart()));
        return elements;
    }

    private List<ReactAnalysis.HandlerInfo> findHandlers(DetectedComponent component) {

        FunctionIndex index = index();
        List<ReactAnalysis.HandlerInfo> handlers = new ArrayList<>();

        for (Swc4jAstJsxElement element : jsxElementsInOrder(component.node())) {

            String tag = index.text(element.getOpening().getName());

            if (isComponentTag(tag)) {
                continue; // callbacks given to components are reported as render props
            }

            for (var attribute : element.getOpening().getAttrs()) {

                if (!(attribute instanceof Swc4jAstJsxAttr attr)) {
                    continue;
                }

                String event = index.text(attr.getName());

                if (!event.matches("on[A-Z].*") || attr.getValue().isEmpty()
                        || !(attr.getValue().get() instanceof Swc4jAstJsxExprContainer container)
                        || !(container.getExpr() instanceof ISwc4jAstExpr expression)) {
                    continue;
                }

                ISwc4jAstExpr handler = FunctionScanner.unwrap(expression);
                String function = null;
                String text = null;

                FunctionScope inline = index.scopeOf(handler);

                if (inline != null) {
                    function = inline.id();
                } else if (handler instanceof Swc4jAstIdent identifier) {
                    for (FunctionScope scope : index.scopes()) {
                        if (identifier.getSym().equals(scope.name())
                                && component.name().equals(scope.component())) {
                            function = scope.id();
                            break;
                        }
                    }
                    if (function == null) {
                        text = identifier.getSym();
                    }
                } else {
                    text = formatExpression(handler, 0);
                }

                handlers.add(new ReactAnalysis.HandlerInfo(event, tag, function, text, lineOf(attr)));
            }
        }

        return List.copyOf(handlers);
    }

    private List<ReactAnalysis.RenderInfo> findRenders(DetectedComponent component) {

        FunctionIndex index = index();
        List<ReactAnalysis.RenderInfo> renders = new ArrayList<>();

        for (Swc4jAstJsxElement element : jsxElementsInOrder(component.node())) {

            String tag = index.text(element.getOpening().getName());

            if (!isComponentTag(tag)) {
                continue;
            }

            List<String> props = new ArrayList<>();

            for (var attribute : element.getOpening().getAttrs()) {

                if (attribute instanceof Swc4jAstJsxAttr attr) {

                    String name = index.text(attr.getName());

                    if (name.equals("key") || name.equals("ref") || name.equals("className")
                            || name.equals("style") || name.startsWith("data-") || name.startsWith("aria-")) {
                        continue;
                    }

                    if (attr.getValue().isEmpty()) {
                        props.add(name);
                    } else if (attr.getValue().get() instanceof Swc4jAstJsxExprContainer container) {
                        props.add(name + "=" + index.text(container.getExpr(), 100));
                    } else {
                        props.add(name + "=" + index.text(attr.getValue().get(), 100));
                    }

                } else {
                    props.add(index.text(attribute, 80));
                }
            }

            renders.add(new ReactAnalysis.RenderInfo(tag, props, lineOf(element)));
        }

        return List.copyOf(renders);
    }

    private List<String> componentTagsIn(ISwc4jAst node) {
        LinkedHashSet<String> tags = new LinkedHashSet<>();
        for (Swc4jAstJsxElement element : jsxElementsInOrder(node)) {
            String tag = index().text(element.getOpening().getName());
            if (isComponentTag(tag)) {
                tags.add(tag);
            }
        }
        return List.copyOf(tags);
    }

    private boolean isJsx(ISwc4jAst node) {
        return node instanceof Swc4jAstJsxElement || node instanceof com.caoccao.javet.swc4j.ast.expr.Swc4jAstJsxFragment;
    }

    /** find() only searches descendants, so the node itself must be tested too. */
    private boolean hasJsx(ISwc4jAst node) {
        return node != null && (isJsx(node) || containsJsx(node));
    }

    private List<ReactAnalysis.ConditionalRenderInfo> findConditionalRendering(DetectedComponent component) {

        FunctionIndex index = index();
        List<ReactAnalysis.ConditionalRenderInfo> result = new ArrayList<>();

        for (Swc4jAstCondExpr conditional : component.node().find(Swc4jAstCondExpr.class)) {
            if (hasJsx(conditional.getCons()) || hasJsx(conditional.getAlt())) {
                LinkedHashSet<String> tags = new LinkedHashSet<>(componentTagsIn(conditional.getCons()));
                tags.addAll(componentTagsIn(conditional.getAlt()));
                result.add(new ReactAnalysis.ConditionalRenderInfo(
                        index.text(conditional.getTest(), 100), List.copyOf(tags), lineOf(conditional)));
            }
        }

        for (Swc4jAstBinExpr binary : component.node().find(Swc4jAstBinExpr.class)) {
            if (binary.getOp() == Swc4jAstBinaryOp.LogicalAnd && hasJsx(binary.getRight())) {
                result.add(new ReactAnalysis.ConditionalRenderInfo(
                        index.text(binary.getLeft(), 100), componentTagsIn(binary.getRight()), lineOf(binary)));
            }
        }

        for (Swc4jAstIfStmt statement : component.node().find(Swc4jAstIfStmt.class)) {
            if (hasJsx(statement.getCons()) || statement.getAlt().map(this::hasJsx).orElse(false)) {
                LinkedHashSet<String> tags = new LinkedHashSet<>(componentTagsIn(statement.getCons()));
                statement.getAlt().ifPresent(alt -> tags.addAll(componentTagsIn(alt)));
                result.add(new ReactAnalysis.ConditionalRenderInfo(
                        index.text(statement.getTest(), 100), List.copyOf(tags), lineOf(statement)));
            }
        }

        result.sort(java.util.Comparator.comparingInt(ReactAnalysis.ConditionalRenderInfo::line));
        return result.size() > 20 ? List.copyOf(result.subList(0, 20)) : List.copyOf(result);
    }

    /** Values computed in the component body from props, state or hook results. */
    private List<ReactAnalysis.DerivedInfo> findDerived(DetectedComponent component, List<String> props,
                                                         List<ReactAnalysis.StateInfo> state) {

        FunctionIndex index = index();
        FunctionScope scope = index.scopeOf(component.node());

        if (scope == null || !(scope.body instanceof Swc4jAstBlockStmt block)) {
            return List.of();
        }

        LinkedHashSet<String> tracked = new LinkedHashSet<>();
        props.forEach(p -> tracked.add(p.startsWith("...") ? p.substring(3) : p));
        state.forEach(s -> tracked.add(s.name()));

        List<ReactAnalysis.DerivedInfo> derived = new ArrayList<>();

        for (ISwc4jAstStmt statement : block.getStmts()) {

            if (!(statement instanceof Swc4jAstVarDecl declaration)) {
                continue;
            }

            for (Swc4jAstVarDeclarator declarator : declaration.getDecls()) {

                if (declarator.getInit().isEmpty()) {
                    continue;
                }

                ISwc4jAstExpr init = FunctionScanner.unwrap(declarator.getInit().get());
                List<String> bound = ParameterExtractor.boundNames(declarator.getName());

                if (init instanceof Swc4jAstArrowExpr || init instanceof Swc4jAstFnExpr) {
                    continue;
                }

                if (init instanceof Swc4jAstCallExpr call && isHookName(findCalleeName(call))) {
                    String hook = findCalleeName(call);
                    if ("useMemo".equals(hook) && call.getArgs().size() > 1) {
                        List<String> from = identifiersIn(call.getArgs().get(1).getExpr(), tracked);
                        derived.add(new ReactAnalysis.DerivedInfo(String.join(", ", bound), from,
                                index.text(call, 100)));
                        tracked.addAll(bound);
                    } else if (!"useState".equals(hook) && !"useRef".equals(hook)) {
                        tracked.addAll(bound); // values entering the component through a hook
                    }
                    continue;
                }

                List<String> from = identifiersIn(init, tracked);

                if (!from.isEmpty()) {
                    derived.add(new ReactAnalysis.DerivedInfo(
                            bound.isEmpty() ? index.text(declarator.getName(), 60) : String.join(", ", bound),
                            from, index.text(init, 100)));
                    tracked.addAll(bound);
                }
            }
        }

        return List.copyOf(derived);
    }

    private List<String> identifiersIn(ISwc4jAst node, Set<String> tracked) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        if (node instanceof Swc4jAstIdent ident && tracked.contains(ident.getSym())) {
            names.add(ident.getSym());
        }
        for (Swc4jAstIdent ident : node.find(Swc4jAstIdent.class)) {
            if (tracked.contains(ident.getSym())) {
                names.add(ident.getSym());
            }
        }
        return List.copyOf(names);
    }

    private ISwc4jAstExpr unwrapComponentExpression(ISwc4jAstExpr expression) {
        ISwc4jAstExpr current = expression;
        // Supports React.memo(Component), memo(Component), and forwardRef((props, ref) => ...).
        for (int i = 0; i < 4 && current instanceof Swc4jAstCallExpr call; i++) {
            String callee = findCalleeName(call);
            if (callee == null || !Set.of("memo", "forwardRef", "lazy").contains(callee)
                    || call.getArgs().isEmpty()) break;
            current = call.getArgs().get(0).getExpr();
        }
        return current;
    }

    private List<ReactAnalysis.AxiosInstanceInfo> findAxiosInstances(ISwc4jAst program) {
        List<ReactAnalysis.AxiosInstanceInfo> result = new ArrayList<>();
        for (Swc4jAstVarDecl declaration : program.find(Swc4jAstVarDecl.class)) {
            for (Swc4jAstVarDeclarator declarator : declaration.getDecls()) {
                String variableName = extractIdentifier(declarator.getName());
                Optional<ISwc4jAstExpr> init = declarator.getInit();
                if (variableName == null || init.isEmpty() || !(init.get() instanceof Swc4jAstCallExpr call)) continue;
                if (!isAxiosCreateCall(call)) continue;
                if (call.getArgs().isEmpty() || !(call.getArgs().get(0).getExpr() instanceof Swc4jAstObjectLit config)) continue;
                String baseUrl = findObjectPropertyValue(config, "baseURL")
                        .map(this::extractApiEndpoint).orElse(null);
                Map<String, String> headers = extractObjectMap(findObjectPropertyValue(config, "headers").orElse(null));
                String timeout = findObjectPropertyValue(config, "timeout")
                        .map(value -> formatExpression(value, 0)).orElse(null);
                result.add(new ReactAnalysis.AxiosInstanceInfo(variableName, "axios.create", baseUrl, headers, timeout));
            }
        }
        return List.copyOf(result);
    }

    private boolean isAxiosCreateCall(Swc4jAstCallExpr call) {
        if (!(call.getCallee() instanceof Swc4jAstMemberExpr member)
                || !(member.getProp() instanceof Swc4jAstIdentName property)
                || !"create".equals(property.getSym())) return false;
        return member.getObj() instanceof Swc4jAstIdent id && "axios".equals(id.getSym());
    }

    private boolean isFetchCall(Swc4jAstCallExpr call) {
        return call.getCallee() instanceof Swc4jAstIdent id && "fetch".equals(id.getSym());
    }

    private boolean isAxiosConfigCall(String name) {
        return "axios".equals(name);
    }

    private Map<String, String> extractObjectMap(ISwc4jAstExpr expression) {
        if (!(expression instanceof Swc4jAstObjectLit object)) return Map.of();
        Map<String, String> values = new LinkedHashMap<>();
        for (var property : object.getProps()) {
            if (property instanceof Swc4jAstKeyValueProp pair) {
                String key = extractPropName(pair.getKey());
                if (key != null) values.put(key, formatExpression(pair.getValue(), 0));
            } else if (property instanceof Swc4jAstIdent shorthand) {
                values.put(shorthand.getSym(), shorthand.getSym());
            } else if (property instanceof Swc4jAstAssignProp assign) {
                values.put(assign.getKey().getSym(), formatExpression(assign.getValue(), 0));
            } else if (property instanceof Swc4jAstSpreadElement spread) {
                values.put("...", formatExpression(spread.getExpr(), 0));
            }
        }
        return java.util.Collections.unmodifiableMap(values);
    }

    private Map<String, String> extractQueryString(String endpoint) {
        Map<String, String> result = new LinkedHashMap<>();
        if (endpoint == null) return result;
        int queryStart = endpoint.indexOf('?');
        if (queryStart < 0 || queryStart == endpoint.length() - 1) return result;
        String query = endpoint.substring(queryStart + 1).split("#", 2)[0];
        for (String pair : query.split("&")) {
            if (pair.isBlank()) continue;
            String[] parts = pair.split("=", 2);
            result.put(parts[0], parts.length > 1 ? parts[1] : "");
        }
        return result;
    }

    private List<ReactAnalysis.CustomHookInfo> findCustomHooks(
            ISwc4jAst program, List<DetectedComponent> components, Set<String> exportedNames) {
        Map<String, HookDefinition> definitions = new LinkedHashMap<>();
        for (Swc4jAstFnDecl declaration : program.find(Swc4jAstFnDecl.class)) {
            if (declaration.getIdent() == null) continue;
            String name = declaration.getIdent().getSym();
            if (isCustomHookName(name)) {
                definitions.put(name, new HookDefinition(name, declaration, exportedNames.contains(name)));
            }
        }
        for (Swc4jAstVarDecl declaration : program.find(Swc4jAstVarDecl.class)) {
            for (Swc4jAstVarDeclarator declarator : declaration.getDecls()) {
                String name = extractIdentifier(declarator.getName());
                Optional<ISwc4jAstExpr> init = declarator.getInit();
                if (!isCustomHookName(name) || init.isEmpty()) continue;
                ISwc4jAstExpr function = unwrapComponentExpression(init.get());
                if (function instanceof Swc4jAstArrowExpr || function instanceof Swc4jAstFnExpr) {
                    definitions.put(name, new HookDefinition(name, function, exportedNames.contains(name)));
                }
            }
        }
        FunctionIndex index = index();
        List<ReactAnalysis.CustomHookInfo> result = new ArrayList<>();
        for (HookDefinition definition : definitions.values()) {
            LinkedHashSet<String> usedHooks = new LinkedHashSet<>();
            for (Swc4jAstCallExpr call : definition.node().find(Swc4jAstCallExpr.class)) {
                String called = findCalleeName(call);
                if (isHookName(called)) usedHooks.add(called);
            }
            LinkedHashSet<String> users = new LinkedHashSet<>();
            for (DetectedComponent component : components) {
                for (OwnedCall owned : findOwnedCalls(component)) {
                    if (definition.name().equals(findCalleeName(owned.call()))) users.add(component.name());
                }
            }
            FunctionScope scope = index.scopeOf(definition.node());
            result.add(new ReactAnalysis.CustomHookInfo(definition.name(), scope == null ? null : scope.id(),
                    definition.exported(), List.copyOf(usedHooks), List.copyOf(users),
                    findState(new DetectedComponent(definition.name(), "HOOK", definition.node()))));
        }
        return List.copyOf(result);
    }

    private boolean isCustomHookName(String name) {
        return name != null && name.matches("use[A-Z0-9].*") && !BUILT_IN_HOOKS.contains(name);
    }

    private List<ReactAnalysis.RouteInfo> findRoutes(ISwc4jAst program) {
        List<ReactAnalysis.RouteInfo> routes = new ArrayList<>();
        for (Swc4jAstCallExpr call : program.find(Swc4jAstCallExpr.class)) {
            String callee = findCalleeName(call);
            if (callee == null || !Set.of("createBrowserRouter", "createHashRouter", "createMemoryRouter").contains(callee)
                    || call.getArgs().isEmpty()) continue;
            ISwc4jAstExpr config = call.getArgs().get(0).getExpr();
            if (config instanceof Swc4jAstArrayLit array) collectRouteArray(array, null, routes);
        }
        return List.copyOf(routes);
    }

    private void collectRouteArray(Swc4jAstArrayLit array, String parentPath,
                                   List<ReactAnalysis.RouteInfo> routes) {
        for (Optional<Swc4jAstExprOrSpread> item : array.getElems()) {
            if (item.isEmpty() || !(item.get().getExpr() instanceof Swc4jAstObjectLit route)) continue;
            String path = findObjectPropertyValue(route, "path").map(this::extractApiEndpoint).orElse(null);
            String element = findObjectPropertyValue(route, "element").map(value -> formatExpression(value, 0)).orElse(null);
            String component = findObjectPropertyValue(route, "Component").map(value -> formatExpression(value, 0)).orElse(null);
            String index = findObjectPropertyValue(route, "index").map(value -> formatExpression(value, 0)).orElse(null);
            String routeType = index != null && "true".equals(index) ? "INDEX" : "OBJECT_ROUTE";
            routes.add(new ReactAnalysis.RouteInfo(path, component, element, parentPath, routeType));
            Optional<ISwc4jAstExpr> children = findObjectPropertyValue(route, "children");
            if (children.isPresent() && children.get() instanceof Swc4jAstArrayLit nested) {
                collectRouteArray(nested, path == null ? parentPath : path, routes);
            }
        }
    }

    private List<ReactAnalysis.NavigationInfo> findNavigations(List<DetectedComponent> components) {
        List<ReactAnalysis.NavigationInfo> result = new ArrayList<>();
        for (DetectedComponent component : components) {
            for (OwnedCall owned : findOwnedCalls(component)) {
                Swc4jAstCallExpr call = owned.call();
                String name = findCalleeName(call);
                String method = null;
                String destination = null;
                boolean navigationCall = "navigate".equals(name)
                        || isHistoryOrLocationMethod(call, name);
                if (navigationCall) {
                    method = name;
                    if (!call.getArgs().isEmpty()) destination = formatExpression(call.getArgs().get(0).getExpr(), 0);
                }
                if (method != null) {
                    result.add(new ReactAnalysis.NavigationInfo(component.name(), owned.ownerId(component.name()),
                            method, destination, lineOf(call)));
                }
            }
        }
        return List.copyOf(result);
    }

    private boolean isHistoryOrLocationMethod(Swc4jAstCallExpr call, String method) {
        if (!(call.getCallee() instanceof Swc4jAstMemberExpr member)) return false;
        String receiver = formatExpression(member.getObj(), 0);
        if (("push".equals(method) || "replace".equals(method) || "go".equals(method))
                && ("history".equals(receiver) || receiver.endsWith(".history"))) return true;
        return ("assign".equals(method) || "replace".equals(method))
                && (receiver.contains("location") || receiver.contains("window.location"));
    }

    private List<ReactAnalysis.RouterHookInfo> findRouterHooks(List<DetectedComponent> components) {
        Set<String> routerHooks = Set.of("useNavigate", "useParams", "useLocation", "useSearchParams",
                "useMatch", "useResolvedPath", "useNavigation", "useRouteLoaderData", "useLoaderData",
                "useActionData", "useSubmit", "useFetcher", "useRouteError", "useOutlet");
        List<ReactAnalysis.RouterHookInfo> result = new ArrayList<>();
        for (DetectedComponent component : components) {
            for (OwnedCall owned : findOwnedCalls(component)) {
                String name = findCalleeName(owned.call());
                if (name != null && routerHooks.contains(name)) {
                    result.add(new ReactAnalysis.RouterHookInfo(name, component.name(), owned.ownerId(component.name()),
                            owned.call().getArgs().stream()
                            .map(arg -> formatExpression(arg.getExpr(), 0)).toList()));
                }
            }
        }
        return List.copyOf(result);
    }

    // ---------------------------------------------------------
    // Expression formatting
    // ---------------------------------------------------------

    /** Compact source text of an expression, shared with the function analysis (see {@link FunctionIndex#text}). */
    private String formatExpression(ISwc4jAstExpr expression, int depth) {
        return index().text(expression);
    }

    private String findCalleeName(Swc4jAstCallExpr call) {

        var callee = call.getCallee();

        if (callee instanceof Swc4jAstIdent identifier) {
            return identifier.getSym();
        }

        if (callee instanceof Swc4jAstMemberExpr member
                && member.getProp() instanceof Swc4jAstIdentName property) {
            return property.getSym();
        }

        List<Swc4jAstIdent> identifiers = callee.find(Swc4jAstIdent.class);

        if (identifiers.isEmpty()) {
            return null;
        }

        return identifiers.get(identifiers.size() - 1).getSym();
    }

    private boolean isComponentName(String name) {
        return name != null
                && !name.isBlank()
                && Character.isUpperCase(name.charAt(0));
    }

    private boolean isHookName(String name) {
        return name != null && name.matches("use[A-Z0-9].*");
    }

    // ---------------------------------------------------------
    // Internal records
    // ---------------------------------------------------------

    private record DetectedComponent(
            String name,
            String kind,
            ISwc4jAst node
    ) {
    }

    private record OwnedCall(
            Swc4jAstCallExpr call,
            FunctionScope scope
    ) {
        String ownerId(String fallback) {
            return scope == null ? fallback : scope.id();
        }
    }

    private record HookDefinition(String name, ISwc4jAst node, boolean exported) {
    }
}

