package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNotificationM {
  public static NotificationMStatic getWithException() {
    return CloneReflection.create(NotificationMStatic.class, null, true);
  }

  public static NotificationMStatic get() {
    return CloneReflection.create(NotificationMStatic.class, null, false);
  }

  public static NotificationMContext getWithException(final Object caller) {
    return CloneReflection.create(NotificationMContext.class, caller, true);
  }

  public static NotificationMContext get(final Object caller) {
    return CloneReflection.create(NotificationMContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NotificationMContext.class);
  }
}
