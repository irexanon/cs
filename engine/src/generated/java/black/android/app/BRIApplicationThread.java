package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIApplicationThread {
  public static IApplicationThreadStatic getWithException() {
    return CloneReflection.create(IApplicationThreadStatic.class, null, true);
  }

  public static IApplicationThreadStatic get() {
    return CloneReflection.create(IApplicationThreadStatic.class, null, false);
  }

  public static IApplicationThreadContext getWithException(final Object caller) {
    return CloneReflection.create(IApplicationThreadContext.class, caller, true);
  }

  public static IApplicationThreadContext get(final Object caller) {
    return CloneReflection.create(IApplicationThreadContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IApplicationThreadContext.class);
  }
}
