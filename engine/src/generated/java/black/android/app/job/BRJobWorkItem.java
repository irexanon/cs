package black.android.app.job;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRJobWorkItem {
  public static JobWorkItemStatic getWithException() {
    return CloneReflection.create(JobWorkItemStatic.class, null, true);
  }

  public static JobWorkItemStatic get() {
    return CloneReflection.create(JobWorkItemStatic.class, null, false);
  }

  public static JobWorkItemContext getWithException(final Object caller) {
    return CloneReflection.create(JobWorkItemContext.class, caller, true);
  }

  public static JobWorkItemContext get(final Object caller) {
    return CloneReflection.create(JobWorkItemContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(JobWorkItemContext.class);
  }
}
