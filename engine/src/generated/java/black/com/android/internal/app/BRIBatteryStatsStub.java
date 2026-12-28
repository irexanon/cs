package black.com.android.internal.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIBatteryStatsStub {
  public static IBatteryStatsStubStatic getWithException() {
    return CloneReflection.create(IBatteryStatsStubStatic.class, null, true);
  }

  public static IBatteryStatsStubStatic get() {
    return CloneReflection.create(IBatteryStatsStubStatic.class, null, false);
  }

  public static IBatteryStatsStubContext getWithException(final Object caller) {
    return CloneReflection.create(IBatteryStatsStubContext.class, caller, true);
  }

  public static IBatteryStatsStubContext get(final Object caller) {
    return CloneReflection.create(IBatteryStatsStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IBatteryStatsStubContext.class);
  }
}
