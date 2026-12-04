package org.example.sourcecodeanalyser.model.clientextension;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

import java.util.List;
import java.util.Map;

/**
 * Meaningful content of one JSON file of a client extension ({@code filePath} is relative to the extension).
 *
 * @param kind         {@code batch-engine-data} (Liferay batch file with configuration and items),
 *                     {@code object-definition}, {@code json-array}, {@code json}, or {@code invalid-json}
 * @param className    Liferay entity the batch items are imported as (for example ObjectDefinition)
 * @param itemCount    number of items in the file
 * @param entities     summary of the items (capped); itemCount holds the real number
 * @param topLevelKeys top-level property names of a generic JSON file
 * @param collections  name and size of the lists or objects directly below the root
 * @param errorMessage why the file could not be read
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record ClientExtensionDataFile(
        String filePath,
        String kind,
        String className,
        String version,
        Integer itemCount,
        List<DataEntity> entities,
        List<String> topLevelKeys,
        Map<String, Integer> collections,
        String errorMessage
) {
}
