package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLoadedApkHuaWei {
  public static LoadedApkHuaWeiStatic getWithException() {
    return CloneReflection.create(LoadedApkHuaWeiStatic.class, null, true);
  }

  public static LoadedApkHuaWeiStatic get() {
    return CloneReflection.create(LoadedApkHuaWeiStatic.class, null, false);
  }

  public static LoadedApkHuaWeiContext getWithException(final Object caller) {
    return CloneReflection.create(LoadedApkHuaWeiContext.class, caller, true);
  }

  public static LoadedApkHuaWeiContext get(final Object caller) {
    return CloneReflection.create(LoadedApkHuaWeiContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LoadedApkHuaWeiContext.class);
  }
}
