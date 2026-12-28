package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityManager {
  public static ActivityManagerStatic getWithException() {
    return CloneReflection.create(ActivityManagerStatic.class, null, true);
  }

  public static ActivityManagerStatic get() {
    return CloneReflection.create(ActivityManagerStatic.class, null, false);
  }

  public static ActivityManagerContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityManagerContext.class, caller, true);
  }

  public static ActivityManagerContext get(final Object caller) {
    return CloneReflection.create(ActivityManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityManagerContext.class);
  }
}
