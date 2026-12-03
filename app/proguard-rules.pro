# R8 rules for release builds. The app's own code uses no reflection.

# Room creates the generated database class through its no-argument constructor by reflection.
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# NewPipe Extractor runs YouTube's player JavaScript in Rhino, which loads its classes by name.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
# Rhino and the extractor refer to desktop Java classes Android doesn't have; they're never used.
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn javax.annotation.**
# The extractor finds the "time ago" wording for each language by class name.
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
# YouTube's player requests are protobuf messages; protobuf-lite reads their fields by reflection.
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
