package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRILocationManagerStub {
  public static ILocationManagerStubStatic getWithException() {
    return CloneReflection.create(ILocationManagerStubStatic.class, null, true);
  }

  public static ILocationManagerStubStatic get() {
    return CloneReflection.create(ILocationManagerStubStatic.class, null, false);
  }

  public static ILocationManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(ILocationManagerStubContext.class, caller, true);
  }

  public static ILocationManagerStubContext get(final Object caller) {
    return CloneReflection.create(ILocationManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ILocationManagerStubContext.class);
  }
}
