package org.example.sourcecodeanalyser.model.frontend;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Canonical function records for one frontend file. Every function (named, anonymous,
 * nested, method, callback) appears exactly once here; other sections reference it by {@code id}.
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record FunctionAnalysis(
        List<FunctionInfo> functions
) {

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record FunctionInfo(
            String id,
            String name,
            String kind,
            boolean async,
            boolean generator,
            List<ParameterInfo> parameters,
            String returnType,
            String parent,
            String component,
            String callbackOf,
            boolean exported,
            List<String> calls,
            List<String> reads,
            List<String> writes,
            Source source,
            List<FlowStep> flow,
            Integer omittedSteps
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record ParameterInfo(
            String name,
            String kind,
            List<String> properties,
            String type,
            String defaultValue,
            boolean rest,
            String access
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record Source(
            int startLine,
            int endLine
    ) {
    }

    /**
     * One structural step in a function body, in execution (source) order.
     * {@code op} is one of: call, state, assign, if, switch, loop, try, throw, return, await, fn.
     */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record FlowStep(
            String op,
            String expr,
            int line,
            boolean await,
            String into,
            String state,
            List<String> fn,
            List<FlowStep> then,
            @JsonProperty("else") List<FlowStep> orElse,
            List<FlowStep> body,
            String param,
            @JsonProperty("catch") List<FlowStep> handler,
            @JsonProperty("finally") List<FlowStep> finalizer,
            List<CaseInfo> cases
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record CaseInfo(
            String expr,
            List<FlowStep> body
    ) {
    }
}
