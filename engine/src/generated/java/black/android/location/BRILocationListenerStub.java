package black.android.location;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRILocationListenerStub {
  public static ILocationListenerStubStatic getWithException() {
    return CloneReflection.create(ILocationListenerStubStatic.class, null, true);
  }

  public static ILocationListenerStubStatic get() {
    return CloneReflection.create(ILocationListenerStubStatic.class, null, false);
  }

  public static ILocationListenerStubContext getWithException(final Object caller) {
    return CloneReflection.create(ILocationListenerStubContext.class, caller, true);
  }

  public static ILocationListenerStubContext get(final Object caller) {
    return CloneReflection.create(ILocationListenerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ILocationListenerStubContext.class);
  }
}
