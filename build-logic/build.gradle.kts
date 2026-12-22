plugins {
    `kotlin-dsl`
    `java-gradle-plugin`
}

gradlePlugin {
    plugins {
        create("ciLayerCollector") {
            id = "onmaru.ci-layer-collector"
            implementationClass = "onmaru.CiLayerCollectorPlugin"
        }
    }
}

repositories {
    gradlePluginPortal()
    mavenCentral()
}
