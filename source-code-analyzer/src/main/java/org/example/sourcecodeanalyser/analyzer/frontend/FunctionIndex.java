package org.example.sourcecodeanalyser.analyzer.frontend;

import com.caoccao.javet.swc4j.ast.expr.Swc4jAstArrowExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstCallExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstFnExpr;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstJsxElement;
import com.caoccao.javet.swc4j.ast.expr.Swc4jAstJsxFragment;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAst;
import com.caoccao.javet.swc4j.span.Swc4jSpan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Result of the single per-file function scan. Shared by the function and React analyzers so that
 * both refer to the same function identities.
 */
public final class FunctionIndex {

    public static final int MAX_TEXT = 160;

    final SourceIndex source;
    final List<FunctionScope> scopes = new ArrayList<>();
    final Map<ISwc4jAst, FunctionScope> byNode = new IdentityHashMap<>();
    /** Nearest enclosing function of every call expression (absent: module top level). */
    final Map<ISwc4jAst, FunctionScope> owner = new IdentityHashMap<>();
    final List<Swc4jAstCallExpr> calls = new ArrayList<>();
    /** call -> pattern/target that receives its result (`const r = await call()`, `x = call()`). */
    final Map<ISwc4jAst, String> resultBinding = new IdentityHashMap<>();
    /** call -> the call that chains onto its result (`.then(..)`, `.json()`), with the chained method text. */
    final Map<ISwc4jAst, ISwc4jAst> wrappedBy = new IdentityHashMap<>();
    final Map<ISwc4jAst, String> wrapMethod = new IdentityHashMap<>();
    /** calls evaluated inside a try block that has a catch clause. */
    final java.util.Set<ISwc4jAst> protectedCalls = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    /** top-level `const NAME = "literal"` values, used to resolve endpoint expressions. */
    final Map<String, String> stringConstants = new java.util.LinkedHashMap<>();
    /** setter / dispatch name -> state variable name. */
    final Map<String, String> setters = new java.util.LinkedHashMap<>();

    FunctionIndex(SourceIndex source) {
        this.source = source;
    }

    public List<FunctionScope> scopes() { return scopes; }
    public List<Swc4jAstCallExpr> calls() { return calls; }
    public SourceIndex source() { return source; }
    public FunctionScope scopeOf(ISwc4jAst node) { return byNode.get(node); }
    public FunctionScope ownerOf(ISwc4jAst call) { return owner.get(call); }
    public String resultOf(ISwc4jAst call) { return resultBinding.get(call); }
    public boolean isProtected(ISwc4jAst call) { return protectedCalls.contains(call); }
    public Map<String, String> stringConstants() { return stringConstants; }

    /** Methods chained onto a call result in order, e.g. {@code [".json()", ".catch(<fn X>)"]}. */
    public List<String> chainOf(ISwc4jAst call) {
        List<String> chain = new ArrayList<>();
        ISwc4jAst current = wrappedBy.get(call);
        while (current != null) {
            // rendered lazily so that callback arguments already have their function ids
            StringBuilder text = new StringBuilder(".").append(wrapMethod.get(current)).append("(");
            var arguments = ((Swc4jAstCallExpr) current).getArgs();
            for (int i = 0; i < arguments.size(); i++) {
                text.append(i > 0 ? ", " : "").append(text(arguments.get(i).getExpr(), 60));
            }
            chain.add(text.append(")").toString());
            current = wrappedBy.get(current);
        }
        return chain;
    }

    /** Marks the function behind a detected component and every function nested in it. */
    public void markComponent(ISwc4jAst componentNode, String name, List<String> props) {
        FunctionScope scope = byNode.get(componentNode);
        if (scope != null) {
            scope.propNames.addAll(props);
        }
        Swc4jSpan outer = spanOf(componentNode);
        for (FunctionScope candidate : scopes) {
            if (candidate.component == null && contains(outer, candidate.span)) {
                candidate.component = name;
            }
        }
    }

    /**
     * SWC4J leaves the span of several node types (FnDecl, FnExpr, BindingIdent, ExprOrSpread, SpreadElement,
     * KeyValueProp, KeyValuePatProp, MethodProp, ClassDecl, ClassExpr, ExportDefaultSpecifier) as a dummy.
     * The effective span of such a node is the span of the function it wraps or the union of its children's spans.
     */
    public Swc4jSpan spanOf(ISwc4jAst node) {
        Swc4jSpan own = node.getSpan();
        if (!isDummy(own)) {
            return own;
        }
        if (node instanceof com.caoccao.javet.swc4j.ast.stmt.Swc4jAstFnDecl declaration) {
            return spanOf(declaration.getFunction());
        }
        if (node instanceof Swc4jAstFnExpr expression) {
            return spanOf(expression.getFunction());
        }
        Swc4jSpan first = null;
        int end = -1;
        for (ISwc4jAst child : node.getChildNodes()) {
            Swc4jSpan childSpan = spanOf(child);
            if (isDummy(childSpan)) {
                continue;
            }
            if (first == null || childSpan.getStart() < first.getStart()) {
                first = childSpan;
            }
            end = Math.max(end, childSpan.getEnd());
        }
        return first == null ? own : new Swc4jSpan(first.getStart(), end, first.getLine(), first.getColumn());
    }

    public static boolean isDummy(Swc4jSpan span) {
        return span == null || span == Swc4jSpan.DUMMY || (span.getStart() == 0 && span.getEnd() == 0);
    }

    public int lineOf(ISwc4jAst node) {
        return source.startLine(spanOf(node));
    }

    public static boolean contains(Swc4jSpan outer, Swc4jSpan inner) {
        return outer != null && inner != null
                && outer.getStart() <= inner.getStart() && inner.getEnd() <= outer.getEnd();
    }

    /**
     * Compact source text of an expression: whitespace collapsed, nested function bodies replaced by
     * {@code <fn ID>}, JSX replaced by {@code <JSX>}, truncated with an ellipsis beyond {@link #MAX_TEXT}.
     */
    public String text(ISwc4jAst node) {
        return text(node, MAX_TEXT);
    }

    public String text(ISwc4jAst node, int max) {
        if (node == null) {
            return "";
        }
        if (node instanceof Swc4jAstArrowExpr || node instanceof Swc4jAstFnExpr) {
            FunctionScope self = byNode.get(node);
            return self == null ? "<fn>" : "<fn " + self.id + ">";
        }
        if (node instanceof com.caoccao.javet.swc4j.ast.expr.Swc4jAstSpreadElement spread) {
            return "..." + text(spread.getExpr(), max);   // the spread element itself has no span
        }
        Swc4jSpan span = spanOf(node);
        String raw = source.slice(span);
        if (raw.isEmpty()) {
            return "";
        }
        List<Object[]> replacements = new ArrayList<>();
        collectReplacements(node, span, replacements, true);
        if (!replacements.isEmpty()) {
            replacements.sort(Comparator.comparingInt((Object[] r) -> (Integer) r[0]).reversed());
            StringBuilder builder = new StringBuilder(raw);
            int base = source.toCharIndex(span.getStart());
            for (Object[] replacement : replacements) {
                int from = (Integer) replacement[0] - base;
                int to = (Integer) replacement[1] - base;
                if (from >= 0 && to <= builder.length() && from <= to) {
                    builder.replace(from, to, (String) replacement[2]);
                }
            }
            raw = builder.toString();
        }
        String collapsed = raw.replaceAll("\\s+", " ").trim();
        if (collapsed.length() > max) {
            return collapsed.substring(0, max) + "…";
        }
        return collapsed;
    }

    private void collectReplacements(ISwc4jAst node, Swc4jSpan root, List<Object[]> out, boolean top) {
        for (ISwc4jAst child : node.getChildNodes()) {
            String marker = null;
            if (child instanceof Swc4jAstJsxElement || child instanceof Swc4jAstJsxFragment) {
                marker = "<JSX>";
            } else if (child instanceof Swc4jAstArrowExpr || child instanceof Swc4jAstFnExpr) {
                FunctionScope scope = byNode.get(child);
                marker = scope == null ? "<fn>" : "<fn " + scope.id + ">";
            }
            if (marker != null) {
                Swc4jSpan childSpan = spanOf(child);
                out.add(new Object[]{source.toCharIndex(childSpan.getStart()), source.toCharIndex(childSpan.getEnd()), marker});
            } else {
                collectReplacements(child, root, out, false);
            }
        }
    }
}
