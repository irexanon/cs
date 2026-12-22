# Shell entry points are referenced from the manifest; keep them explicit
# because the template is renamed/re-signed on device after building.
-keep class com.aiyakuaile.clonespace.shell.** { *; }
