package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNotificationManager {
  public static NotificationManagerStatic getWithException() {
    return CloneReflection.create(NotificationManagerStatic.class, null, true);
  }

  public static NotificationManagerStatic get() {
    return CloneReflection.create(NotificationManagerStatic.class, null, false);
  }

  public static NotificationManagerContext getWithException(final Object caller) {
    return CloneReflection.create(NotificationManagerContext.class, caller, true);
  }

  public static NotificationManagerContext get(final Object caller) {
    return CloneReflection.create(NotificationManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NotificationManagerContext.class);
  }
}
