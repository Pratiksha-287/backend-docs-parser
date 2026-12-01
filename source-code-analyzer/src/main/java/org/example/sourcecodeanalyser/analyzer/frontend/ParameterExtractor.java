package org.example.sourcecodeanalyser.analyzer.frontend;

import com.caoccao.javet.swc4j.ast.clazz.Swc4jAstParam;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAst;
import com.caoccao.javet.swc4j.ast.interfaces.ISwc4jAstPat;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstArrayPat;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstAssignPat;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstBindingIdent;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstObjectPat;
import com.caoccao.javet.swc4j.ast.pat.Swc4jAstRestPat;
import com.caoccao.javet.swc4j.ast.ts.Swc4jAstTsParamProp;
import com.caoccao.javet.swc4j.ast.ts.Swc4jAstTsTypeAnn;
import org.example.sourcecodeanalyser.model.frontend.FunctionAnalysis.ParameterInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Converts SWC4J parameter patterns into semantic parameter descriptions.
 * Names are only reported when they exist in the source; nothing is derived from type names.
 */
final class ParameterExtractor {

    static final String OBJECT_DESTRUCTURING = "OBJECT_DESTRUCTURING";
    static final String ARRAY_DESTRUCTURING = "ARRAY_DESTRUCTURING";

    private final FunctionIndex index;

    ParameterExtractor(FunctionIndex index) {
        this.index = index;
    }

    List<ParameterInfo> extract(List<ISwc4jAst> parameters) {
        List<ParameterInfo> result = new ArrayList<>();
        for (ISwc4jAst parameter : parameters) {
            result.add(extractOne(parameter, null, false, null));
        }
        return result;
    }

    /** Plain identifiers bound by a parameter or pattern (used for props and shadowing). */
    static List<String> boundNames(ISwc4jAst pattern) {
        List<String> names = new ArrayList<>();
        collectNames(pattern, names);
        return names;
    }

    private static void collectNames(ISwc4jAst node, List<String> names) {
        if (node instanceof Swc4jAstBindingIdent binding) {
            names.add(binding.getId().getSym());
            return;
        }
        if (node instanceof Swc4jAstAssignPat assign) {
            collectNames(assign.getLeft(), names);
            return;
        }
        if (node instanceof Swc4jAstParam param) {
            collectNames(param.getPat(), names);
            return;
        }
        if (node instanceof com.caoccao.javet.swc4j.ast.pat.Swc4jAstAssignPatProp prop) {
            names.add(prop.getKey().getId().getSym());
            return;
        }
        if (node instanceof com.caoccao.javet.swc4j.ast.pat.Swc4jAstKeyValuePatProp prop) {
            collectNames(prop.getValue(), names);
            return;
        }
        if (node instanceof Swc4jAstRestPat rest) {
            collectNames(rest.getArg(), names);
            return;
        }
        if (node instanceof Swc4jAstObjectPat object) {
            object.getProps().forEach(p -> collectNames(p, names));
            return;
        }
        if (node instanceof Swc4jAstArrayPat array) {
            array.getElems().forEach(e -> e.ifPresent(p -> collectNames(p, names)));
        }
    }

    private ParameterInfo extractOne(ISwc4jAst node, String defaultValue, boolean rest, String access) {

        if (node instanceof Swc4jAstParam param) {
            return extractOne(param.getPat(), defaultValue, rest, access);
        }

        if (node instanceof Swc4jAstTsParamProp paramProp) {
            String modifier = paramProp.getAccessibility().map(a -> a.getName()).orElse(null);
            if (paramProp.isReadonly()) {
                modifier = modifier == null ? "readonly" : modifier + " readonly";
            }
            return extractOne(paramProp.getParam(), defaultValue, rest, modifier);
        }

        if (node instanceof Swc4jAstAssignPat assign) {
            return extractOne(assign.getLeft(), index.text(assign.getRight()), rest, access);
        }

        if (node instanceof Swc4jAstRestPat restPattern) {
            ParameterInfo inner = extractOne(restPattern.getArg(), defaultValue, true, access);
            String type = inner.type() != null ? inner.type() : typeText(restPattern.getTypeAnn());
            return new ParameterInfo(inner.name(), inner.kind(), inner.properties(), type,
                    inner.defaultValue(), true, inner.access());
        }

        if (node instanceof Swc4jAstBindingIdent binding) {
            return new ParameterInfo(binding.getId().getSym(), null, List.of(),
                    typeText(binding.getTypeAnn()), defaultValue, rest, access);
        }

        if (node instanceof Swc4jAstObjectPat object) {
            List<String> properties = new ArrayList<>();
            for (ISwc4jAst property : object.getProps()) {
                properties.add(index.text(property, 80));
            }
            return new ParameterInfo(null, OBJECT_DESTRUCTURING, properties,
                    typeText(object.getTypeAnn()), defaultValue, rest, access);
        }

        if (node instanceof Swc4jAstArrayPat array) {
            List<String> properties = new ArrayList<>();
            for (Optional<ISwc4jAstPat> element : array.getElems()) {
                properties.add(element.map(e -> index.text(e, 80)).orElse(""));
            }
            return new ParameterInfo(null, ARRAY_DESTRUCTURING, properties,
                    typeText(array.getTypeAnn()), defaultValue, rest, access);
        }

        // Unknown pattern kind: keep the source text rather than an AST class name.
        return new ParameterInfo(index.text(node, 80), null, List.of(), null, defaultValue, rest, access);
    }

    private String typeText(Optional<Swc4jAstTsTypeAnn> annotation) {
        return annotation.map(a -> index.source().slice(a.getTypeAnn().getSpan()).trim())
                .filter(t -> !t.isEmpty()).orElse(null);
    }
}
