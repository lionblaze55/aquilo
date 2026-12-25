# Release builds leave out code that looks unused, which makes the app much smaller. This file lists
# what has to stay. Debug builds don't do this, so always try a release build before publishing.

# Keep real names and line numbers, so crash reports can be read as they are. The code is public anyway.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# Android finds widgets and background jobs by name.
-keep class io.github.lionblaze55.aquilo.widget.** { *; }
-keep class io.github.lionblaze55.aquilo.work.** { *; }

# Glance stores widget layouts with protobuf-lite, which reads message fields by name at runtime.
# Without these, R8 strips those fields in release builds and every widget shows
# "Can't load widget" in the launcher.
-keep class androidx.glance.appwidget.proto.** { *; }
-keep class androidx.glance.appwidget.protobuf.** { *; }
-keepclassmembers class * extends androidx.glance.appwidget.protobuf.GeneratedMessageLite { <fields>; }

# Widgets keep a revision number in Glance state, which is stored with DataStore Preferences
# (protobuf-lite again). Same reason as above.
-keep class androidx.datastore.preferences.protobuf.** { *; }
-keep class androidx.datastore.preferences.PreferencesProto** { *; }
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite { <fields>; }
