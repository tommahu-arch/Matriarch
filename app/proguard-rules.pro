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

# Native methods
# https://www.guardsquare.com/en/products/proguard/manual/examples#native
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# App
-keep class me.zhanghai.android.files.** implements androidx.appcompat.view.CollapsibleActionView { *; }
-keep class me.zhanghai.android.files.provider.common.ByteString { *; }
-keep class me.zhanghai.android.files.provider.linux.syscall.** { *; }
-keepnames class * extends java.lang.Exception
# For Class.getEnumConstants()
-keepclassmembers enum * {
    public static **[] values();
}
-keepnames class me.zhanghai.android.files.** implements android.os.Parcelable

# Apache FtpServer
-keepclassmembers class * implements org.apache.mina.core.service.IoProcessor {
    public <init>(java.util.concurrent.ExecutorService);
    public <init>(java.util.concurrent.Executor);
    public <init>();
}

# Bouncy Castle
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.jce.provider.** { *; }

# SMBJ
-dontwarn javax.el.**
-dontwarn org.ietf.jgss.**
-dontwarn sun.security.x509.X509Key

# SMBJ-RPC
-dontwarn java.rmi.UnmarshalException

# Instantiated by name from the theme's viewInflaterClass.
-keep class me.zhanghai.android.files.ui.FontViewInflater { *; }
-keep class me.zhanghai.android.files.ui.FontToolbar { *; }

# Apache SSHD (the SFTP server): optional pieces that are not on Android or not bundled.
-dontwarn javax.management.**
-dontwarn net.i2p.crypto.eddsa.**
# SSHD wraps its listener interfaces in java.lang.reflect.Proxy (EventListenerUtils.proxyWrapper), which fails
# when R8 merges or rewrites those interfaces ("... is not an interface").
-keep interface org.apache.sshd.** { *; }
# Referenced by the kept SSHD interfaces; not on Android.
-dontwarn java.rmi.RemoteException
-dontwarn java.rmi.ServerException
-dontwarn javax.security.auth.login.CredentialException
-dontwarn javax.security.auth.login.FailedLoginException

# Matriarch: the 7-Zip bridge (libsevenzipjni.so) finds these interfaces' methods and SevenZipException's constructor
# by name through JNI, so R8 must not rename or remove them.
-keep class me.zhanghai.android.files.provider.archive.sevenzip.** { *; }
