package org.example.sourcecodeanalyser.model.liferay;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

import java.util.List;
import java.util.Map;

/**
 * Structure of one JSP, taken from its directives, tags and scriptlets (the file is not executed).
 *
 * @param description  first line of the leading JSP comment
 * @param contentType  contentType of the page directive
 * @param imports      Java imports of page directives
 * @param taglibs      tag libraries as {@code prefix=uri}
 * @param includes     files or JSPs it includes (include directive, jsp:include, liferay-util:include)
 * @param tags         custom and JSTL tags used ({@code prefix:name}) with their number of uses, most used first
 * @param portletUrls  portlet URLs it builds ({@code actionURL:name}, {@code renderURL}, {@code resourceURL:name})
 * @param commands     command parameters passed with portlet:param ({@code mvcRenderCommandName=/x})
 * @param messageKeys  language keys it shows
 * @param formFields   names of AUI form fields
 * @param reactModules frontend modules mounted with react:component
 * @param scriptlets   number of Java scriptlet blocks
 * @param expressions  number of JSP expressions
 * @param elExpressions number of EL expressions
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record JspFileAnalysis(
        String filePath,
        String description,
        String contentType,
        List<String> imports,
        List<String> taglibs,
        List<String> includes,
        Map<String, Integer> tags,
        List<String> portletUrls,
        List<String> commands,
        List<String> messageKeys,
        List<String> formFields,
        List<String> reactModules,
        Integer scriptlets,
        Integer expressions,
        Integer elExpressions,
        String errorMessage
) {
}
