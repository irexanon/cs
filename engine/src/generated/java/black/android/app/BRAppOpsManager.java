package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRAppOpsManager {
  public static AppOpsManagerStatic getWithException() {
    return CloneReflection.create(AppOpsManagerStatic.class, null, true);
  }

  public static AppOpsManagerStatic get() {
    return CloneReflection.create(AppOpsManagerStatic.class, null, false);
  }

  public static AppOpsManagerContext getWithException(final Object caller) {
    return CloneReflection.create(AppOpsManagerContext.class, caller, true);
  }

  public static AppOpsManagerContext get(final Object caller) {
    return CloneReflection.create(AppOpsManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(AppOpsManagerContext.class);
  }
}
