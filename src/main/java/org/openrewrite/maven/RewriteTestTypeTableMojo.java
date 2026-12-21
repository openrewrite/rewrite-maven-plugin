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

import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.ResolutionScope;

/**
 * Create a TypeTable in {@code src/test/resources/META-INF/rewrite/classpath.tsv.gz} for {@code rewrite.recipeArtifactCoordinates},
 * for types that only the recipe tests need, keeping them out of the recipe jar.
 * {@code ./mvnw rewrite:testTypetable}
 */
@Mojo(name = "testTypetable", requiresDependencyResolution = ResolutionScope.TEST, defaultPhase = LifecyclePhase.GENERATE_TEST_RESOURCES)
public class RewriteTestTypeTableMojo extends AbstractRewriteTypeTableMojo {

    @Override
    protected String getResourceDirectory() {
        return project.getTestResources().get(0).getDirectory();
    }
}
