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

# Keep Kotlin @Metadata on every class. Without it any reflection or
# kotlinx.serialization plugin lookup fails at runtime.
-keep @kotlin.Metadata class *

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
-keep class io.ktor.client.engine.okhttp.** { *; }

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

# Material3 icons use reflection for AutoMirrored wrappers on some APIs.
-keep class androidx.compose.material.icons.** { *; }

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
#  App entry points  (Android manifest-referenced classes)
# --------------------------------------------------------------------------

-keep class com.desarrollodroide.nextcloudapps.MainActivity { *; }
-keep class com.desarrollodroide.nextcloudapps.NextcloudApplication { *; }
