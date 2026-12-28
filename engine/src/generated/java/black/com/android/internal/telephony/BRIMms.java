package black.com.android.internal.telephony;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIMms {
  public static IMmsStatic getWithException() {
    return CloneReflection.create(IMmsStatic.class, null, true);
  }

  public static IMmsStatic get() {
    return CloneReflection.create(IMmsStatic.class, null, false);
  }

  public static IMmsContext getWithException(final Object caller) {
    return CloneReflection.create(IMmsContext.class, caller, true);
  }

  public static IMmsContext get(final Object caller) {
    return CloneReflection.create(IMmsContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IMmsContext.class);
  }
}
