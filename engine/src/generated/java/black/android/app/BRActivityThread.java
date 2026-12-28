package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityThread {
  public static ActivityThreadStatic getWithException() {
    return CloneReflection.create(ActivityThreadStatic.class, null, true);
  }

  public static ActivityThreadStatic get() {
    return CloneReflection.create(ActivityThreadStatic.class, null, false);
  }

  public static ActivityThreadContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityThreadContext.class, caller, true);
  }

  public static ActivityThreadContext get(final Object caller) {
    return CloneReflection.create(ActivityThreadContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityThreadContext.class);
  }
}
