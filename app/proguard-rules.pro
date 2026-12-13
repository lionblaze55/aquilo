-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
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
