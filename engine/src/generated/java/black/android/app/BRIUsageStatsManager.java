package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIUsageStatsManager {
  public static IUsageStatsManagerStatic getWithException() {
    return CloneReflection.create(IUsageStatsManagerStatic.class, null, true);
  }

  public static IUsageStatsManagerStatic get() {
    return CloneReflection.create(IUsageStatsManagerStatic.class, null, false);
  }

  public static IUsageStatsManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IUsageStatsManagerContext.class, caller, true);
  }

  public static IUsageStatsManagerContext get(final Object caller) {
    return CloneReflection.create(IUsageStatsManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IUsageStatsManagerContext.class);
  }
}
