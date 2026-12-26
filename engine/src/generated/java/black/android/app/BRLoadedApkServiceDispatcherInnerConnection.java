package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLoadedApkServiceDispatcherInnerConnection {
  public static LoadedApkServiceDispatcherInnerConnectionStatic getWithException() {
    return CloneReflection.create(LoadedApkServiceDispatcherInnerConnectionStatic.class, null, true);
  }

  public static LoadedApkServiceDispatcherInnerConnectionStatic get() {
    return CloneReflection.create(LoadedApkServiceDispatcherInnerConnectionStatic.class, null, false);
  }

  public static LoadedApkServiceDispatcherInnerConnectionContext getWithException(
      final Object caller) {
    return CloneReflection.create(LoadedApkServiceDispatcherInnerConnectionContext.class, caller, true);
  }

  public static LoadedApkServiceDispatcherInnerConnectionContext get(final Object caller) {
    return CloneReflection.create(LoadedApkServiceDispatcherInnerConnectionContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LoadedApkServiceDispatcherInnerConnectionContext.class);
  }
}
