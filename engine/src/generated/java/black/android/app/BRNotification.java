package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNotification {
  public static NotificationStatic getWithException() {
    return CloneReflection.create(NotificationStatic.class, null, true);
  }

  public static NotificationStatic get() {
    return CloneReflection.create(NotificationStatic.class, null, false);
  }

  public static NotificationContext getWithException(final Object caller) {
    return CloneReflection.create(NotificationContext.class, caller, true);
  }

  public static NotificationContext get(final Object caller) {
    return CloneReflection.create(NotificationContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NotificationContext.class);
  }
}
