package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIUsageStatsManagerStub {
  public static IUsageStatsManagerStubStatic getWithException() {
    return CloneReflection.create(IUsageStatsManagerStubStatic.class, null, true);
  }

  public static IUsageStatsManagerStubStatic get() {
    return CloneReflection.create(IUsageStatsManagerStubStatic.class, null, false);
  }

  public static IUsageStatsManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IUsageStatsManagerStubContext.class, caller, true);
  }

  public static IUsageStatsManagerStubContext get(final Object caller) {
    return CloneReflection.create(IUsageStatsManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IUsageStatsManagerStubContext.class);
  }
}
