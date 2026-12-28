package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNotificationO {
  public static NotificationOStatic getWithException() {
    return CloneReflection.create(NotificationOStatic.class, null, true);
  }

  public static NotificationOStatic get() {
    return CloneReflection.create(NotificationOStatic.class, null, false);
  }

  public static NotificationOContext getWithException(final Object caller) {
    return CloneReflection.create(NotificationOContext.class, caller, true);
  }

  public static NotificationOContext get(final Object caller) {
    return CloneReflection.create(NotificationOContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NotificationOContext.class);
  }
}
