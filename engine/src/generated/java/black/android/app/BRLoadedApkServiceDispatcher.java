package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLoadedApkServiceDispatcher {
  public static LoadedApkServiceDispatcherStatic getWithException() {
    return CloneReflection.create(LoadedApkServiceDispatcherStatic.class, null, true);
  }

  public static LoadedApkServiceDispatcherStatic get() {
    return CloneReflection.create(LoadedApkServiceDispatcherStatic.class, null, false);
  }

  public static LoadedApkServiceDispatcherContext getWithException(final Object caller) {
    return CloneReflection.create(LoadedApkServiceDispatcherContext.class, caller, true);
  }

  public static LoadedApkServiceDispatcherContext get(final Object caller) {
    return CloneReflection.create(LoadedApkServiceDispatcherContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LoadedApkServiceDispatcherContext.class);
  }
}
