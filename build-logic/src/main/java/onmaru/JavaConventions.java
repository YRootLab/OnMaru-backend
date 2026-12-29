package onmaru;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.tasks.testing.Test;
import org.gradle.jvm.toolchain.JavaLanguageVersion;

/** Shared JVM defaults. Modules still own their dependencies and Boot configuration. */
public final class JavaConventions {
    private JavaConventions() {}

    private static void configure(Project project, String plugin) {
        project.getPluginManager().apply(plugin);
        project.getExtensions().getByType(JavaPluginExtension.class)
                .getToolchain().getLanguageVersion().set(JavaLanguageVersion.of(21));
        project.getTasks().withType(Test.class).configureEach(test -> test.useJUnitPlatform());
    }

    public static class Library implements Plugin<Project> {
        @Override
        public void apply(Project project) {
            configure(project, "java-library");
        }
    }

    public static class App implements Plugin<Project> {
        @Override
        public void apply(Project project) {
            configure(project, "java");
        }
    }
}
