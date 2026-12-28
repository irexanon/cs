package black.com.android.internal;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRRid {
  public static RidStatic getWithException() {
    return CloneReflection.create(RidStatic.class, null, true);
  }

  public static RidStatic get() {
    return CloneReflection.create(RidStatic.class, null, false);
  }

  public static RidContext getWithException(final Object caller) {
    return CloneReflection.create(RidContext.class, caller, true);
  }

  public static RidContext get(final Object caller) {
    return CloneReflection.create(RidContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(RidContext.class);
  }
}
