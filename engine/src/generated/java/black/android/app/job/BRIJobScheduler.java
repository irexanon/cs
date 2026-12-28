package black.android.app.job;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIJobScheduler {
  public static IJobSchedulerStatic getWithException() {
    return CloneReflection.create(IJobSchedulerStatic.class, null, true);
  }

  public static IJobSchedulerStatic get() {
    return CloneReflection.create(IJobSchedulerStatic.class, null, false);
  }

  public static IJobSchedulerContext getWithException(final Object caller) {
    return CloneReflection.create(IJobSchedulerContext.class, caller, true);
  }

  public static IJobSchedulerContext get(final Object caller) {
    return CloneReflection.create(IJobSchedulerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IJobSchedulerContext.class);
  }
}
