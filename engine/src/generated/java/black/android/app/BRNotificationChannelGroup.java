package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNotificationChannelGroup {
  public static NotificationChannelGroupStatic getWithException() {
    return CloneReflection.create(NotificationChannelGroupStatic.class, null, true);
  }

  public static NotificationChannelGroupStatic get() {
    return CloneReflection.create(NotificationChannelGroupStatic.class, null, false);
  }

  public static NotificationChannelGroupContext getWithException(final Object caller) {
    return CloneReflection.create(NotificationChannelGroupContext.class, caller, true);
  }

  public static NotificationChannelGroupContext get(final Object caller) {
    return CloneReflection.create(NotificationChannelGroupContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NotificationChannelGroupContext.class);
  }
}
