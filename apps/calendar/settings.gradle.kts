pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "Calendar"
include(
    ":glasmio-core",
    ":glasmio-glass",
    ":glasmio-ui",
    ":glasmio-scaffold",
    ":glasmio-preference",
    ":glasmio-icons",
    ":calendar",
)
project(":glasmio-core").projectDir = file("../Notes/glasmio-core")
project(":glasmio-glass").projectDir = file("../Notes/glasmio-glass")
project(":glasmio-ui").projectDir = file("../Notes/glasmio-ui")
project(":glasmio-scaffold").projectDir = file("../Notes/glasmio-scaffold")
project(":glasmio-preference").projectDir = file("../Notes/glasmio-preference")
project(":glasmio-icons").projectDir = file("../Notes/glasmio-icons")
