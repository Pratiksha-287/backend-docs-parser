package org.example.sourcecodeanalyser.model.frontend;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;

/**
 * React, API and routing evidence of one frontend file. Functions are NOT repeated here:
 * every {@code owner} / {@code function} value is the {@code id} of a record in
 * {@link FunctionAnalysis}.
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record ReactAnalysis(
        List<ComponentInfo> components,
        List<HookInfo> hooks,
        List<ApiInteractionInfo> apiInteractions,
        List<AxiosInstanceInfo> axiosInstances,
        List<CustomHookInfo> customHooks,
        List<RouteInfo> routes,
        List<NavigationInfo> navigations,
        List<RouterHookInfo> routerHooks,
        List<MountInfo> mounts,
        List<ContextInfo> contexts
) {

    /** True when no section holds anything (such an analysis is not serialized at all). */
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isEmpty() {
        return isBlank(components) && isBlank(hooks) && isBlank(apiInteractions) && isBlank(axiosInstances)
                && isBlank(customHooks) && isBlank(routes) && isBlank(navigations) && isBlank(routerHooks)
                && isBlank(mounts) && isBlank(contexts);
    }

    private static boolean isBlank(List<?> list) {
        return list == null || list.isEmpty();
    }

    public ReactAnalysis(List<ComponentInfo> components, List<HookInfo> hooks, List<ApiInteractionInfo> apiInteractions) {
        this(components, hooks, apiInteractions, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    /**
     * A place where the file starts something at module load: a React root render, hydrate or custom-element
     * registration. {@code rendered} is the root component tag when it is a JSX element.
     */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record MountInfo(
            String kind,
            String expression,
            String rendered,
            int line
    ) {
    }

    /** A React context created with {@code createContext}. */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record ContextInfo(
            String name,
            String defaultValue,
            int line
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record ComponentInfo(
            String name,
            String kind,
            boolean exported,
            boolean defaultExport,
            String function,
            List<String> props,
            List<StateInfo> state,
            List<HandlerInfo> handlers,
            List<RenderInfo> renders,
            List<ConditionalRenderInfo> conditionalRendering,
            List<DerivedInfo> derived
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record StateInfo(
            String name,
            String setter,
            String hook,
            String initialValue
    ) {
    }

    /** An event handler attached in JSX ({@code onClick={...}}); {@code function} is set when it is a known function. */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record HandlerInfo(
            String event,
            String element,
            String function,
            String expression,
            int line
    ) {
    }

    /** A child component rendered by the component and the props passed to it ({@code name=expression}). */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record RenderInfo(
            String component,
            List<String> props,
            int line
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record ConditionalRenderInfo(
            String condition,
            List<String> renders,
            int line
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record DerivedInfo(
            String name,
            List<String> from,
            String expression
    ) {
    }

    /**
     * A hook call. {@code arguments} are source expressions; function arguments appear as {@code <fn ID>}
     * and a dependency array appears as written. An effect/memo/callback without dependency array has no array argument.
     */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record HookInfo(
            String name,
            String component,
            List<String> arguments,
            boolean custom,
            String owner,
            int line
    ) {
    }

    /**
     * An HTTP call. {@code endpoint} keeps the source expression when it cannot be resolved statically and
     * {@code dynamic} is true when it still contains unresolved parts.
     */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record ApiInteractionInfo(
            String component,
            String client,
            String method,
            String endpoint,
            boolean dynamic,
            String owner,
            Map<String, String> headers,
            Map<String, String> queryParams,
            String body,
            String result,
            String responseHandling,
            String errorHandling,
            int line
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record AxiosInstanceInfo(
            String name,
            String source,
            String baseUrl,
            Map<String, String> headers,
            String timeout
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record CustomHookInfo(
            String name,
            String function,
            boolean exported,
            List<String> hooksUsed,
            List<String> componentsUsing,
            List<StateInfo> state
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record RouteInfo(
            String path,
            String componentName,
            String element,
            String parentPath,
            String routeType
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record NavigationInfo(
            String component,
            String owner,
            String method,
            String destination,
            int line
    ) {
    }

    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record RouterHookInfo(
            String name,
            String component,
            String owner,
            List<String> arguments
    ) {
    }
}
