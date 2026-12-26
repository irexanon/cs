package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRServiceManager {
  public static ServiceManagerStatic getWithException() {
    return CloneReflection.create(ServiceManagerStatic.class, null, true);
  }

  public static ServiceManagerStatic get() {
    return CloneReflection.create(ServiceManagerStatic.class, null, false);
  }

  public static ServiceManagerContext getWithException(final Object caller) {
    return CloneReflection.create(ServiceManagerContext.class, caller, true);
  }

  public static ServiceManagerContext get(final Object caller) {
    return CloneReflection.create(ServiceManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ServiceManagerContext.class);
  }
}
