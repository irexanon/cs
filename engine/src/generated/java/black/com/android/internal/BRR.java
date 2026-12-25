package black.com.android.internal;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRR {
  public static RStatic getWithException() {
    return CloneReflection.create(RStatic.class, null, true);
  }

  public static RStatic get() {
    return CloneReflection.create(RStatic.class, null, false);
  }

  public static RContext getWithException(final Object caller) {
    return CloneReflection.create(RContext.class, caller, true);
  }

  public static RContext get(final Object caller) {
    return CloneReflection.create(RContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(RContext.class);
  }
}
