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

import org.apache.maven.RepositoryUtils;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.MojoExecutionException;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.collection.CollectRequest;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.aether.resolution.ArtifactRequest;
import org.eclipse.aether.resolution.ArtifactResolutionException;
import org.eclipse.aether.resolution.ArtifactResult;
import org.eclipse.aether.resolution.DependencyRequest;
import org.eclipse.aether.resolution.DependencyResolutionException;
import org.eclipse.aether.resolution.DependencyResult;
import org.eclipse.aether.resolution.VersionRangeRequest;
import org.eclipse.aether.resolution.VersionRangeResolutionException;
import org.eclipse.aether.resolution.VersionRangeResult;
import org.eclipse.aether.util.artifact.JavaScopes;
import org.eclipse.aether.version.Version;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import static java.util.Collections.emptyList;
import static java.util.Collections.emptySet;
import static java.util.stream.Collectors.toList;

public class ArtifactResolver {
    private static final Pattern PRE_RELEASE = Pattern.compile(
            "(?i).*[.-](snapshot|alpha|beta|preview|ea|m[.-]?\\d+|rc|cr)(?![a-z]).*");

    private final RepositorySystem repositorySystem;
    private final RepositorySystemSession repositorySystemSession;
    private final List<RemoteRepository> remoteRepositories;

    public ArtifactResolver(RepositorySystem repositorySystem, MavenSession session) {
        this.repositorySystem = repositorySystem;
        this.repositorySystemSession = session.getRepositorySession();
        this.remoteRepositories = RepositoryUtils.toRepos(session.getCurrentProject().getRemoteArtifactRepositories());
    }

    public Artifact createArtifact(String coordinates) throws MojoExecutionException {
        String[] parts = coordinates.split(":");
        if (parts.length < 3) {
            throw new MojoExecutionException("Must include at least groupId:artifactId:version in artifact coordinates" + coordinates);
        }

        return new DefaultArtifact(parts[0], parts[1], null, "jar", parts[2]);
    }

    public Artifact resolveArtifact(Artifact artifact) throws MojoExecutionException {
        try {
            ArtifactRequest request = new ArtifactRequest(resolveVersionRange(artifact), remoteRepositories, null);
            return repositorySystem.resolveArtifact(repositorySystemSession, request).getArtifact();
        } catch (ArtifactResolutionException e) {
            throw new MojoExecutionException("Failed to resolve artifact " + artifact, e);
        }
    }

    private Artifact resolveVersionRange(Artifact artifact) throws MojoExecutionException {
        try {
            VersionRangeRequest request = new VersionRangeRequest(artifact, remoteRepositories, null);
            VersionRangeResult result = repositorySystem.resolveVersionRange(repositorySystemSession, request);
            if (result.getHighestVersion() == null) {
                throw noVersionsAvailable(artifact, result);
            }
            return artifact.setVersion(highestReleaseOrElsePreRelease(result));
        } catch (VersionRangeResolutionException e) {
            throw new MojoExecutionException("Failed to resolve version range of " + artifact, e);
        }
    }

    private static String highestReleaseOrElsePreRelease(VersionRangeResult result) {
        List<Version> ascendingVersions = result.getVersions();
        for (int i = ascendingVersions.size() - 1; i >= 0; i--) {
            String version = ascendingVersions.get(i).toString();
            if (!PRE_RELEASE.matcher(version).matches()) {
                return version;
            }
        }
        return result.getHighestVersion().toString();
    }

    private static MojoExecutionException noVersionsAvailable(Artifact artifact, VersionRangeResult result) {
        StringBuilder message = new StringBuilder("No versions available for " + artifact + " within specified range");
        for (Exception repositoryFailure : result.getExceptions()) {
            message.append("\n  ").append(repositoryFailure.getMessage());
        }
        MojoExecutionException exception = new MojoExecutionException(message.toString());
        result.getExceptions().forEach(exception::addSuppressed);
        return exception;
    }

    public Set<Artifact> resolveArtifactsAndDependencies(Set<Artifact> artifacts) throws MojoExecutionException {
        if (artifacts.isEmpty()) {
            return emptySet();
        }

        Set<Artifact> elements = new HashSet<>();
        try {
            List<Dependency> dependencies = artifacts.stream().map(a -> new Dependency(a, JavaScopes.RUNTIME)).collect(toList());
            CollectRequest collectRequest =
                    new CollectRequest(dependencies, emptyList(), remoteRepositories);
            DependencyRequest dependencyRequest = new DependencyRequest();
            dependencyRequest.setCollectRequest(collectRequest);
            DependencyResult dependencyResult =
                    repositorySystem.resolveDependencies(repositorySystemSession, dependencyRequest);

            for (ArtifactResult resolved : dependencyResult.getArtifactResults()) {
                elements.add(resolved.getArtifact());
            }
            return elements;
        } catch (DependencyResolutionException e) {
            throw new MojoExecutionException("Failed to resolve requested artifacts transitive dependencies.", e);
        }
    }
}
