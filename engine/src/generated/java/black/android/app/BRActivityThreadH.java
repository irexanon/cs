package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityThreadH {
  public static ActivityThreadHStatic getWithException() {
    return CloneReflection.create(ActivityThreadHStatic.class, null, true);
  }

  public static ActivityThreadHStatic get() {
    return CloneReflection.create(ActivityThreadHStatic.class, null, false);
  }

  public static ActivityThreadHContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityThreadHContext.class, caller, true);
  }

  public static ActivityThreadHContext get(final Object caller) {
    return CloneReflection.create(ActivityThreadHContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityThreadHContext.class);
  }
}
