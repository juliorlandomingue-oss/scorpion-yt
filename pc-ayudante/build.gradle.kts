// Ayudante de YouTube de Play Pro para PC: Play Pro la abre como programa aparte y le habla por texto (una línea JSON por pedido).
// Se arma con: gradle jar  (y se corre con las dependencias al lado: java -cp "carpeta/*" com.scorpiontv.ythelper.AyudanteKt)
plugins { kotlin("jvm") version "2.2.10" }
kotlin { jvmToolchain(21) }
dependencies {
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    implementation("com.github.TeamNewPipe:nanojson:e9d656ddb49a412a5a0a5d5ef20ca7ef09549996")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")
}
