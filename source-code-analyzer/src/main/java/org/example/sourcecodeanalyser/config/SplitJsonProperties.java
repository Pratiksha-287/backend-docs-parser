package org.example.sourcecodeanalyser.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code analyzer.output.split-json.*}. With {@code enabled=false} (the default) nothing changes: the API returns the
 * single complete JSON. See docs/split-json-output.md.
 */
@Component
@ConfigurationProperties(prefix = "analyzer.output.split-json")
public class SplitJsonProperties {

    private boolean enabled = false;
    /** Directory the JSON files are written to (created when missing). */
    private String outputDirectory = "output";
    private String mainOutputFile = "repository-analysis.json";
    private List<Group> groups = new ArrayList<>();

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getOutputDirectory() { return outputDirectory; }
    public void setOutputDirectory(String outputDirectory) { this.outputDirectory = outputDirectory; }
    public String getMainOutputFile() { return mainOutputFile; }
    public void setMainOutputFile(String mainOutputFile) { this.mainOutputFile = mainOutputFile; }
    public List<Group> getGroups() { return groups; }
    public void setGroups(List<Group> groups) { this.groups = groups == null ? new ArrayList<>() : groups; }

    public static class Group {
        private String name;
        /** Defaults to {@code <name>-analysis.json}. */
        private String outputFile;
        private String description;
        /** Repository-relative folders (or files) whose analysis goes into this group's JSON. */
        private List<String> paths = new ArrayList<>();

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getOutputFile() { return outputFile; }
        public void setOutputFile(String outputFile) { this.outputFile = outputFile; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public List<String> getPaths() { return paths; }
        public void setPaths(List<String> paths) { this.paths = paths == null ? new ArrayList<>() : paths; }
    }
}
