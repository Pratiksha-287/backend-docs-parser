package org.example.sourcecodeanalyser.model.frontend;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Self-description of the compact frontend JSON, emitted once next to the frontend analysis so that a reader
 * (human or LLM) can interpret omitted values. Full documentation: docs/frontend-json-schema.md.
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record FrontendSchemaInfo(
        String version,
        List<String> conventions
) {

    public static final String VERSION = "2";

    public static FrontendSchemaInfo current() {
        return new FrontendSchemaInfo(VERSION, List.of(
                "Missing field = null, empty string, empty list/object or boolean false. A missing boolean is false. true is always written. Numbers (including 0) and strings (including \"false\" and \"0\") are always written.",
                "A frontend file entry without sections was analyzed and produced no findings; \"failed\":true with errorMessage means analysis failed; a file that is absent was not analyzed.",
                "Functions: every function appears once in functionAnalysis.functions. Other sections reference it by id (owner, function, handlers, fn, CALLS/RENDERS endpoints). In expressions <fn ID> stands for a nested function and <JSX> for a JSX tree. Expressions are source text, whitespace-collapsed and cut at 160 characters with an ellipsis.",
                "Flow steps are in source order. op: call, state (setter call; state names the state variable), assign, if (then/else), switch (cases), loop (body), try (body/catch/finally; param is the catch binding), throw, return, await, fn (nested function declared here). A call step with await:true is awaited; into is the binding that receives the result. At most 120 steps are kept per function; omittedSteps counts the rest.",
                "reads: state variables and props the function consumes. writes: state variables it updates through setters/dispatch. calls: distinct callee expressions. Parameter names are never inferred; destructured parameters have no name, only kind and properties. importedName is absent when it equals localName.",
                "API calls: endpoint keeps the source expression when it cannot be resolved; dynamic is true when unresolved parts remain (shown as ${expression}). errorHandling is absent when no catch was found statically.",
                "moduleAnalysis: paths are relative to modulePath. Function references are path#functionId. Relationship types: IMPORTS, REQUIRES, DYNAMIC_IMPORTS, RE_EXPORTS (file to file); CALLS, RENDERS (function to function, only when statically resolvable); module is set when the target is in another module. entryPoints list declared (package.json) and mounted (react-root, custom-element) entries; none are guessed from file names."
        ));
    }
}
