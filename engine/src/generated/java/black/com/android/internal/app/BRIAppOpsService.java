package black.com.android.internal.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAppOpsService {
  public static IAppOpsServiceStatic getWithException() {
    return CloneReflection.create(IAppOpsServiceStatic.class, null, true);
  }

  public static IAppOpsServiceStatic get() {
    return CloneReflection.create(IAppOpsServiceStatic.class, null, false);
  }

  public static IAppOpsServiceContext getWithException(final Object caller) {
    return CloneReflection.create(IAppOpsServiceContext.class, caller, true);
  }

  public static IAppOpsServiceContext get(final Object caller) {
    return CloneReflection.create(IAppOpsServiceContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAppOpsServiceContext.class);
  }
}
