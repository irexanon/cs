package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIWallpaperManagerStub {
  public static IWallpaperManagerStubStatic getWithException() {
    return CloneReflection.create(IWallpaperManagerStubStatic.class, null, true);
  }

  public static IWallpaperManagerStubStatic get() {
    return CloneReflection.create(IWallpaperManagerStubStatic.class, null, false);
  }

  public static IWallpaperManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IWallpaperManagerStubContext.class, caller, true);
  }

  public static IWallpaperManagerStubContext get(final Object caller) {
    return CloneReflection.create(IWallpaperManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IWallpaperManagerStubContext.class);
  }
}
