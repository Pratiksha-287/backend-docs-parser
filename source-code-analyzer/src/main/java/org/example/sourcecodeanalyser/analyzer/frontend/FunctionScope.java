package org.example.sourcecodeanalyser.analyzer.frontend;

import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAst;
import com.caoccao.javet.swc4j.span.Swc4jSpan;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** One function-like construct found in a file (the canonical identity used across all frontend output). */
public final class FunctionScope {

    final String id;
    final String name;          // null for anonymous
    final String kind;
    final ISwc4jAst node;       // outer node: FnDecl, FnExpr, ArrowExpr, ClassMethod, ...
    final List<ISwc4jAst> params;
    final ISwc4jAst body;       // BlockStmt or expression (arrow), may be null
    final boolean async;
    final boolean generator;
    final FunctionScope parent;
    final String callbackOf;    // callee text when passed directly as a call argument
    final Swc4jSpan span;
    final String returnType;

    boolean exported;
    String component;                     // owning/own React component name
    Set<String> propNames = new LinkedHashSet<>();   // props bound by this scope's own parameters (components only)
    final Set<String> stateNames = new LinkedHashSet<>(); // state variables declared directly in this scope
    final List<FunctionScope> children = new ArrayList<>();

    FunctionScope(String id, String name, String kind, ISwc4jAst node, List<ISwc4jAst> params, ISwc4jAst body,
                  boolean async, boolean generator, FunctionScope parent, String callbackOf,
                  Swc4jSpan span, String returnType) {
        this.id = id;
        this.name = name;
        this.kind = kind;
        this.node = node;
        this.params = params;
        this.body = body;
        this.async = async;
        this.generator = generator;
        this.parent = parent;
        this.callbackOf = callbackOf;
        this.span = span;
        this.returnType = returnType;
    }

    public String id() { return id; }
    public String name() { return name; }
    public String kind() { return kind; }
    public ISwc4jAst node() { return node; }
    public FunctionScope parent() { return parent; }
    public String component() { return component; }

    public boolean isDescendantOrSelf(FunctionScope ancestor) {
        for (FunctionScope current = this; current != null; current = current.parent) {
            if (current == ancestor) {
                return true;
            }
        }
        return false;
    }
}
