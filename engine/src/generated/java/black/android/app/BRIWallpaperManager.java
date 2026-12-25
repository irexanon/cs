package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIWallpaperManager {
  public static IWallpaperManagerStatic getWithException() {
    return CloneReflection.create(IWallpaperManagerStatic.class, null, true);
  }

  public static IWallpaperManagerStatic get() {
    return CloneReflection.create(IWallpaperManagerStatic.class, null, false);
  }

  public static IWallpaperManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IWallpaperManagerContext.class, caller, true);
  }

  public static IWallpaperManagerContext get(final Object caller) {
    return CloneReflection.create(IWallpaperManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IWallpaperManagerContext.class);
  }
}
