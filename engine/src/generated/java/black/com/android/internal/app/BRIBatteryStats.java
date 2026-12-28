package black.com.android.internal.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIBatteryStats {
  public static IBatteryStatsStatic getWithException() {
    return CloneReflection.create(IBatteryStatsStatic.class, null, true);
  }

  public static IBatteryStatsStatic get() {
    return CloneReflection.create(IBatteryStatsStatic.class, null, false);
  }

  public static IBatteryStatsContext getWithException(final Object caller) {
    return CloneReflection.create(IBatteryStatsContext.class, caller, true);
  }

  public static IBatteryStatsContext get(final Object caller) {
    return CloneReflection.create(IBatteryStatsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IBatteryStatsContext.class);
  }
}
