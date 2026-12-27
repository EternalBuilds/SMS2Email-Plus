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

# JavaMail discovers the SMTP transport by class name.
-keep class com.sun.mail.smtp.** { *; }
# MIME content handlers (text/plain, multipart/*) are looked up by name from mailcap files.
-keep class com.sun.mail.handlers.** { *; }
-keep class javax.activation.** { *; }
-keep class myjava.awt.datatransfer.** { *; }

# The OpenPGP API passes its key/result types across processes (AIDL + Parcelable) and
# OpenKeychain matches them by class name.
-keep class org.openintents.openpgp.** { *; }

# protobuf-lite finds message fields by their generated names (id_, emails_, ...) through
# reflection, so R8 must not rename or remove them. Without this the app crashes on start.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }
