package black.android.content;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPeriodicSync {
  public static PeriodicSyncStatic getWithException() {
    return CloneReflection.create(PeriodicSyncStatic.class, null, true);
  }

  public static PeriodicSyncStatic get() {
    return CloneReflection.create(PeriodicSyncStatic.class, null, false);
  }

  public static PeriodicSyncContext getWithException(final Object caller) {
    return CloneReflection.create(PeriodicSyncContext.class, caller, true);
  }

  public static PeriodicSyncContext get(final Object caller) {
    return CloneReflection.create(PeriodicSyncContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PeriodicSyncContext.class);
  }
}
