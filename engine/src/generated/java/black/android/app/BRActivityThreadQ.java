package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityThreadQ {
  public static ActivityThreadQStatic getWithException() {
    return CloneReflection.create(ActivityThreadQStatic.class, null, true);
  }

  public static ActivityThreadQStatic get() {
    return CloneReflection.create(ActivityThreadQStatic.class, null, false);
  }

  public static ActivityThreadQContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityThreadQContext.class, caller, true);
  }

  public static ActivityThreadQContext get(final Object caller) {
    return CloneReflection.create(ActivityThreadQContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityThreadQContext.class);
  }
}
