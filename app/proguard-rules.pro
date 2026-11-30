# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Protobuf lite (proto DataStore) reads message fields by name via reflection,
# so R8 must not rename or remove them.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}

# Moshi parses the network models with KotlinJsonAdapterFactory (reflection; there's no Moshi
# codegen), and ReportAdapter serializes ReportSendBody with Gson. Both need the models' real
# field names, constructors, and Kotlin metadata, so keep everything in data.models.
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
-keep class kotlin.Metadata { *; }
-keep class com.cornellappdev.android.eatery.data.models.** { *; }
