package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRServiceStartArgs {
  public static ServiceStartArgsStatic getWithException() {
    return CloneReflection.create(ServiceStartArgsStatic.class, null, true);
  }

  public static ServiceStartArgsStatic get() {
    return CloneReflection.create(ServiceStartArgsStatic.class, null, false);
  }

  public static ServiceStartArgsContext getWithException(final Object caller) {
    return CloneReflection.create(ServiceStartArgsContext.class, caller, true);
  }

  public static ServiceStartArgsContext get(final Object caller) {
    return CloneReflection.create(ServiceStartArgsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ServiceStartArgsContext.class);
  }
}
