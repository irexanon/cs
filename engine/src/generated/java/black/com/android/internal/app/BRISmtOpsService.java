package black.com.android.internal.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRISmtOpsService {
  public static ISmtOpsServiceStatic getWithException() {
    return CloneReflection.create(ISmtOpsServiceStatic.class, null, true);
  }

  public static ISmtOpsServiceStatic get() {
    return CloneReflection.create(ISmtOpsServiceStatic.class, null, false);
  }

  public static ISmtOpsServiceContext getWithException(final Object caller) {
    return CloneReflection.create(ISmtOpsServiceContext.class, caller, true);
  }

  public static ISmtOpsServiceContext get(final Object caller) {
    return CloneReflection.create(ISmtOpsServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ISmtOpsServiceContext.class);
  }
}
