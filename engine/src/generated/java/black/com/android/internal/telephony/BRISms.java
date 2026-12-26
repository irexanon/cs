package black.com.android.internal.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRISms {
  public static ISmsStatic getWithException() {
    return CloneReflection.create(ISmsStatic.class, null, true);
  }

  public static ISmsStatic get() {
    return CloneReflection.create(ISmsStatic.class, null, false);
  }

  public static ISmsContext getWithException(final Object caller) {
    return CloneReflection.create(ISmsContext.class, caller, true);
  }

  public static ISmsContext get(final Object caller) {
    return CloneReflection.create(ISmsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ISmsContext.class);
  }
}
