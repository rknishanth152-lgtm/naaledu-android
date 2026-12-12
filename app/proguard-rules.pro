# Naaledu — R8 rules (release: isMinifyEnabled + isShrinkResources).
#
# Firestore documents are mapped by hand in data/mapper/FirestoreMappers.kt (no DocumentSnapshot.toObject
# or @PropertyName reflection). Hilt, Compose, Firebase, Coil, ZXing, Kotlin Coroutines and
# Play Services Code Scanner ship their own consumer rules; explicit keep rules below guard
# reflective entry points so aggressive R8 optimization cannot strip them.

# Google Sign-In / Credential Manager loads the Play Services provider & GoogleId credential reflectively.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** {
    *;
}
-keep class com.google.android.libraries.identity.googleid.** {
    *;
}

# Firebase App Check Play Integrity factory (release variant).
-keep class com.google.firebase.appcheck.playintegrity.** {
    *;
}

# Jetpack SplashScreen theme & compat reflection hooks.
-keep class androidx.core.splashscreen.** {
    *;
}

# Navigation 3 route keys (keep class names & hierarchy intact for NavDisplay entryProvider lookups).
-keep class com.naaledu.app.ui.navigation.** {
    *;
}

# Domain entities & enums used by hand-written FirestoreMappers (valueOf / entries / name).
-keep class com.naaledu.app.domain.model.** {
    *;
}
-keepclassmembers enum com.naaledu.app.domain.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Defensive Kotlin Coroutines service-loader keep rules (supplements consumer rules).
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Keep source file/line info for readable release stack traces; hide the original file name.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
