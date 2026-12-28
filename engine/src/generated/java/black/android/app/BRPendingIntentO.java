package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRPendingIntentO {
  public static PendingIntentOStatic getWithException() {
    return CloneReflection.create(PendingIntentOStatic.class, null, true);
  }

  public static PendingIntentOStatic get() {
    return CloneReflection.create(PendingIntentOStatic.class, null, false);
  }

  public static PendingIntentOContext getWithException(final Object caller) {
    return CloneReflection.create(PendingIntentOContext.class, caller, true);
  }

  public static PendingIntentOContext get(final Object caller) {
    return CloneReflection.create(PendingIntentOContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(PendingIntentOContext.class);
  }
}
