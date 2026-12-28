package onmaru

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.build.event.BuildEventsListenerRegistry
import org.gradle.api.provider.Provider
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.testing.Test
import org.gradle.tooling.events.FinishEvent
import org.gradle.tooling.events.OperationCompletionListener
import org.gradle.tooling.events.task.TaskFinishEvent
import org.gradle.tooling.events.task.TaskOperationDescriptor
import org.gradle.tooling.events.task.TaskSuccessResult
import org.gradle.tooling.events.task.TaskSkippedResult
import javax.inject.Inject
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.util.concurrent.CopyOnWriteArrayList

abstract class CiLayerTaskEvents : BuildService<CiLayerTaskEvents.Parameters>, OperationCompletionListener, AutoCloseable {
    interface Parameters : BuildServiceParameters {
        val output: RegularFileProperty
    }

    private val events = CopyOnWriteArrayList<String>()

    override fun onFinish(event: FinishEvent) {
        if (event !is TaskFinishEvent) return
        val descriptor = event.descriptor as? TaskOperationDescriptor ?: return
        val result = event.result
        val outcome = when (result) {
            is TaskSuccessResult -> when {
                result.isFromCache -> "FROM_CACHE"
                result.isUpToDate -> "UP_TO_DATE"
                else -> "EXECUTED"
            }
            is TaskSkippedResult -> "SKIPPED"
            else -> "FAILED"
        }
        val duration = (result.endTime - result.startTime).coerceAtLeast(0)
        events.add("{\"task\":\"${escape(descriptor.taskPath)}\",\"outcome\":\"$outcome\",\"duration_ms\":$duration}")
    }

    override fun close() {
        val file = parameters.output.get().asFile.toPath()
        Files.createDirectories(file.parent)
        val json = "{\"schema\":\"onmaru-ci-layer-events/1.0\",\"layer\":\"gradle\",\"tasks\":[${events.joinToString(",")}] }\n"
        Files.writeString(file, json, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
    }

    private fun escape(value: String): String = value.replace("\\", "\\\\").replace("\"", "\\\"")
}

abstract class CiLayerCollectorPlugin @Inject constructor(
    private val listenerRegistry: BuildEventsListenerRegistry,
) : Plugin<Project> {
    override fun apply(project: Project) {
        if (project != project.rootProject) return
        val enabled = project.providers.gradleProperty("onmaru.ci.performance.enabled")
            .map(String::toBoolean).getOrElse(false)
        if (!enabled) return

        val output = project.layout.buildDirectory.file("ci-performance/gradle-task-events.json")
        val service = project.gradle.sharedServices.registerIfAbsent(
            "onmaruCiLayerTaskEvents", CiLayerTaskEvents::class.java,
        ) {
            parameters.output.set(output)
        }
        listenerRegistry.onTaskCompletion(service)

        project.allprojects {
            val outputDir = layout.buildDirectory.dir("ci-performance").get().asFile.absolutePath
            tasks.withType(Test::class.java).configureEach {
                environment("ONMARU_CI_LAYER_EVENTS", "true")
                environment("ONMARU_CI_LAYER_OUTPUT", outputDir)
            }
        }
    }
}
