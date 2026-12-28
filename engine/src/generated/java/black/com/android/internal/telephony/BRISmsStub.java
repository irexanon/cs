package black.com.android.internal.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRISmsStub {
  public static ISmsStubStatic getWithException() {
    return CloneReflection.create(ISmsStubStatic.class, null, true);
  }

  public static ISmsStubStatic get() {
    return CloneReflection.create(ISmsStubStatic.class, null, false);
  }

  public static ISmsStubContext getWithException(final Object caller) {
    return CloneReflection.create(ISmsStubContext.class, caller, true);
  }

  public static ISmsStubContext get(final Object caller) {
    return CloneReflection.create(ISmsStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ISmsStubContext.class);
  }
}
