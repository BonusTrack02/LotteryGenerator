# Keep source locations available when retracing Crashlytics reports.
# https://firebase.google.com/docs/crashlytics/android/get-deobfuscated-reports
-keepattributes SourceFile,LineNumberTable

# Room, Hilt, Navigation, Compose, DataStore, Coroutines, Serialization and
# Google Mobile Ads supply their own consumer rules, including generated rules.
# Firestore fields are read explicitly; no model reflection rules are needed.
# Add narrowly scoped app rules here only when introducing indirect usages.
# See docs/R8_OPTIMIZATION.md for the dependency audit and release checks.
