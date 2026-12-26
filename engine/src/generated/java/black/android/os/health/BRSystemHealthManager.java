package black.android.os.health;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRSystemHealthManager {
  public static SystemHealthManagerStatic getWithException() {
    return CloneReflection.create(SystemHealthManagerStatic.class, null, true);
  }

  public static SystemHealthManagerStatic get() {
    return CloneReflection.create(SystemHealthManagerStatic.class, null, false);
  }

  public static SystemHealthManagerContext getWithException(final Object caller) {
    return CloneReflection.create(SystemHealthManagerContext.class, caller, true);
  }

  public static SystemHealthManagerContext get(final Object caller) {
    return CloneReflection.create(SystemHealthManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(SystemHealthManagerContext.class);
  }
}
