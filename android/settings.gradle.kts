pluginManagement {
    repositories {
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

// the classes the build scripts use, from build-logic/ (see build.gradle.kts)
includeBuild("build-logic")

rootProject.name = "car-charge-planner-android"

include(":engine", ":engine-lint", ":app")
