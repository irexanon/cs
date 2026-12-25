package black.com.android.internal.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIMmsStub {
  public static IMmsStubStatic getWithException() {
    return CloneReflection.create(IMmsStubStatic.class, null, true);
  }

  public static IMmsStubStatic get() {
    return CloneReflection.create(IMmsStubStatic.class, null, false);
  }

  public static IMmsStubContext getWithException(final Object caller) {
    return CloneReflection.create(IMmsStubContext.class, caller, true);
  }

  public static IMmsStubContext get(final Object caller) {
    return CloneReflection.create(IMmsStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IMmsStubContext.class);
  }
}
