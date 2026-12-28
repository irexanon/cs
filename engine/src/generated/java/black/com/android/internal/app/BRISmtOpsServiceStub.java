package black.com.android.internal.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRISmtOpsServiceStub {
  public static ISmtOpsServiceStubStatic getWithException() {
    return CloneReflection.create(ISmtOpsServiceStubStatic.class, null, true);
  }

  public static ISmtOpsServiceStubStatic get() {
    return CloneReflection.create(ISmtOpsServiceStubStatic.class, null, false);
  }

  public static ISmtOpsServiceStubContext getWithException(final Object caller) {
    return CloneReflection.create(ISmtOpsServiceStubContext.class, caller, true);
  }

  public static ISmtOpsServiceStubContext get(final Object caller) {
    return CloneReflection.create(ISmtOpsServiceStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ISmtOpsServiceStubContext.class);
  }
}
