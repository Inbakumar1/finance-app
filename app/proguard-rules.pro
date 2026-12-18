# SQLCipher loads its classes from native code; keep them whole.
-keep class net.zetetic.database.** { *; }
-keep class net.zetetic.database.sqlcipher.** { *; }
