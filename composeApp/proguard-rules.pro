# ==========================================================================
#  NextcloudApps — R8 / ProGuard rules
# ==========================================================================
#
#  Enabled on 2026-04-19 (P0-3). The goal is to let R8 shrink, obfuscate and
#  optimise the release APK while preserving the reflection-driven code paths
#  that kotlinx.serialization, Ktor, Koin, Room and Tink rely on.
#
#  Conventions:
#   - Keep rules are grouped by library so they are easy to audit.
#   - Every rule is justified by a short comment explaining WHY it exists;
#     a rule with no reason should be removed.
#   - Start with the defaults in `proguard-android-optimize.txt` (applied at
#     the build-type level) and only add what's needed on top.
# ==========================================================================

# --------------------------------------------------------------------------
#  Global attributes + Kotlin metadata
# --------------------------------------------------------------------------

# Keep generic signatures so reflection-based libraries (Kotlinx.serialization,
# Moshi-like scanners, tests) can resolve parameter types. Also keep annotations
# — both Kotlin metadata and Ktor's header-annotation processors need them.
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Kotlin @Metadata: deliberadamente NO se keepea.
#
# Aquí hubo `-keep @kotlin.Metadata class *` desde 2026-04-19. El compilador de
# Kotlin pone @Metadata en TODA clase Kotlin, así que esa regla impedía a R8
# eliminar código muerto y renombrar clases en el 100% del código propio y de
# las dependencias Kotlin: R8 estaba encendido pero neutralizado. El backlog
# daba P0-3 ("Release APK ships without R8") por cerrado y no lo estaba.
# Retirada en la auditoría 2026-07-27.
#
# Quién lee @kotlin.Metadata en runtime: SOLO kotlin-reflect. Y kotlin-reflect
# no está en este proyecto (0 referencias en libs.versions.toml, 0 en los
# build.gradle.kts). El código propio tampoco hace reflexión: 0 usos de
# Class.forName / .javaClass / newInstance / getDeclaredMethod /
# getConstructors / KClass / typeOf<>. kotlinx.serialization, Koin, Room y
# Ktor NO leen @Metadata.
#
# Las rutas que SÍ dependen de nombres en runtime están cubiertas por las
# consumer-rules que traen las propias librerías (verificado extrayendo los
# AAR/JAR del releaseRuntimeClasspath) más las reglas dirigidas de abajo:
#   - Room instancia <DB>_Impl con Class.forName  -> room-runtime/proguard.txt
#     (`-keep class * extends androidx.room.RoomDatabase`) + sección Room.
#   - kotlinx.serialization resuelve serializers por reflexión cuando quien
#     llama es Ktor ContentNegotiation -> kotlinx-serialization-r8.pro +
#     sección kotlinx.serialization.
#   - Parcelable.CREATOR -> proguard-android-optimize.txt ya trae el
#     -keepclassmembers (ver además la sección "Panes adaptativos").
#   - MainActivity / NextcloudApplication -> AGP los keepea desde el manifest
#     (composeApp/build/intermediates/aapt_proguard_file/).
#   - Initializers de androidx.startup nombrados en <meta-data> del manifest
#     fusionado (incl. com.russhwolf.settings.SettingsInitializer)
#     -> startup-runtime/proguard.txt.

# Keep line numbers in release stack traces (obfuscated but readable).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --------------------------------------------------------------------------
#  kotlinx.serialization  (DTOs across network + preferences)
# --------------------------------------------------------------------------
#
#  Strategy: keep the generated `$serializer` classes untouched (they are
#  looked up by reflection via `Companion.serializer()`), plus the Companion
#  fields that expose them, plus any `KSerializer serializer(...)` factory.
#  Individual DTO classes can still be obfuscated because the serializer
#  holds its own descriptor.

-dontnote kotlinx.serialization.AnnotationsKt
-keepattributes RuntimeVisibleAnnotations, AnnotationDefault

# Every generated $$serializer class (per @Serializable type).
-keep,includedescriptorclasses class com.desarrollodroide.nextcloudapps.**$$serializer { *; }

# Companion objects (they hold static serializer() accessors).
-keepclassmembers class com.desarrollodroide.nextcloudapps.** {
    *** Companion;
}

# Classes that have a reflective `serializer(...)` entry point.
-keepclasseswithmembers class com.desarrollodroide.nextcloudapps.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep the runtime support classes kotlinx.serialization itself depends on.
-keep class kotlinx.serialization.** { *; }
-keep class kotlinx.serialization.internal.** { *; }

# --------------------------------------------------------------------------
#  Ktor 3.x  (shared HttpClient, used by every feature API)
# --------------------------------------------------------------------------

# Ktor uses volatile fields for atomic state on its pipelines and engines.
-keepclassmembers class io.ktor.** { volatile <fields>; }

# Logging and SSL classes are loaded via ServiceLoader on some engines.
-keep class io.ktor.util.logging.** { *; }

# El engine se resuelve por ServiceLoader, y hasta 2026-07-27 aquí se keepeaba
# `io.ktor.client.engine.okhttp.**` — el engine EQUIVOCADO: `ktor-client-okhttp`
# ni siquiera es dependencia (el catálogo lo declara, nadie lo usa). La regla no
# casaba con nada y de paso disimulaba que el engine REAL no tenía ninguna.
#
# `NetworkModule.android.kt:19` construye `HttpClient { ... }` SIN factory
# explícita, así que io.ktor.client.HttpClientJvmKt hace
# ServiceLoader.load(HttpClientEngineContainer::class.java, …) y lee
# META-INF/services/io.ktor.client.HttpClientEngineContainer, cuyo contenido es
# el TEXTO "io.ktor.client.engine.android.AndroidEngineContainer".
#
# ktor-utils ya trae un -keep que preserva el NOMBRE de esa clase, pero en R8
# full mode (activo: AGP 8.x por defecto, sin override en gradle.properties) un
# -keep de clase NO conserva implícitamente el constructor sin argumentos, y
# ServiceLoader lo necesita para instanciarla. Sin esto, la app arrancaría sin
# red y solo en release.
-keep class io.ktor.client.engine.android.AndroidEngineContainer { <init>(); }

# The Java Service Provider Interface files under META-INF/services/ must
# remain readable; AGP keeps them by default, but spell it out for clarity.
-keep class * implements io.ktor.utils.io.core.Closeable { *; }

# --------------------------------------------------------------------------
#  kotlinx.coroutines
# --------------------------------------------------------------------------

# Coroutines' atomic references use volatile fields that R8 would otherwise
# strip or rename.
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# The AndroidExceptionPreHandler is loaded via ServiceLoader.
-keep class kotlinx.coroutines.android.AndroidExceptionPreHandler { *; }
-keep class kotlinx.coroutines.CoroutineExceptionHandler { *; }

# Ktor's IntellijIdeaDebugDetector reflects into java.lang.management which
# isn't present on Android runtime. The check only runs inside the IDE; on
# device it fails silently, so we can ignore the warning.
-dontwarn java.lang.management.**

# --------------------------------------------------------------------------
#  OkHttp  (Ktor's Android engine sits on top of OkHttp)
# --------------------------------------------------------------------------

-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# --------------------------------------------------------------------------
#  Koin  (DI container — uses reflection only for module DSL introspection)
# --------------------------------------------------------------------------

-keep class org.koin.** { *; }
-keepclassmembers class org.koin.** { *; }
# Our ViewModel constructors are invoked via Koin's viewModel { … } DSL,
# which relies on `Class.getConstructors()`.
-keepclassmembers class com.desarrollodroide.nextcloudapps.**.*ViewModel {
    public <init>(...);
}

# --------------------------------------------------------------------------
#  Room (KMP)
# --------------------------------------------------------------------------
#
#  Room generates implementation classes named `<DAO>_Impl` / `<DB>_Impl`.
#  They are instantiated by reflection inside `Room.databaseBuilder(...)`
#  via the `@ConstructedBy` expect/actual pattern used by the KMP version.

# QA17-09-02 (P0, medido en el Pixel 6a con el release firmado): la app se caía con
# `UnsatisfiedLinkError: JNI_ERR returned from JNI_OnLoad ... libsqliteJni.so` en cuanto tocaba la
# base de datos. El driver nativo de androidx.sqlite registra sus métodos contra los nombres de
# SUS clases Java, y R8 las estaba renombrando (`androidx.sqlite.driver.* -> r3.*` en el mapping),
# así que `JNI_OnLoad` no encontraba nada que registrar. El debug —sin R8— iba bien en el mismo
# teléfono, que es lo que lo señala.
-keep class androidx.sqlite.driver.bundled.** { *; }
-keepclasseswithmembernames class androidx.sqlite.** {
    native <methods>;
}

-keep class androidx.room.** { *; }
-keep @androidx.room.* class * { *; }
-keep class **_Impl { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}

# Our own database + DAO + entity classes live here.
-keep class com.desarrollodroide.nextcloudapps.data.database.** { *; }

# --------------------------------------------------------------------------
#  androidx.security.crypto (Tink) — used by AndroidSecureSettings for
#  EncryptedSharedPreferences / Keychain-equivalent storage on Android.
# --------------------------------------------------------------------------

-keep class com.google.crypto.tink.** { *; }
-keep class androidx.security.crypto.** { *; }
-dontwarn com.google.errorprone.annotations.**
# Tink también anota con javax.annotation (JSR-305), que sólo existe al compilar. En la variante
# `play` llegaba de rebote con Play Core; en la `fdroid` no, y R8 se paraba (2026-12-10).
-dontwarn javax.annotation.Nullable
-dontwarn javax.annotation.concurrent.GuardedBy
-dontwarn javax.annotation.concurrent.ThreadSafe

# Tink's KeysDownloader references Google HTTP Client + JodaTime for its
# remote-key-fetch feature. We never use that path (all keys stay on-device
# via the Android Keystore), so we can safely ignore the missing symbols.
-dontwarn com.google.api.client.http.**
-dontwarn com.google.api.client.http.javanet.**
-dontwarn org.joda.time.**

# --------------------------------------------------------------------------
#  Compose (Jetbrains + Androidx)
# --------------------------------------------------------------------------
#
#  The Compose runtime and compiler ship their own consumer-proguard rules,
#  but adding a belt-and-braces keep avoids regressions if the compose
#  artifact ever forgets to include them.

-dontwarn androidx.compose.**
-keep class androidx.compose.runtime.** { *; }

# Sin `-keep` para `androidx.compose.material.icons.**`: los iconos son clases normales que el
# código referencia por nombre, sin reflexión, y R8 ya conserva los que se usan. Esa regla
# inmovilizaba ENTERO material-icons-extended (sí está en releaseRuntimeClasspath, transitivo):
# APK de release 38,9 MB → 29,5 MB al quitarla (2026-10-09), con los iconos del login vistos en
# el emulador con el build de release.

# --------------------------------------------------------------------------
#  Protobuf / datastore (used transitively by androidx.datastore)
# --------------------------------------------------------------------------

-keep class com.google.protobuf.** { *; }
-dontwarn com.google.protobuf.**

# --------------------------------------------------------------------------
#  Kermit logger — no reflection, but the Tag class is referenced by name in
#  Compose previews that might be stripped. Keep the core surface.
# --------------------------------------------------------------------------

-keep class co.touchlab.kermit.** { *; }

# --------------------------------------------------------------------------
#  Panes adaptativos: sealed classes Parcelable con CREATOR escrito a mano
# --------------------------------------------------------------------------
#
#  `DetailPaneContent` (deck), `NotesDetailPaneContent`,
#  `BookmarksDetailPaneContent` y `NewsDetailPaneContent` se guardan en el
#  Bundle de rememberListDetailPaneScaffoldNavigator. Parcel.writeParcelable
#  escribe getClass().getName(), y readParcelable hace Class.forName +
#  getField("CREATOR"): el round-trip depende del NOMBRE de la subclase.
#
#  El CREATOR en sí ya lo salva proguard-android-optimize.txt. Esto añade lo
#  que falta: impedir que R8 (full mode) fusione horizontalmente las subclases
#  del sealed, lo que rompería la restauración de estado tras muerte de proceso
#  o rotación en tablet. Acotado a los 4 paquetes adaptativos para no perder
#  shrinking en el resto de la app.
-keep class com.desarrollodroide.nextcloudapps.feature.**.ui.adaptive.** { *; }

# --------------------------------------------------------------------------
#  App entry points  (Android manifest-referenced classes)
# --------------------------------------------------------------------------

-keep class com.desarrollodroide.nextcloudapps.MainActivity { *; }
-keep class com.desarrollodroide.nextcloudapps.NextcloudApplication { *; }

# --------------------------------------------------------------------------
#  PENDIENTE — segunda pasada de limpieza (auditoría 2026-07-27)
# --------------------------------------------------------------------------
#
#  NO aplicar hasta que la build de release de ESTA pasada esté verificada en
#  dispositivo. Un cambio cada vez: si algo rompe, hay que saber cuál fue.
#
#  Reglas MUERTAS (no casan con nada en este classpath — borrar):
#    · `-keep class * implements io.ktor.utils.io.core.Closeable { *; }`
#      En ktor-io 3.2.3 `Closeable` es un typealias, no una clase; y el
#      comentario que la acompaña habla de META-INF/services, que no es lo que
#      hace la regla. Si R8 lo resolviera a AutoCloseable mantendría medio SDK.
#    · Los `-dontwarn` de okhttp3 / conscrypt / bouncycastle / openjsse:
#      ninguno está en el classpath de release.
#    · `-keep`/`-dontwarn com.google.protobuf.**`: DataStore reempaqueta
#      protobuf bajo androidx.datastore.preferences.protobuf y Tink bajo
#      com.google.crypto.tink.shaded.protobuf. `com.google.protobuf` no existe.
#
#  Reglas REDUNDANTES (la librería trae la suya, mejor escrita):
#    kotlinx.serialization (-dontnote, RuntimeVisibleAnnotations, Companion,
#    serializer(...)), el `volatile <fields>` de Ktor y de coroutines, el
#    `<init>()` de RoomDatabase, y los keeps de MainActivity/Application (AGP
#    los genera desde el manifest). Ojo: la regla de Companion de este fichero
#    es PEOR que la de la librería, que usa `-if @Serializable` y cubre además
#    companions nombrados.
#
#  Reglas SOBREDIMENSIONADAS (correctas, pero anulan el shrinking de su lib):
#    kotlinx.serialization.**, org.koin.**, androidx.room.**, Tink +
#    security-crypto (cuyo proguard.txt está vacío A PROPÓSITO: "safe to
#    shrink"), androidx.compose.runtime.** y co.touchlab.kermit.** (cuyo propio
#    comentario admite que no usa reflexión).
#    El `*ViewModel { public <init>(...); }` tiene justificación FALSA: las 4
#    declaraciones de Koin usan lambda explícita `viewModel { ... }`, no
#    reflexión de constructor (0 usos de viewModelOf/singleOf/factoryOf).
#
#  HECHO (2026-10-09): el `-keep` de `androidx.compose.material.icons.**` ya no
#  está. `dependencyInsight` confirmó que material-icons-extended SÍ llega a
#  releaseRuntimeClasspath (transitivo), y la regla lo inmovilizaba entero.
