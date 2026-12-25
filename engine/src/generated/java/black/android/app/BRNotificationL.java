package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNotificationL {
  public static NotificationLStatic getWithException() {
    return CloneReflection.create(NotificationLStatic.class, null, true);
  }

  public static NotificationLStatic get() {
    return CloneReflection.create(NotificationLStatic.class, null, false);
  }

  public static NotificationLContext getWithException(final Object caller) {
    return CloneReflection.create(NotificationLContext.class, caller, true);
  }

  public static NotificationLContext get(final Object caller) {
    return CloneReflection.create(NotificationLContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NotificationLContext.class);
  }
}
