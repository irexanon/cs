package black.android.os;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIPowerManagerStub {
  public static IPowerManagerStubStatic getWithException() {
    return CloneReflection.create(IPowerManagerStubStatic.class, null, true);
  }

  public static IPowerManagerStubStatic get() {
    return CloneReflection.create(IPowerManagerStubStatic.class, null, false);
  }

  public static IPowerManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IPowerManagerStubContext.class, caller, true);
  }

  public static IPowerManagerStubContext get(final Object caller) {
    return CloneReflection.create(IPowerManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IPowerManagerStubContext.class);
  }
}
