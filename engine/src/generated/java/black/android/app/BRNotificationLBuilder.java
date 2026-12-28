package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRNotificationLBuilder {
  public static NotificationLBuilderStatic getWithException() {
    return CloneReflection.create(NotificationLBuilderStatic.class, null, true);
  }

  public static NotificationLBuilderStatic get() {
    return CloneReflection.create(NotificationLBuilderStatic.class, null, false);
  }

  public static NotificationLBuilderContext getWithException(final Object caller) {
    return CloneReflection.create(NotificationLBuilderContext.class, caller, true);
  }

  public static NotificationLBuilderContext get(final Object caller) {
    return CloneReflection.create(NotificationLBuilderContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(NotificationLBuilderContext.class);
  }
}
