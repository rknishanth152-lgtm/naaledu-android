# Naaledu — R8 rules (release: isMinifyEnabled + isShrinkResources).
#
# Firestore documents are mapped by hand in data/*RepositoryImpl.kt (no DocumentSnapshot.toObject /
# @PropertyName reflection), so no model keep rules are needed. Hilt, Compose, Firebase, Coil,
# ZXing and Play Services ship their own consumer rules.

# Credential Manager loads the Play Services provider reflectively.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** {
  *;
}

# Keep source file/line info for readable release stack traces; hide the original file name.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
