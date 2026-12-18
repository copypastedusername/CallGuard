# Shizuku's newProcess is private, so CallGuard reaches it by reflection (ShizukuAccess.run).
-keep class rikka.shizuku.Shizuku { private static *** newProcess(java.lang.String[], java.lang.String[], java.lang.String); }
-keep class rikka.shizuku.ShizukuRemoteProcess { *; }
