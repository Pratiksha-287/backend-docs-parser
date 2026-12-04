package org.example.sourcecodeanalyser.model.liferay;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.example.sourcecodeanalyser.model.frontend.FrontendOmit;

import java.util.List;

/**
 * One Liferay Service Builder descriptor ({@code service.xml}): the persistence model of a module.
 *
 * @param filePath    repository-relative path of service.xml
 * @param packagePath Java package of the generated service ({@code package-path})
 * @param namespace   table prefix ({@code namespace})
 * @param exceptions  declared exceptions
 */
@JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
public record ServiceBuilderAnalysis(
        String filePath,
        String packagePath,
        String namespace,
        String author,
        List<Entity> entities,
        List<String> exceptions,
        String errorMessage
) {

    /**
     * An entity (database table).
     *
     * @param localService  a local service is generated
     * @param remoteService a remote (web/JSON) service is generated
     * @param order         default ordering, for example {@code title asc}
     * @param references    entities of other services this entity references (package.Entity)
     */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record Entity(
            String name,
            String table,
            String dataSource,
            boolean localService,
            boolean remoteService,
            boolean uuid,
            boolean cacheEnabled,
            boolean jsonEnabled,
            boolean trashEnabled,
            List<Column> columns,
            List<Finder> finders,
            String order,
            List<String> references
    ) {
    }

    /** A column; {@code primary} is only written when true. {@code entity}/{@code mappingTable} describe collections. */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record Column(
            String name,
            String type,
            boolean primary,
            String dbName,
            String entity,
            String mappingTable,
            boolean localized
    ) {
    }

    /** A generated finder; {@code columns} are the columns it filters by. */
    @JsonInclude(value = JsonInclude.Include.CUSTOM, valueFilter = FrontendOmit.class)
    public record Finder(
            String name,
            String returnType,
            boolean unique,
            List<String> columns
    ) {
    }
}
