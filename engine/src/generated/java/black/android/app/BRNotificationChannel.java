package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNotificationChannel {
  public static NotificationChannelStatic getWithException() {
    return CloneReflection.create(NotificationChannelStatic.class, null, true);
  }

  public static NotificationChannelStatic get() {
    return CloneReflection.create(NotificationChannelStatic.class, null, false);
  }

  public static NotificationChannelContext getWithException(final Object caller) {
    return CloneReflection.create(NotificationChannelContext.class, caller, true);
  }

  public static NotificationChannelContext get(final Object caller) {
    return CloneReflection.create(NotificationChannelContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NotificationChannelContext.class);
  }
}
