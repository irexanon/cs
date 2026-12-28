package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRActivityClient {
  public static ActivityClientStatic getWithException() {
    return CloneReflection.create(ActivityClientStatic.class, null, true);
  }

  public static ActivityClientStatic get() {
    return CloneReflection.create(ActivityClientStatic.class, null, false);
  }

  public static ActivityClientContext getWithException(final Object caller) {
    return CloneReflection.create(ActivityClientContext.class, caller, true);
  }

  public static ActivityClientContext get(final Object caller) {
    return CloneReflection.create(ActivityClientContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ActivityClientContext.class);
  }
}
