package black.com.android.internal.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRISub {
  public static ISubStatic getWithException() {
    return CloneReflection.create(ISubStatic.class, null, true);
  }

  public static ISubStatic get() {
    return CloneReflection.create(ISubStatic.class, null, false);
  }

  public static ISubContext getWithException(final Object caller) {
    return CloneReflection.create(ISubContext.class, caller, true);
  }

  public static ISubContext get(final Object caller) {
    return CloneReflection.create(ISubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(ISubContext.class);
  }
}
