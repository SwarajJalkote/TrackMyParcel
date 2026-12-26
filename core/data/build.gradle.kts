plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    jvmToolchain(17)
}

sqldelight {
    databases {
        create("TrackMyParcelDb") {
            packageName.set("dev.trackmyparcel.core.data.db")
        }
    }
}

dependencies {
    api(project(":core:model"))
    api(project(":core:eta"))
    api(project(":core:provider"))
    api(libs.sqldelight.runtime)
    api(libs.sqldelight.coroutines)
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.sqldelight.sqlite.driver)
    testImplementation(libs.kotlinx.coroutines.test)
}
