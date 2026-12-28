package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLoadedApk {
  public static LoadedApkStatic getWithException() {
    return CloneReflection.create(LoadedApkStatic.class, null, true);
  }

  public static LoadedApkStatic get() {
    return CloneReflection.create(LoadedApkStatic.class, null, false);
  }

  public static LoadedApkContext getWithException(final Object caller) {
    return CloneReflection.create(LoadedApkContext.class, caller, true);
  }

  public static LoadedApkContext get(final Object caller) {
    return CloneReflection.create(LoadedApkContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LoadedApkContext.class);
  }
}
