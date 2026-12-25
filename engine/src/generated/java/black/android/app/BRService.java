package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRService {
  public static ServiceStatic getWithException() {
    return CloneReflection.create(ServiceStatic.class, null, true);
  }

  public static ServiceStatic get() {
    return CloneReflection.create(ServiceStatic.class, null, false);
  }

  public static ServiceContext getWithException(final Object caller) {
    return CloneReflection.create(ServiceContext.class, caller, true);
  }

  public static ServiceContext get(final Object caller) {
    return CloneReflection.create(ServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ServiceContext.class);
  }
}
