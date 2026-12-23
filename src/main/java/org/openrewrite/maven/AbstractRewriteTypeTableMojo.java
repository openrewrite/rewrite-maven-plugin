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

import org.apache.maven.plugin.MojoExecutionException;
import org.eclipse.aether.artifact.Artifact;
import org.openrewrite.java.internal.parser.TypeTable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

import static java.nio.file.Files.exists;

/**
 * Base mojo for rewrite:typetable and rewrite:testTypetable.
 */
public abstract class AbstractRewriteTypeTableMojo extends AbstractRewriteMojo {

    protected abstract String getResourceDirectory();

    @Override
    public void execute() throws MojoExecutionException {
        Set<String> recipeArtifactCoordinates = getRecipeArtifactCoordinates();
        Path tsvFile = Paths.get(getResourceDirectory()).resolve(TypeTable.DEFAULT_RESOURCE_PATH);
        Path parentFile = tsvFile.getParent();
        if (!parentFile.toFile().mkdirs() && !exists(parentFile)) {
            throw new MojoExecutionException("Unable to create " + parentFile);
        }

        try (TypeTable.Writer writer = TypeTable.newWriter(Files.newOutputStream(tsvFile))) {
            ArtifactResolver resolver = new ArtifactResolver(repositorySystem, mavenSession);
            Set<String> written = new HashSet<>();
            for (String recipeArtifactCoordinate : recipeArtifactCoordinates) {
                Artifact artifact = resolver.resolveArtifact(resolver.createArtifact(recipeArtifactCoordinate));
                if (!written.add(artifact.toString())) {
                    continue;
                }
                writer.jar(artifact.getGroupId(), artifact.getArtifactId(), artifact.getVersion())
                        .write(artifact.getFile().toPath());
                getLog().info(String.format("Wrote %s", artifact));
            }
            getLog().info("Wrote " + project.getBasedir().toPath().relativize(tsvFile));

        } catch (IOException e) {
            throw new MojoExecutionException("Unable to generate TypeTable", e);
        }
    }
}
