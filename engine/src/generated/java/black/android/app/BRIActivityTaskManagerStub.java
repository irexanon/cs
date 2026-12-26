package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIActivityTaskManagerStub {
  public static IActivityTaskManagerStubStatic getWithException() {
    return CloneReflection.create(IActivityTaskManagerStubStatic.class, null, true);
  }

  public static IActivityTaskManagerStubStatic get() {
    return CloneReflection.create(IActivityTaskManagerStubStatic.class, null, false);
  }

  public static IActivityTaskManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IActivityTaskManagerStubContext.class, caller, true);
  }

  public static IActivityTaskManagerStubContext get(final Object caller) {
    return CloneReflection.create(IActivityTaskManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IActivityTaskManagerStubContext.class);
  }
}
