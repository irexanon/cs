package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRWallpaperManager {
  public static WallpaperManagerStatic getWithException() {
    return CloneReflection.create(WallpaperManagerStatic.class, null, true);
  }

  public static WallpaperManagerStatic get() {
    return CloneReflection.create(WallpaperManagerStatic.class, null, false);
  }

  public static WallpaperManagerContext getWithException(final Object caller) {
    return CloneReflection.create(WallpaperManagerContext.class, caller, true);
  }

  public static WallpaperManagerContext get(final Object caller) {
    return CloneReflection.create(WallpaperManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(WallpaperManagerContext.class);
  }
}
