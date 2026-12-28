package black.android.app.usage;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIStorageStatsManager {
  public static IStorageStatsManagerStatic getWithException() {
    return CloneReflection.create(IStorageStatsManagerStatic.class, null, true);
  }

  public static IStorageStatsManagerStatic get() {
    return CloneReflection.create(IStorageStatsManagerStatic.class, null, false);
  }

  public static IStorageStatsManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IStorageStatsManagerContext.class, caller, true);
  }

  public static IStorageStatsManagerContext get(final Object caller) {
    return CloneReflection.create(IStorageStatsManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IStorageStatsManagerContext.class);
  }
}
