package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRLoadedApkReceiverDispatcherInnerReceiver {
  public static LoadedApkReceiverDispatcherInnerReceiverStatic getWithException() {
    return CloneReflection.create(LoadedApkReceiverDispatcherInnerReceiverStatic.class, null, true);
  }

  public static LoadedApkReceiverDispatcherInnerReceiverStatic get() {
    return CloneReflection.create(LoadedApkReceiverDispatcherInnerReceiverStatic.class, null, false);
  }

  public static LoadedApkReceiverDispatcherInnerReceiverContext getWithException(
      final Object caller) {
    return CloneReflection.create(LoadedApkReceiverDispatcherInnerReceiverContext.class, caller, true);
  }

  public static LoadedApkReceiverDispatcherInnerReceiverContext get(final Object caller) {
    return CloneReflection.create(LoadedApkReceiverDispatcherInnerReceiverContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(LoadedApkReceiverDispatcherInnerReceiverContext.class);
  }
}
