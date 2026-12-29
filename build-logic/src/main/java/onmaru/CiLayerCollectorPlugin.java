package onmaru;

import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.inject.Inject;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.services.BuildService;
import org.gradle.api.services.BuildServiceParameters;
import org.gradle.api.tasks.testing.Test;
import org.gradle.build.event.BuildEventsListenerRegistry;
import org.gradle.tooling.events.FinishEvent;
import org.gradle.tooling.events.OperationCompletionListener;
import org.gradle.tooling.events.task.TaskFinishEvent;
import org.gradle.tooling.events.task.TaskSkippedResult;
import org.gradle.tooling.events.task.TaskSuccessResult;

public abstract class CiLayerCollectorPlugin implements Plugin<Project> {
    @Inject
    protected abstract BuildEventsListenerRegistry getListenerRegistry();

    @Override
    public void apply(Project project) {
        if (project != project.getRootProject() || !Boolean.parseBoolean(project.getProviders()
                .gradleProperty("onmaru.ci.performance.enabled").getOrElse("false"))) {
            return;
        }
        var output = project.getLayout().getBuildDirectory().file("ci-performance/gradle-task-events.json");
        var service = project.getGradle().getSharedServices().registerIfAbsent(
                "onmaruCiLayerTaskEvents", Events.class, spec -> spec.getParameters().getOutput().set(output));
        getListenerRegistry().onTaskCompletion(service);

        project.allprojects(module -> {
            var dir = module.getLayout().getBuildDirectory().dir("ci-performance").get().getAsFile();
            module.getTasks().withType(Test.class).configureEach(test -> {
                test.environment("ONMARU_CI_LAYER_EVENTS", "true");
                test.environment("ONMARU_CI_LAYER_OUTPUT", dir.getAbsolutePath());
            });
        });
    }

    public interface Parameters extends BuildServiceParameters {
        RegularFileProperty getOutput();
    }

    public abstract static class Events implements BuildService<Parameters>, OperationCompletionListener, AutoCloseable {
        private final ConcurrentLinkedQueue<String> events = new ConcurrentLinkedQueue<>();

        @Override
        public void onFinish(FinishEvent event) {
            if (!(event instanceof TaskFinishEvent task)) return;
            var result = task.getResult();
            String outcome;
            if (result instanceof TaskSuccessResult success) {
                outcome = success.isFromCache() ? "FROM_CACHE" : success.isUpToDate() ? "UP_TO_DATE" : "EXECUTED";
            } else {
                outcome = result instanceof TaskSkippedResult ? "SKIPPED" : "FAILED";
            }
            var path = task.getDescriptor().getTaskPath().replace("\\", "\\\\").replace("\"", "\\\"");
            var duration = Math.max(0, result.getEndTime() - result.getStartTime());
            events.add("{\"task\":\"" + path + "\",\"outcome\":\"" + outcome + "\",\"duration_ms\":" + duration + "}");
        }

        @Override
        public void close() throws IOException {
            var file = getParameters().getOutput().get().getAsFile().toPath();
            Files.createDirectories(file.getParent());
            Files.writeString(file, "{\"schema\":\"onmaru-ci-layer-events/1.0\",\"layer\":\"gradle\",\"tasks\":["
                    + String.join(",", events) + "]}\n");
        }
    }
}
