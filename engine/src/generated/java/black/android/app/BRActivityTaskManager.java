package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityTaskManager {
  public static ActivityTaskManagerStatic getWithException() {
    return CloneReflection.create(ActivityTaskManagerStatic.class, null, true);
  }

  public static ActivityTaskManagerStatic get() {
    return CloneReflection.create(ActivityTaskManagerStatic.class, null, false);
  }

  public static ActivityTaskManagerContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityTaskManagerContext.class, caller, true);
  }

  public static ActivityTaskManagerContext get(final Object caller) {
    return CloneReflection.create(ActivityTaskManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityTaskManagerContext.class);
  }
}
