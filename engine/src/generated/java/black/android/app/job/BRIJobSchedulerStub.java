package black.android.app.job;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIJobSchedulerStub {
  public static IJobSchedulerStubStatic getWithException() {
    return CloneReflection.create(IJobSchedulerStubStatic.class, null, true);
  }

  public static IJobSchedulerStubStatic get() {
    return CloneReflection.create(IJobSchedulerStubStatic.class, null, false);
  }

  public static IJobSchedulerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IJobSchedulerStubContext.class, caller, true);
  }

  public static IJobSchedulerStubContext get(final Object caller) {
    return CloneReflection.create(IJobSchedulerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IJobSchedulerStubContext.class);
  }
}
