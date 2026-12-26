package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLoadedApkReceiverDispatcher {
  public static LoadedApkReceiverDispatcherStatic getWithException() {
    return CloneReflection.create(LoadedApkReceiverDispatcherStatic.class, null, true);
  }

  public static LoadedApkReceiverDispatcherStatic get() {
    return CloneReflection.create(LoadedApkReceiverDispatcherStatic.class, null, false);
  }

  public static LoadedApkReceiverDispatcherContext getWithException(final Object caller) {
    return CloneReflection.create(LoadedApkReceiverDispatcherContext.class, caller, true);
  }

  public static LoadedApkReceiverDispatcherContext get(final Object caller) {
    return CloneReflection.create(LoadedApkReceiverDispatcherContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LoadedApkReceiverDispatcherContext.class);
  }
}
