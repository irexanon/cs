package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLoadedApkICS {
  public static LoadedApkICSStatic getWithException() {
    return CloneReflection.create(LoadedApkICSStatic.class, null, true);
  }

  public static LoadedApkICSStatic get() {
    return CloneReflection.create(LoadedApkICSStatic.class, null, false);
  }

  public static LoadedApkICSContext getWithException(final Object caller) {
    return CloneReflection.create(LoadedApkICSContext.class, caller, true);
  }

  public static LoadedApkICSContext get(final Object caller) {
    return CloneReflection.create(LoadedApkICSContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LoadedApkICSContext.class);
  }
}
