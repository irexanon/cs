package black.android.service.notification;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRStatusBarNotification {
  public static StatusBarNotificationStatic getWithException() {
    return CloneReflection.create(StatusBarNotificationStatic.class, null, true);
  }

  public static StatusBarNotificationStatic get() {
    return CloneReflection.create(StatusBarNotificationStatic.class, null, false);
  }

  public static StatusBarNotificationContext getWithException(final Object caller) {
    return CloneReflection.create(StatusBarNotificationContext.class, caller, true);
  }

  public static StatusBarNotificationContext get(final Object caller) {
    return CloneReflection.create(StatusBarNotificationContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(StatusBarNotificationContext.class);
  }
}
