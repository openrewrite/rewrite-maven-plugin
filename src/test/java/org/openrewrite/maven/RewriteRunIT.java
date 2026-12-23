/*
 * Copyright 2020 the original author or authors.
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * https://www.apache.org/licenses/LICENSE-2.0
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openrewrite.maven;

import com.soebes.itf.jupiter.extension.*;
import com.soebes.itf.jupiter.maven.MavenExecutionResult;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledForJreRange;
import org.junit.jupiter.api.condition.JRE;
import org.junit.jupiter.api.condition.OS;
import org.openrewrite.maven.jupiter.extension.GitJupiterExtension;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static com.soebes.itf.extension.assertj.MavenITAssertions.assertThat;
import static java.util.stream.Collectors.toList;
import static org.assertj.core.api.Assertions.as;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;
import static org.openrewrite.PathUtils.separatorsToSystem;

@MavenGoal("${project.groupId}:${project.artifactId}:${project.version}:run")
@GitJupiterExtension
@MavenJupiterExtension
@MavenOption(MavenCLIOptions.NO_TRANSFER_PROGRESS)
@MavenOption(MavenCLIExtra.MUTE_PLUGIN_VALIDATION_WARNING)
class RewriteRunIT {

    @MavenTest
    void multi_module_project(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .anySatisfy(line -> assertThat(line).contains("org.openrewrite.staticanalysis.SimplifyBooleanExpression"));
    }

    @MavenTest
    void multi_module_resources(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .contains("Changes have been made to %s by:".formatted(separatorsToSystem("project/a/src/main/resources/example.xml")))
                .contains("    org.openrewrite.xml.ChangeTagName: {elementName=/foo, newName=bar}");
    }

    @MavenGoal("generate-test-sources")
    @MavenTest
    @SystemProperties({
            @SystemProperty(value = "rewrite.activeRecipes", content = "org.openrewrite.java.search.FindTypes"),
            @SystemProperty(value = "rewrite.options", content = "fullyQualifiedTypeName=org.junit.jupiter.api.Test")
    })
    void multi_source_sets_project(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .contains("Changes have been made to %s by:".formatted(separatorsToSystem("project/src/integration-test/java/sample/IntegrationTest.java")))
                .contains("Changes have been made to %s by:".formatted(separatorsToSystem("project/src/test/java/sample/RegularTest.java")));
    }

    @MavenGoal("generate-sources")
    @MavenTest
    @SystemProperties({
            @SystemProperty(value = "rewrite.activeRecipes", content = "org.openrewrite.java.format.SingleLineComments"),
    })
    void multi_main_source_sets_project(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .contains("Changes have been made to project/src/main/java/sample/MainClass.java by:")
                .contains("Changes have been made to project/src/additional-main/java/sample/AdditionalMainClass.java by:");
    }

    @MavenTest
    void basedir_resource_no_plaintext_leak(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .contains(
                        "Changes have been made to %s by:".formatted(separatorsToSystem("project/src/main/java/sample/Main.java")),
                        "Changes have been made to %s by:".formatted(separatorsToSystem("project/src/test/java/sample/MainTest.java"))
                )
                .noneSatisfy(line -> assertThat(line).contains("org.openrewrite.FindCollidingSourceFiles"));
    }

    @MavenTest
    void single_project(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .anySatisfy(line -> assertThat(line).contains("org.openrewrite.java.format.AutoFormat"));
    }

    @MavenTest
    void checkstyle_inline_rules(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .noneSatisfy(line -> assertThat(line).contains("Unable to parse checkstyle configuration"));
    }

    @MavenTest
    void recipe_project(MavenExecutionResult result) {
        assertThat(result)
                .isFailure()
                .out()
                .error()
                .anySatisfy(line -> assertThat(line).contains(separatorsToSystem("/sample/ThrowingRecipe.java"), "This recipe throws an exception"));
    }

    @MavenTest
    void quark_project(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .anySatisfy(line -> assertThat(line).contains("some.jks"));
    }

    @MavenTest
    @SystemProperties({
            @SystemProperty(value = "rewrite.activeRecipes", content = "org.openrewrite.maven.RemovePlugin"),
            @SystemProperty(value = "rewrite.options", content = "groupId=org.openrewrite.maven,artifactId=rewrite-maven-plugin")
    })
    void command_line_options(MavenExecutionResult result) {
        assertThat(result).isSuccessful().out().error().isEmpty();
        assertThat(result).isSuccessful().out().warn()
                .contains("Changes have been made to %s by:".formatted(separatorsToSystem("project/pom.xml")))
                .contains("    org.openrewrite.maven.RemovePlugin: {groupId=org.openrewrite.maven, artifactId=rewrite-maven-plugin}");
        assertThat(result.getMavenProjectResult().getModel().getBuild()).isNull();
    }

    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Quotes for comment are removed during execution")
    @SystemProperties({
            @SystemProperty(value = "rewrite.activeRecipes", content = "org.openrewrite.java.AddCommentToMethod"),
            @SystemProperty(value = "rewrite.options", content = "comment='{\"test\":{\"some\":\"yeah\"}}',methodPattern=sample.SomeClass doTheThing(..)")
    })
    @MavenTest
    void command_line_options_json(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .contains("Changes have been made to %s by:".formatted(separatorsToSystem("project/src/main/java/sample/SomeClass.java")))
                .contains("    org.openrewrite.java.AddCommentToMethod: {comment='{\"test\":{\"some\":\"yeah\"}}', methodPattern=sample.SomeClass doTheThing(..)}");
    }

    @MavenTest
    void java_upgrade_project(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .filteredOn(line -> line.contains("Changes have been made"))
                .hasSize(1);
    }

    @MavenTest
    void java_compiler_plugin_project(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .filteredOn(line -> line.contains("Changes have been made"))
                .hasSize(1);
    }

    @MavenTest
    void container_masks(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .contains(
                        "Changes have been made to %s by:".formatted(separatorsToSystem("project/containerfile.build")),
                        "Changes have been made to %s by:".formatted(separatorsToSystem("project/Dockerfile")),
                        "Changes have been made to %s by:".formatted(separatorsToSystem("project/Containerfile")),
                        "Changes have been made to %s by:".formatted(separatorsToSystem("project/build.dockerfile"))
                );
    }

    @MavenTest
    void datatable_export(MavenExecutionResult result) throws Exception {
        assertThat(result).isSuccessful().out().error().isEmpty();
        assertThat(result).isSuccessful().out().warn()
                .contains("Changes have been made to %s by:".formatted(separatorsToSystem("project/pom.xml")))
                .contains(
                        "    org.openrewrite.maven.search.DependencyInsight: {groupIdPattern=*, artifactIdPattern=guava, scope=compile}",
                        "        org.openrewrite.maven.search.DependencyInsight: {groupIdPattern=*, artifactIdPattern=lombok, scope=compile}"
                );
        Path targetProjectDirectory = result.getMavenProjectResult().getTargetProjectDirectory();

        // Verify that a CSV file with DependenciesInUse datatable exists
        Path datatablesDir = targetProjectDirectory.resolve("target/rewrite/datatables");
        assertThat(datatablesDir).exists().isDirectory();

        // Find the timestamped directory (format: YYYY-MM-DD_HH-mm-ss-SSS)
        Path csvFile;
        try (Stream<Path> timestampedDirs = Files.list(datatablesDir)) {
            Path timestampedDir = timestampedDirs
                    .filter(Files::isDirectory)
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("No timestamped directory found in " + datatablesDir));

            try (Stream<Path> csvFiles = Files.list(timestampedDir)) {
                csvFile = csvFiles
                        .filter(p -> p.getFileName().toString().startsWith("org.openrewrite.maven.table.DependenciesInUse") &&
                                p.getFileName().toString().endsWith(".csv"))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("No DependenciesInUse CSV file found in " + timestampedDir));
            }
            assertThat(csvFile).exists().isRegularFile();
        }

        // Verify CSV contains expected structure and data rows
        // CSV format: 3 comment lines (@name, @instanceName, @group), header row, data rows
        List<String> lines = Files.readAllLines(csvFile);
        // Filter out comment lines
        List<String> dataLines = lines.stream()
                .filter(l -> !l.startsWith("#"))
                .collect(toList());
        assertThat(dataLines)
                .hasSizeGreaterThanOrEqualTo(3) // header + 2 data rows
                .first(as(STRING))
                .contains("groupId", "artifactId"); // CSV header

        // Get only the data rows (skip header)
        assertThat(dataLines.subList(1, dataLines.size()))
                .hasSizeGreaterThanOrEqualTo(2)
                .anySatisfy(line -> assertThat(line).contains("com.google.guava", "guava"))
                .anySatisfy(line -> assertThat(line).contains("org.projectlombok", "lombok"));
    }

    @MavenTest
    @SystemProperty(value = "rewrite.additionalPlainTextMasks", content = "**/*.ext,**/.in-root")
    void plaintext_masks(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful()
                .out()
                .warn()
                .contains(
                        "Changes have been made to %s by:".formatted(separatorsToSystem("project/src/main/java/sample/in-src.ext")),
                        "Changes have been made to %s by:".formatted(separatorsToSystem("project/.in-root")),
                        "Changes have been made to %s by:".formatted(separatorsToSystem("project/from-default-list.py")),
                        "Changes have been made to %s by:".formatted(separatorsToSystem("project/src/main/java/sample/Dummy.java"))
                )
                .doesNotContain("in-root.ignored");
    }

    /**
     * On JDK 25, Lombok annotation processing on comment-free main sources followed by test sources
     * with comments triggers a LinkageError in JavaUnrestrictedClassLoader.defineClass().
     * Requires --add-exports flags in .mvn/jvm.config for the fallback to work.
     */
    @MavenTest
    @EnabledForJreRange(min = JRE.JAVA_25)
    void lombok_jdk25_linkage_error(MavenExecutionResult result) {
        assertThat(result)
                .isSuccessful();
    }
}
