package black.com.android.internal.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAppOpsServiceStub {
  public static IAppOpsServiceStubStatic getWithException() {
    return CloneReflection.create(IAppOpsServiceStubStatic.class, null, true);
  }

  public static IAppOpsServiceStubStatic get() {
    return CloneReflection.create(IAppOpsServiceStubStatic.class, null, false);
  }

  public static IAppOpsServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(IAppOpsServiceStubContext.class, caller, true);
  }

  public static IAppOpsServiceStubContext get(final Object caller) {
    return CloneReflection.create(IAppOpsServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAppOpsServiceStubContext.class);
  }
}
