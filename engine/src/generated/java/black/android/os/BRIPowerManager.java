package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIPowerManager {
  public static IPowerManagerStatic getWithException() {
    return CloneReflection.create(IPowerManagerStatic.class, null, true);
  }

  public static IPowerManagerStatic get() {
    return CloneReflection.create(IPowerManagerStatic.class, null, false);
  }

  public static IPowerManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IPowerManagerContext.class, caller, true);
  }

  public static IPowerManagerContext get(final Object caller) {
    return CloneReflection.create(IPowerManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IPowerManagerContext.class);
  }
}
