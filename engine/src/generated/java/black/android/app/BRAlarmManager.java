package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRAlarmManager {
  public static AlarmManagerStatic getWithException() {
    return CloneReflection.create(AlarmManagerStatic.class, null, true);
  }

  public static AlarmManagerStatic get() {
    return CloneReflection.create(AlarmManagerStatic.class, null, false);
  }

  public static AlarmManagerContext getWithException(final Object caller) {
    return CloneReflection.create(AlarmManagerContext.class, caller, true);
  }

  public static AlarmManagerContext get(final Object caller) {
    return CloneReflection.create(AlarmManagerContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(AlarmManagerContext.class);
  }
}
