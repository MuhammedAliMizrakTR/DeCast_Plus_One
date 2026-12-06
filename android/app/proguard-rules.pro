# DeCast One — R8 rules
# BouncyCastle (crypto engine) must keep its lightweight API classes.
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# The VpnService and its engine are referenced reflectively by the system.
-keep class com.plus.mualiy.larp.one.vpn.LarpVpnService { *; }

# Handshake/session internals are exercised by tests; keep names for crash reports.
-keepnames class com.plus.mualiy.larp.one.core.** { *; }
