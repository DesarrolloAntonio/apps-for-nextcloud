# ==========================================================================
#  NextcloudApps — R8 / ProGuard rules
# ==========================================================================
#
#  The goal is to let R8 shrink, obfuscate and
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

# Kotlin @Metadata: deliberately NOT kept.
#
# The Kotlin compiler puts @Metadata on EVERY Kotlin class, so a
# `-keep @kotlin.Metadata class *` rule would stop R8 from removing dead code and
# renaming classes across all of the app's own code and all Kotlin dependencies:
# R8 would be switched on but neutralised.
#
# Who reads @kotlin.Metadata at runtime: ONLY kotlin-reflect. kotlin-reflect is
# not in this project (no reference in libs.versions.toml or in any
# build.gradle.kts). The app's own code does no reflection either: no use of
# Class.forName / .javaClass / newInstance / getDeclaredMethod /
# getConstructors / KClass / typeOf<>. kotlinx.serialization, Koin, Room and
# Ktor do NOT read @Metadata.
#
# The paths that DO depend on names at runtime are covered by the consumer rules
# the libraries ship (checked by unpacking the AARs/JARs of the
# releaseRuntimeClasspath) plus the targeted rules below:
#   - Room instantiates <DB>_Impl with Class.forName  -> room-runtime/proguard.txt
#     (`-keep class * extends androidx.room.RoomDatabase`) + Room section.
#   - kotlinx.serialization resolves serializers by reflection when the caller
#     is Ktor ContentNegotiation -> kotlinx-serialization-r8.pro +
#     kotlinx.serialization section.
#   - Parcelable.CREATOR -> proguard-android-optimize.txt already ships the
#     -keepclassmembers (see also the "Adaptive panes" section).
#   - MainActivity / NextcloudApplication -> AGP keeps them from the manifest
#     (composeApp/build/intermediates/aapt_proguard_file/).
#   - androidx.startup initializers named in the merged manifest <meta-data>
#     (incl. com.russhwolf.settings.SettingsInitializer)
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

# The engine is resolved through ServiceLoader. Keeping `io.ktor.client.engine.okhttp.**`
# here would be wrong: `ktor-client-okhttp` is not a dependency (the catalog declares it,
# nobody uses it), so such a rule would match nothing and would hide that the REAL engine
# had none.
#
# `NetworkModule.android.kt` builds `HttpClient { ... }` WITHOUT an explicit factory,
# so io.ktor.client.HttpClientJvmKt calls
# ServiceLoader.load(HttpClientEngineContainer::class.java, …) and reads
# META-INF/services/io.ktor.client.HttpClientEngineContainer, whose content is
# the TEXT "io.ktor.client.engine.android.AndroidEngineContainer".
#
# ktor-utils already ships a -keep that preserves the NAME of that class, but in R8
# full mode (on: AGP 8.x default, no override in gradle.properties) a class -keep
# does NOT implicitly keep the no-argument constructor, and ServiceLoader needs it
# to instantiate the class. Without this, the app would start without network,
# and only in release.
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

# The native androidx.sqlite driver registers its methods against the names of ITS Java classes. If
# R8 renames them, `JNI_OnLoad` finds nothing to register and the release build (the debug one has no
# R8) crashes as soon as it touches the database, with
# `UnsatisfiedLinkError: JNI_ERR returned from JNI_OnLoad ... libsqliteJni.so`.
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
# Tink also annotates with javax.annotation (JSR-305), which only exists at compile time. In the
# `play` flavor it comes along with Play Core; in `fdroid` it doesn't, and without this R8 stops.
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

# No `-keep` for `androidx.compose.material.icons.**`: the icons are normal classes that the
# code references by name, without reflection, and R8 already keeps the ones in use. Such a rule
# would pin ALL of material-icons-extended (it is on releaseRuntimeClasspath, transitively): about
# 9 MB more in the release APK.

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
#  Adaptive panes: Parcelable sealed classes with a hand-written CREATOR
# --------------------------------------------------------------------------
#
#  `DetailPaneContent` (deck), `NotesDetailPaneContent`,
#  `BookmarksDetailPaneContent` and `NewsDetailPaneContent` are saved in the
#  Bundle of rememberListDetailPaneScaffoldNavigator. Parcel.writeParcelable
#  writes getClass().getName(), and readParcelable does Class.forName +
#  getField("CREATOR"): the round-trip depends on the NAME of the subclass.
#
#  The CREATOR itself is already kept by proguard-android-optimize.txt. This adds
#  what is missing: stopping R8 (full mode) from horizontally merging the sealed
#  subclasses, which would break state restoration after process death or a
#  rotation on a tablet. Limited to the 4 adaptive packages so the rest of the
#  app keeps its shrinking.
-keep class com.desarrollodroide.nextcloudapps.feature.**.ui.adaptive.** { *; }

# --------------------------------------------------------------------------
#  App entry points  (Android manifest-referenced classes)
# --------------------------------------------------------------------------

-keep class com.desarrollodroide.nextcloudapps.MainActivity { *; }
-keep class com.desarrollodroide.nextcloudapps.NextcloudApplication { *; }
