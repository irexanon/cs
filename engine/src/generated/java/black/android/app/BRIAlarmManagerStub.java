package black.android.app;

import com.silospace.reflection.CloneReflection;
import java.lang.Class;
import java.lang.Object;

public class BRIAlarmManagerStub {
  public static IAlarmManagerStubStatic getWithException() {
    return CloneReflection.create(IAlarmManagerStubStatic.class, null, true);
  }

  public static IAlarmManagerStubStatic get() {
    return CloneReflection.create(IAlarmManagerStubStatic.class, null, false);
  }

  public static IAlarmManagerStubContext getWithException(final Object caller) {
    return CloneReflection.create(IAlarmManagerStubContext.class, caller, true);
  }

  public static IAlarmManagerStubContext get(final Object caller) {
    return CloneReflection.create(IAlarmManagerStubContext.class, caller, false);
  }

  public static Class getRealClass() {
    return com.silospace.reflection.utils.ClassUtil.classReady(IAlarmManagerStubContext.class);
  }
}
