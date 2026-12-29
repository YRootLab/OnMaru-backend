plugins {
    id("onmaru.spring-boot-app-conventions")
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
}

springBoot {
    buildInfo {
        properties {
            excludes.set(setOf("time"))
            additional = mapOf(
                "gitSha" to providers.environmentVariable("ONMARU_BUILD_GIT_SHA").getOrElse("unknown")
            )
        }
    }
}

dependencyManagement {
    dependencies {
        dependency("com.fasterxml.jackson.core:jackson-core:2.21.7")
        dependency("com.fasterxml.jackson.core:jackson-databind:2.21.7")
        dependency("tools.jackson.core:jackson-core:3.1.7")
        dependency("tools.jackson.core:jackson-databind:3.1.7")
        dependency("org.apache.tomcat.embed:tomcat-embed-core:11.0.29")
        dependency("org.apache.tomcat.embed:tomcat-embed-el:11.0.29")
        dependency("org.apache.tomcat.embed:tomcat-embed-websocket:11.0.29")
    }
}

dependencies {
    implementation(project(":adapters:persistence-jdbc"))
    implementation(project(":adapters:tourism-api"))
    implementation(project(":adapters:persistence-jdbc"))
    implementation(project(":modules:audio"))
    implementation(project(":modules:catalog"))
    implementation(project(":modules:kcontents"))
    implementation(project(":modules:community"))
    implementation(project(":modules:identity"))
    implementation(project(":modules:insights"))
    implementation(project(":modules:journey"))
    implementation(project(":modules:operations"))
    implementation(project(":modules:shared-web"))
    implementation(project(":modules:stamp"))
    implementation(project(":modules:map-collab"))

    constraints {
        implementation("com.fasterxml.jackson.core:jackson-core:2.21.7")
        implementation("com.fasterxml.jackson.core:jackson-databind:2.21.7")
        implementation("tools.jackson.core:jackson-core:3.1.7")
        implementation("tools.jackson.core:jackson-databind:3.1.7")
        implementation("org.apache.tomcat.embed:tomcat-embed-core:11.0.29")
        implementation("org.apache.tomcat.embed:tomcat-embed-el:11.0.29")
        implementation("org.apache.tomcat.embed:tomcat-embed-websocket:11.0.29")
    }

    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-websocket")
    implementation("redis.clients:jedis")
    testImplementation("com.zaxxer:HikariCP")
    implementation("org.springframework.boot:spring-boot-flyway")
    implementation("org.springframework.security:spring-security-crypto")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.5")
    implementation("io.micrometer:micrometer-tracing-bridge-otel")
    runtimeOnly("io.micrometer:micrometer-registry-otlp")
    runtimeOnly("io.opentelemetry:opentelemetry-exporter-otlp")
    runtimeOnly(libs.flyway.postgresql)
    runtimeOnly(libs.postgresql)

    testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation(libs.archunit.junit5)
    testImplementation(libs.testcontainers)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly(libs.postgresql)
}

val requestedSpringApiShard = providers.gradleProperty("onmaru.test.shard")

tasks.named<Test>("test") {
    // Keep local, benchmark and load-test defaults serial. CI opts in per invocation.
    val forks = providers.gradleProperty("onmaru.ci.spring-forks").orNull?.toInt() ?: 1
    require(forks in 1..2) { "onmaru.ci.spring-forks must be 1 or 2" }
    if (!requestedSpringApiShard.isPresent && !providers.environmentVariable("PLANNER_TEST_PORT").isPresent) {
        maxParallelForks = forks
    }
    providers.gradleProperty("onmaru.ci.lane").orNull?.let { lane ->
        require(!requestedSpringApiShard.isPresent && lane in setOf("core", "web", "jdbc", "schema", "upgrade"))
        // One total function, including nested classes. Unknown packages stay in core.
        inputs.property("ciLane", lane)
        exclude {
            if (it.isDirectory) return@exclude false
            val path = it.path
            val name = it.name.substringBefore('$').substringBefore('.')
            val owner = when {
                // Run the 30k-place performance contract alongside the lighter schema checks.
                name == "JdbcTourApiCatalogPublisherTests" -> "schema"
                name in setOf("StagingFixtureTests", "AiPostgresRuntimeIntegrationTests",
                    "DatabaseMigrationContractTests", "JourneyMigrationTests", "CatalogMigrationTests",
                    "IdentityMigrationTests", "JdbcResearchJobStoreTests") -> "upgrade"
                name.contains("Migration") || name.startsWith("RetentionCleanup") -> "schema"
                "/testing/postgres/" in path || "/testing/transaction/" in path -> "jdbc"
                "/web/" in path || "/security/" in path -> "web"
                else -> "core"
            }
            owner != lane
        }
    }
    // The planner load fixture alone enables a pool. Keep Boot datasource detection unchanged elsewhere.
    if (!providers.environmentVariable("PLANNER_TEST_PORT").isPresent) {
        classpath = classpath.filter { !it.name.startsWith("HikariCP-") }
    }
    requestedSpringApiShard.orNull?.let { shard ->
        filter {
            when (shard) {
                "unit-contract" -> {
                    excludeTestsMatching("com.yrootlab.onmaru.testing.postgres.*")
                    excludeTestsMatching("com.yrootlab.onmaru.tourism.audio.*")
                }
                "postgres-catalog" -> includeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Catalog*")
                "postgres-audio" -> {
                    includeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Audio*")
                    includeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Odii*")
                    includeTestsMatching("com.yrootlab.onmaru.tourism.audio.*")
                }
                "postgres-other" -> {
                    includeTestsMatching("com.yrootlab.onmaru.testing.postgres.*")
                    excludeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Catalog*")
                    excludeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Audio*")
                    excludeTestsMatching("com.yrootlab.onmaru.testing.postgres.*Odii*")
                }
                else -> error("Unknown onmaru.test.shard: $shard")
            }
        }
    }
}

// Strict, isolated migration/JDBC lane. Kept separate from the normal spring-api
// test task so ARM64 PostGIS emulation is observable without weakening CI gates.
tasks.register<Test>("jdbcAcceptanceTest") {
    description = "Runs strict Flyway/PostgreSQL migration and JDBC acceptance tests"
    group = "verification"
    testClassesDirs = tasks.named<Test>("test").get().testClassesDirs
    classpath = tasks.named<Test>("test").get().classpath
    include("**/DatabaseMigrationContractTests.class")
    // The 911 lane is intentionally a real PostgreSQL/Testcontainers acceptance
    // gate, not only a Flyway schema check. Keep the caller-owned transaction and
    // worker projection journeys in this isolated task as well.
    include("**/testing/transaction/*Tests.class")
    include("**/testing/postgres/JdbcExplorationStoreIntegrationTests.class")
    reports.junitXml.outputLocation.set(layout.buildDirectory.dir("test-results/jdbcAcceptanceTest"))
    reports.html.outputLocation.set(layout.buildDirectory.dir("reports/tests/jdbcAcceptanceTest"))
    shouldRunAfter(tasks.named("testClasses"))
}

// The proposed wire contract is never packaged in the production bootJar.
val plannerContract = tasks.register<Sync>("stagePlannerContract") {
    from(rootProject.layout.projectDirectory.dir("docs/domains/journey/features/realtime-planner/contracts")) {
        include("START-HERE.md", "api-index.md", "planner-room.openapi.json", "planner-room.ws.schema.json", "swagger.html", "Swagger-LICENSE.txt", "fe-handoff.md", "diary-example.json", "examples.json", "api-and-data-contracts.md")
        into("static/planner-contract")
    }
    into(layout.buildDirectory.dir("planner-contract"))
}

if (providers.gradleProperty("plannerContract").isPresent) {
    tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
        classpath(plannerContract)
    }
}
tasks.named<Test>("test") {
    classpath += files(plannerContract)
}

tasks.register<Zip>("plannerContractZip") {
    from(plannerContract.map { it.destinationDir.resolve("static/planner-contract") })
    archiveFileName.set("onmaru-planner-fe.zip")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
}

// Isolated lab only. Forked workers use the test classpath and loopback fixtures.
tasks.register<JavaExec>("plannerFailoverLab") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.yrootlab.onmaru.web.planner.PlannerFailoverLab")
    javaLauncher.set(javaToolchains.launcherFor(java.toolchain))
}
