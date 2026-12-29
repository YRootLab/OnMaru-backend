plugins {
    `java-gradle-plugin`
}

gradlePlugin {
    plugins {
        create("javaLibraryConventions") {
            id = "onmaru.java-library-conventions"
            implementationClass = "onmaru.JavaConventions\$Library"
        }
        create("springBootAppConventions") {
            id = "onmaru.spring-boot-app-conventions"
            implementationClass = "onmaru.JavaConventions\$App"
        }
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
