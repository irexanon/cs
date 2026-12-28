package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRWallpaperManagerGlobals {
  public static WallpaperManagerGlobalsStatic getWithException() {
    return CloneReflection.create(WallpaperManagerGlobalsStatic.class, null, true);
  }

  public static WallpaperManagerGlobalsStatic get() {
    return CloneReflection.create(WallpaperManagerGlobalsStatic.class, null, false);
  }

  public static WallpaperManagerGlobalsContext getWithException(final Object caller) {
    return CloneReflection.create(WallpaperManagerGlobalsContext.class, caller, true);
  }

  public static WallpaperManagerGlobalsContext get(final Object caller) {
    return CloneReflection.create(WallpaperManagerGlobalsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(WallpaperManagerGlobalsContext.class);
  }
}
