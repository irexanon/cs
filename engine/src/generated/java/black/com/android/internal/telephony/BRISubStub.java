package black.com.android.internal.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRISubStub {
  public static ISubStubStatic getWithException() {
    return CloneReflection.create(ISubStubStatic.class, null, true);
  }

  public static ISubStubStatic get() {
    return CloneReflection.create(ISubStubStatic.class, null, false);
  }

  public static ISubStubContext getWithException(final Object caller) {
    return CloneReflection.create(ISubStubContext.class, caller, true);
  }

  public static ISubStubContext get(final Object caller) {
    return CloneReflection.create(ISubStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ISubStubContext.class);
  }
}
