import org.jetbrains.kotlin.gradle.dsl.JvmTarget
plugins { kotlin("jvm") }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
dependencies {
    api(project(":core")) // Vec3, Quat e OrientationFilter
    testImplementation("junit:junit:4.13.2")
}
// Servidor com um jogador simulado, para ver o jogo no navegador sem celular.
tasks.register<JavaExec>("demo") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("br.com.acordazumbi.core.DemoKt")
    args = (findProperty("demoArgs") as String? ?: "").split(" ").filter { it.isNotEmpty() }
}
