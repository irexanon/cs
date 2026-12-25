package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAlarmManager {
  public static IAlarmManagerStatic getWithException() {
    return CloneReflection.create(IAlarmManagerStatic.class, null, true);
  }

  public static IAlarmManagerStatic get() {
    return CloneReflection.create(IAlarmManagerStatic.class, null, false);
  }

  public static IAlarmManagerContext getWithException(final Object caller) {
    return CloneReflection.create(IAlarmManagerContext.class, caller, true);
  }

  public static IAlarmManagerContext get(final Object caller) {
    return CloneReflection.create(IAlarmManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAlarmManagerContext.class);
  }
}
